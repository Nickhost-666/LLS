package com.ls.config;

import com.ls.utils.RefreshTokenInterceptor;
import com.ls.utils.loginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.annotation.Resource;

@Configuration
public class MvcConfig implements WebMvcConfigurer {
    @Resource
    private StringRedisTemplate stringRedisTemplate;


    //添加拦截器配置
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        //拦截部分请求
        registry.addInterceptor(new loginInterceptor())
                .excludePathPatterns(
                        "/shop/**",    // 查询商铺
                        "/user/code",           // 发送验证码
                        "/user/login",          // 登录// 注册
                        "/user/code",           // 发送验证码
                        "/shop/{id}",           // 查询商铺详情
                        "/shop-type/list"   ,  // 查询商铺类型列表
                        "/voucher/list/{shopId}",// 查询店铺的优惠券列表
                        "/upload/**",           // 上传相关接口
                        "/blog/hot"           // 热门博客
                ).order(1);
        //拦截诶所有请求
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate)).order(0);

    }

}
