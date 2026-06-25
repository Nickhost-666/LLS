package com.ls.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.ls.dto.Result;
import com.ls.entity.VoucherOrder;
import com.ls.mapper.VoucherOrderMapper;
import com.ls.service.ISeckillVoucherService;
import com.ls.service.IVoucherOrderService;
import com.ls.utils.RedisIdWorker;
import com.ls.utils.UserHolder;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.framework.AopContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;
    @Resource
    private RedisIdWorker redisIdWorker;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private RedissonClient redissonClient;
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;//解锁脚本
    //阻塞队列
    private BlockingQueue<VoucherOrder> orderTasks = new ArrayBlockingQueue<>(1024 * 1024);
    //线程池
    private static final ExecutorService SECKILL_ORDER_EXECUTOR = Executors.newSingleThreadExecutor();
    //消息队列名字
    private static final String QUEUE_NAME = "stream.orders";

    @PostConstruct
    private void init() {
        //初始化线程池
        SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }


    /**
     * 通过消息队列处理订单
     */
    private class VoucherOrderHandler implements Runnable {
        @Override
        public void run() {

            //1.不断从消息队列中取订单
            while (true) {
                try {
                    //1.从消息队列中取订单
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                            StreamOffset.create(QUEUE_NAME, ReadOffset.lastConsumed()));

                    //2.判断是否成功

                    if (list == null || list.isEmpty()) {
                        continue;
                    }

                    MapRecord<String, Object, Object> record = list.get(0);
                    Map<Object, Object> map = record.getValue();

                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(map, new VoucherOrder(), true);

                    //3.处理订单
                    handleVoucherOrder(voucherOrder);

                    //4.确认订单
                    stringRedisTemplate.opsForStream().acknowledge(QUEUE_NAME, "g1", record.getId());
                } catch (Exception e) {
                    log.info("处理订单异常", e);
                    handlePendingList();
                }
            }
        }
    }

    /**
     * 处理pendingList中订单
     */
    private void handlePendingList() {

        //1.不断从pendingList中取订单
        while (true) {
            try {
                //1.从pendingList中取订单
                List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                        Consumer.from("g1", "c1"),
                        StreamReadOptions.empty().count(1),
                        StreamOffset.create(QUEUE_NAME, ReadOffset.from("0")));

                //2.判断是否成功

                if (list == null || list.isEmpty()) {
                    //没有订单了，退出循环
                    break;
                }

                MapRecord<String, Object, Object> record = list.get(0);
                Map<Object, Object> map = record.getValue();

                VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(map, new VoucherOrder(), true);

                //3.处理订单
                handleVoucherOrder(voucherOrder);

                //4.确认订单
                stringRedisTemplate.opsForStream().acknowledge(QUEUE_NAME, "g1", record.getId());
            } catch (Exception e) {
                log.info("处理pendingList中订单异常", e);
                try {
                    Thread.sleep(20);
                } catch (InterruptedException ex) {
                    throw new RuntimeException(ex);
                }


            }
        }
    }


    /**
     * 异步处理订单线程
     */
    //private class VoucherOrderHandler implements Runnable {
    //    @Override
    //    public void run() {
    //
    //        //1.不断从阻塞队列中取订单
    //        while (true) {
    //            try {
    //                //1.从阻塞队列中取订单
    //                VoucherOrder voucherOrder = orderTasks.take();
    //                //2.处理订单
    //                handleVoucherOrder(voucherOrder);
    //
    //            } catch (Exception e) {
    //                log.info("创建订单异常", e);
    //            }
    //        }
    //    }
    //}


    //初始化解锁脚本
    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    /**
     * 用户购买优惠券
     *
     * @param voucherId
     * @return
     */

    private IVoucherOrderService proxy;

    @Override
    public Result seckillVoucher(Long voucherId) {
        Long userId = UserHolder.getUser().getId();
        long orderId = redisIdWorker.nextId("order:");
        //1.执行lua脚本
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId));

        int r = result.intValue();

        if (r == 1) {
            return Result.fail("秒杀失败");
        }

        if (r == 2) {
            return Result.fail("您已经购买过该优惠券");
        }

        log.info("秒杀成功，订单号：{}", orderId);
        //获取代理
        proxy = (IVoucherOrderService) AopContext.currentProxy();


        return Result.ok(orderId);
    }

    /**
     * 异步处理订单a
     *
     * @param voucherOrder
     */
    //@Override
    //public Result seckillVoucher(Long voucherId) {
    //    Long userId = UserHolder.getUser().getId();
    //    //1.执行lua脚本
    //    Long result = stringRedisTemplate.execute(
    //            SECKILL_SCRIPT,
    //            Collections.emptyList(),
    //            voucherId.toString(),
    //            userId.toString());
    //
    //    int r = result.intValue();
    //
    //    if (r == 1) {
    //        return Result.fail("秒杀失败");
    //    }
    //
    //    if (r == 2) {
    //        return Result.fail("您已经购买过该优惠券");
    //    }
    //
    //    //秒杀成功，返回订单号
    //    Long l = redisIdWorker.nextId("order:");
    //
    //    //创建dingddan
    //    VoucherOrder voucherOrder = new VoucherOrder();
    //    voucherOrder.setId(l);
    //    voucherOrder.setUserId(userId);
    //    voucherOrder.setVoucherId(voucherId);
    //    voucherOrder.setCreateTime(LocalDateTime.now());
    //
    //    //获取代理
    //    proxy = (IVoucherOrderService) AopContext.currentProxy();
    //
    //    //保存到阻塞队列
    //    orderTasks.add(voucherOrder);
    //
    //    return Result.ok(l);
    //}
    private void handleVoucherOrder(VoucherOrder voucherOrder) {
        //1.获取用户id
        Long userId = voucherOrder.getUserId();
        //2.创建锁
        //SimpleRedisLock islock = new SimpleRedisLock("order" + userId, stringRedisTemplate);
        RLock lock = redissonClient.getLock("lock:order:" + userId);
        //3.尝试获取锁
        boolean islock = lock.tryLock();
        //尝试获取锁
        if (!islock) {
            //获取锁失败，返回失败
            log.info("不能重复下单");
            return;
        }
        try {
            //获取锁成功，创建代理对象
            proxy.createVoucherOrder(voucherOrder);
        } finally {
            //释放锁
            lock.unlock();
        }
    }

    @Transactional
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        //一人一单
        long voucherId = voucherOrder.getVoucherId();
        Long userId = voucherOrder.getUserId();

        int count = query().eq("user_id", userId).eq("voucher_id", voucherId).count();
        if (count > 0) {
            log.info("您已购买过该优惠券");
            return;
        }
        //扣减库存
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherId)
                .gt("stock", 0)
                .update();
        if (!success) {
            log.info("库存不足");
            return;
        }
        //保存订单信息
        save(voucherOrder);
        log.info("订单创建成功");
        return;
    }


    /**
     * 同步操作
     */
    //@Override
    //public Result seckillVoucher(Long voucherId) {
    //    SeckillVoucher seckillVoucher = seckillVoucherService.getById(voucherId);
    //    if (seckillVoucher == null) {
    //        return Result.fail("优惠券不存在");
    //    }
    //    //判断是否在秒杀时间范围内
    //    LocalDateTime now = LocalDateTime.now();
    //    if (now.isBefore(seckillVoucher.getBeginTime())) {
    //        return Result.fail("秒杀尚未开始");
    //    }
    //    if (now.isAfter(seckillVoucher.getEndTime())) {
    //        return Result.fail("秒杀已经结束");
    //    }
    //
    //    if (seckillVoucher.getStock() < 1) {
    //        return Result.fail("库存不足");
    //    }
    //    //创建订单之前加锁，确保当前用户执行多次时，任务不会并发执行
    //
    //    Long userId = UserHolder.getUser().getId();
    //
    //    //SimpleRedisLock islock = new SimpleRedisLock("order" + userId, stringRedisTemplate);
    //
    //    RLock lock = redissonClient.getLock("lock:order:" + userId);
    //
    //    boolean islock = lock.tryLock();
    //
    //    //尝试获取锁
    //    if (!islock) {
    //        return Result.fail("一人只能购买一次");
    //    }
    //
    //    try {
    //        //获取锁成功，创建代理对象
    //        IVoucherOrderService proxy = (IVoucherOrderService) AopContext.currentProxy();
    //        return proxy.createVoucherOrder(voucherId);
    //    } finally {
    //        //释放锁
    //        lock.unlock();
    //    }
    //
    //
    //}


}