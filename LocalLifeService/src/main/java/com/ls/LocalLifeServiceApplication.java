package com.ls;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@MapperScan("com.ls.mapper")
@SpringBootApplication
@EnableAspectJAutoProxy(proxyTargetClass = true, exposeProxy = true)// 开启AspectJ代理，代理目标类
public class LocalLifeServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(LocalLifeServiceApplication.class, args);
    }

}
