package com.ls.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

@Slf4j
@Component
public class CacheClient {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    public void set(Object o, String key, Long t, TimeUnit unit){
        stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(o),t,unit);

    }
    //设置逻辑过期
    public void setWithLogicalExpire(Object o, String key, Long t, TimeUnit unit){
        RedisData redisData = new RedisData();
        redisData.setData(o);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(t));
        stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(redisData));

    }

    //缓存穿透
    public <R,ID> R queryWithCacheThrough(String prefix, ID id, Class<R> clazz, Function<ID,R> dbFallback, Long t, TimeUnit unit) {
        String key = prefix + id;

        //1.从redis中查询缓存
        String json = stringRedisTemplate.opsForValue().get(key);

        //2.判断是否存在
        if (!StrUtil.isBlank(json)) {
            //3.如果存在，直接返回
            R r = JSONUtil.toBean(json, clazz);
            log.info("Redis中查出信息为{}", r);
            return r;
        }

        //3.如果为空字符串
        if (json != null) {
            //返回错误信息
            return null;
        }

        //4.不存在，查询数据库
        R r = dbFallback.apply(id);

        //5.如果不存在，返回空数据
        if (r == null) {
            //存入空值
            this.set("", key, t, unit);
            //返回错误信息
            return null;
        }

        //6.如果存在，写入缓存
        this.set(r, key, t, unit);

        return r;
    }



    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);


    //缓存击穿-逻辑过期
    public <R,ID> R queryWithLogicalExLong(String keyPrefix,String lockPrefix, ID id, Function<ID, R> dbFallback,Class<R> clazz, Long t, TimeUnit unit) {

       String key = keyPrefix + id;
        //1.从redis中查询缓存
        String json = stringRedisTemplate.opsForValue().get(key);

        //2.判断是否存在
        if (StrUtil.isBlank(json)) {
            //如果不存在，说明数据库中也没有，因为默认已经提前向redis中存入了数据
            return null;
        }

        //3.命中，判断是否过期
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        Object data = redisData.getData();
        R r = JSONUtil.toBean((JSONObject) data, clazz);
        //获取过期时间
        LocalDateTime expireTime = redisData.getExpireTime();

        if (expireTime.isAfter(LocalDateTime.now())) {
            //如果没过期,返回旧数据
            return r;
        }

        //4. 已过期，重建缓存

        //4.1.获取互斥锁
        String lockKey = lockPrefix + id;

        //4.2判断是否获取互斥锁成功
        boolean flag = getKey(lockKey);
        if (!flag) {
            //获取互斥锁失败，说明有人在重建了，直接返回旧数据
            return r;
        }

        //4.3获取锁成功，查询数据库
        CACHE_REBUILD_EXECUTOR.submit(() -> {
            try {
                //重建缓存
                R r1 = dbFallback.apply(id);

                //写入redis
                this.setWithLogicalExpire(r1, key, t, unit);
            } catch (Exception e) {
                log.error("缓存重建异常", e);
                Thread.currentThread().interrupt();  // 恢复中断状态
            } finally {
                releaseLock(lockKey);
            }
        });

        return r;
    }


    /**
     * 获取互斥锁
     *
     * @param lockKey 锁的key
     * @return 是否获取成功
     */
    private boolean getKey(String lockKey) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    /**
     * 释放互斥锁
     *
     * @param lockKey 锁的key
     */
    private void releaseLock(String lockKey) {
        stringRedisTemplate.delete(lockKey);
    }
}
