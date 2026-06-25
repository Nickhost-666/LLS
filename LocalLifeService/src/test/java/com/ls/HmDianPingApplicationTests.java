package com.ls;

import com.ls.entity.Shop;
import com.ls.service.impl.ShopServiceImpl;
import com.ls.utils.CacheClient;
import com.ls.utils.RedisIdWorker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.ls.utils.RedisConstants.CACHE_SHOP_KEY;

@SpringBootTest
class LSApplicationTests {
    @Resource
    private ShopServiceImpl shopService;
    @Resource
    private CacheClient cacheClient;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private RedissonClient redissonClient2;

    @Resource
    private RedissonClient redissonClient3;

    private RedisIdWorker redisIdWorker;

    private ExecutorService ex = Executors.newFixedThreadPool(500);
    @Test
    public void test() throws InterruptedException {
        Shop shop = shopService.getById(1L);
        cacheClient.setWithLogicalExpire(shop, CACHE_SHOP_KEY + 1L, 10L, TimeUnit.SECONDS);
    }

    //@Test
    //public void testRedisIdWorker() throws InterruptedException {
    //
    //    CountDownLatch countDownLatch = new CountDownLatch(300);
    //    Runnable task = () ->{
    //        for (int i = 0; i < 100; i++) {
    //            long id = redisIdWorker.nextId("shop");
    //            System.out.println(id);
    //        }
    //        countDownLatch.countDown();
    //    };
    //
    //    long begin = System.currentTimeMillis();
    //
    //    for (int i = 0; i < 300; i++) {
    //        ex.submit(task);
    //    }
    //    LocalDateTime endTime = LocalDateTime.now();
    //    System.out.println(endTime);
    //    //等待所有线程执行完成
    //    countDownLatch.await();
    //
    //    System.out.println("总时长：" + (System.currentTimeMillis() - begin)/1000 + "秒");
    //}

    @BeforeEach
    void setUp(){
        RLock lock = redissonClient.getLock("order1");
        RLock lock2 = redissonClient2.getLock("order2");
        RLock lock3 = redissonClient3.getLock("order3");

        RLock multiLock = redissonClient.getMultiLock(lock, lock2, lock3);

        boolean b = multiLock.tryLock();
        System.out.println(b);


    }


}
