package com.ls.utils;

import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.BooleanUtil;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

public class SimpleRedisLock implements Ilock {
    private String name;
    private StringRedisTemplate stringRedisTemplate;
    private final String key_prefix = "lock:";
    private final String ID_PREFIX = UUID.randomUUID().toString(true) + "-";
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;//解锁脚本
    //初始化解锁脚本
    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setLocation(new ClassPathResource("unlock.lua"));
        UNLOCK_SCRIPT.setResultType(Long.class);
    }

    public SimpleRedisLock(String name,StringRedisTemplate stringRedisTemplate) {
        this.name = name;
        this.stringRedisTemplate = stringRedisTemplate;
    }




    @Override
    public boolean trylock(long tomeout) {
        //获取当前线程id和UUID的组合,防止锁过期后被其他线程获取到
        String threadId = ID_PREFIX + Thread.currentThread().getId();
        String lockKey = key_prefix + name;
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, threadId, tomeout, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }


    @Override
    public void unlock() {
        //调用lua脚本
        stringRedisTemplate.execute(
                UNLOCK_SCRIPT,
                Collections.singletonList(key_prefix + name),
                ID_PREFIX + Thread.currentThread().getId()
        );
    }
    
    //@Override
    //public void unlock() {
    //    String threadId = ID_PREFIX + Thread.currentThread().getId();
    //
    //    //判断是不是自己的锁
    //    String lockKey = key_prefix + name;
    //    String lockValue = stringRedisTemplate.opsForValue().get(lockKey);
    //    if (!threadId.equals(lockValue)) {
    //        return;
    //    }
    //    stringRedisTemplate.delete(lockKey);




    }

