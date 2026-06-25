package com.ls.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ls.dto.Result;
import com.ls.entity.Shop;
import com.ls.mapper.ShopMapper;
import com.ls.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ls.utils.CacheClient;
import com.ls.utils.RedisConstants;
import com.ls.utils.SystemConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.TimeUnit;

import static com.ls.utils.RedisConstants.*;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Slf4j
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private CacheClient cacheClient;
    @Autowired
    private IShopService shopService;


    /**
     * 更新商铺信息
     *
     * @param shop 商铺数据
     * @return 无
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result uodate(Shop shop) {
        Long id = shop.getId();
        if (id == null) {
            return Result.fail("商铺id不能为空");
        }
        //1.更新数据库
        updateById(shop);
        //2.删除缓存
        stringRedisTemplate.delete(RedisConstants.CACHE_SHOP_KEY + id);
        return null;
    }

    /**
     * 根据id查询店铺信息
     *
     * @param id
     * @return
     */
    @Override
    public Result queryById(Long id) {
        //1.缓存穿透
        Shop shop = cacheClient.queryWithCacheThrough(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        //2.缓存击穿
        //Shop shop = queryWithMutex(id);

        //3.逻辑过期
        //Shop shop = cacheClient.
        //        queryWithLogicalExLong(
        //                CACHE_SHOP_KEY,LOCK_SHOP_KEY,
        //                id,
        //                this::getById,
        //                Shop.class,
        //                CACHE_SHOP_TTL,
        //                TimeUnit.MINUTES);

        if (shop == null) {
            return Result.fail("未找到店铺");
        }

        log.info("查询到的店铺信息为:{}", shop);
        return Result.ok(shop);

    }

    /**
     * 根据商铺类型分页查询商铺信息
     *
     * @param typeId    商铺类型
     * @param current   页码
     * @param x         经度
     * @param y         纬度
     * @return 商铺列表
     */
    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        //3.1判断是否需要根据经坐标查询
        if(x == null || y == null){
            //根据类型分页查询
            // 根据类型分页查询
            Page<Shop> page = shopService.query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            return Result.ok(page.getRecords());
        }
        //3.2根据坐标查询
        //计算分页参数
        int start = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;
        
        //根据坐标查询 - 使用 GEORADIUS(兼容旧版 Redis)
        String key = SHOP_GEO_KEY + typeId;
        Distance distance = new Distance(5000);  // 5公里范围
        Circle circle = new Circle(new Point(x, y), distance);
        
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo()
            .radius(key, circle, 
                RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                    .includeDistance()      // 包含距离
                    .includeCoordinates()   // 包含坐标
                    .sortAscending()        // 按距离升序
                    .limit(end));           // 限制返回数量
        
        //如果查不到数据,返回空列表
        if(results == null || results.getContent().isEmpty()){
            return Result.ok(Collections.emptyList());
        }
        
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();

        if(list.size() < start){
            //如果查询结果数量不足分页起始位置,返回空列表
            return Result.ok(Collections.emptyList());
        }

        //设置id和距离映射
        Map<Long, Distance> distanceMap = new HashMap<>();
        //id集合
        List<Long> ids = new ArrayList<>();

        //截取分页数据并收集信息
        list.stream().skip(start).forEach(result ->{
            //获取店铺ID
            String shopIdStr = result.getContent().getName();
            Long shopId = Long.parseLong(shopIdStr);
            
            //添加到id集合中
            ids.add(shopId);
            
            //获取距离
            Distance dist = result.getDistance();
            //添加到映射中
            distanceMap.put(shopId, dist);
        });
        
        //如果分页后没有数据,返回空列表
        if(ids.isEmpty()){
            return Result.ok(Collections.emptyList());
        }
         
        //批量查询店铺详情(保持顺序)
        String idStr = StrUtil.join(",", ids);
        List<Shop> shopList = query().in("id", ids).last("ORDER BY FIELD(id, " + idStr + ")").list();
         
        //设置距离
        shopList.forEach(shop -> {
            Distance dist = distanceMap.get(shop.getId());
            if(dist != null){
                shop.setDistance(dist.getValue());
            }
        });

        return Result.ok(shopList);
    }

    /*

    //缓存击穿-逻辑过期
    public Shop queryWithLogicalExLong(Long id) {
        //1.从redis中查询缓存
        String shopJson = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);

        //2.判断是否存在
        if (StrUtil.isBlank(shopJson)) {

            return null;
        }
        //3.命中，判断是否过期
        RedisData redisData = JSONUtil.toBean(shopJson, RedisData.class);
        Object data = redisData.getData();
        Shop shop = JSONUtil.toBean((JSONObject) data, Shop.class);
        //获取过期时间
        LocalDateTime expireTime = redisData.getExpireTime();

        if (expireTime.isAfter(LocalDateTime.now())) {
            //如果没过期,返回旧数据
            return shop;
        }

        //4. 已过期，重建缓存

        //4.1.获取互斥锁
        String lockKey = LOCK_SHOP_KEY + id;

        //4.2判断是否获取互斥锁成功
        boolean flag = getKey(lockKey);
        if (!flag) {
            //获取互斥锁失败，说明有人在重建了，直接返回旧数据
            return shop;
        }

        //4.3获取锁成功，查询数据库
        CACHE_REBUILD_EXECUTOR.submit(() -> {
            try {
                this.saveShop2Redis(id, 20L);
            } catch (InterruptedException e) {
                log.error("缓存重建异常", e);
                Thread.currentThread().interrupt();  // 恢复中断状态
            } finally {
                releaseLock(lockKey);
            }
        });

        return shop;
    }


    //缓存穿透
    public Shop queryWithCacheThrough(Long id) {
        Shop shop = cacheClient.queryWithCacheThrough(
                RedisConstants.CACHE_SHOP_KEY,
                id,
                Shop.class,
                this::getById,
                CACHE_SHOP_TTL,
                TimeUnit.MINUTES);
        return shop;
    }

    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);

    //缓存击穿-互斥锁
    public Shop queryWithMutex(Long id) {
        //1.从redis中查询缓存
        String shopJson = stringRedisTemplate.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + id);

        //2.判断是否存在
        if (!StrUtil.isBlank(shopJson)) {
            //3.如果存在，直接返回
            Shop shop = JSONUtil.toBean(shopJson, Shop.class);
            log.info("Redis中查出店铺信息为{}", shop);
            return shop;
        }

        //3.如果为空字符串
        if (shopJson != null) {
            //返回错误信息
            return null;
        }

        //4.实现缓存重建
        //4.1.获取互斥锁
        String lockKey = "lock:shop:" + id;
        Shop shop = null;

        try {
            //4.2判断是否获取互斥锁成功
            boolean flag = getKey(lockKey);
            if (!flag) {
                //获取互斥锁失败，休眠并重试
                Thread.sleep(50);
                //递归调用,要么从缓中查询到数据，要么获取锁
                return queryWithMutex(id);
            }

            //4.3获取锁成功，查询数据库
            shop = getById(id);

            //模拟延时
            Thread.sleep(200);

            //5.数据库存在，返回数据，同时写入缓存，如果不存在，返回空数据
            if (shop == null) {
                //存入空值
                stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                //返回错误信息
                return null;
            }
            stringRedisTemplate.opsForValue().set(RedisConstants.CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), CACHE_SHOP_TTL, TimeUnit.MINUTES);

        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            //6.释放互斥锁
            releaseLock(lockKey);
        }

        return shop;
    }


    ///**
    // * 获取互斥锁
    // *
    // * @param lockKey 锁的key
    // * @return 是否获取成功
    // */
    //private boolean getKey(String lockKey) {
    //    Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, "1", 10, TimeUnit.SECONDS);
    //    return BooleanUtil.isTrue(flag);
    //}
    //
    ///**
    // * 释放互斥锁
    // *
    // * @param lockKey 锁的key
    // */
    //private void releaseLock(String lockKey) {
    //    stringRedisTemplate.delete(lockKey);
    //}
    //
    ////设置逻辑过期时间
    //public void saveShop2Redis(Long id, Long expirSeconds) throws InterruptedException {
    //    //1.查询店铺信息
    //    Shop shop = getById(id);
    //    Thread.sleep(200);
    //
    //    //2.封装逻辑过期时间 店铺信息和逻辑过期时间
    //    RedisData redisData = new RedisData(LocalDateTime.now().plusSeconds(expirSeconds), shop);
    //
    //
    //    //3.存入redis
    //    stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
    //}




}
