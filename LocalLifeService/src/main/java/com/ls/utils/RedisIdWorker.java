package com.ls.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
@Slf4j
public class RedisIdWorker {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    public static final long START_TIMESTAMP = 1767225600L;
    public Long nextId(String prefix){
        //1.获取当前时间戳
        LocalDateTime now= LocalDateTime.now();
        long currentSecond = now.toEpochSecond(ZoneOffset.UTC);
        long timeStamp = currentSecond - START_TIMESTAMP;

        //2.生成序列号
        //获取当天时间
        String date = now.format(DateTimeFormatter.ofPattern("yyyy:MM:dd"));
        //自增长序列号
        long sequence = stringRedisTemplate.opsForValue().increment("icr:" + prefix + ":" + date);

        //3.拼接id
        long id = (timeStamp << 32) | sequence;
        return id;
    }

    public static void main(String[] args) {
        LocalDateTime localDateTime = LocalDateTime.of(2026, 1, 1, 0, 0, 0);
        long epochSecond = localDateTime.toEpochSecond(ZoneOffset.UTC);
        System.out.println("epochSecond = " + epochSecond );
    }

}
