package com.ls;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

@SpringBootTest
public class UVTest {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Test
    public void testUV() {
        String[] msg = new String[100000];
        for (int i = 0; i < msg.length; i++) {
            msg[i] = String.valueOf(i);
            stringRedisTemplate.opsForHyperLogLog().add("hl3", msg[i]);
        }

        Long count = stringRedisTemplate.opsForHyperLogLog().size("hl3");
        System.out.println("uv数量：" + count);
    }
}
