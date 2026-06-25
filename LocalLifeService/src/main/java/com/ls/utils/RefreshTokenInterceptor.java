package com.ls.utils;

import cn.hutool.core.bean.BeanUtil;
import com.ls.dto.UserDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.ls.utils.RedisConstants.LOGIN_USER_KEY;
import static com.ls.utils.RedisConstants.LOGIN_USER_TTL;

@Slf4j
public class RefreshTokenInterceptor implements HandlerInterceptor {
    private StringRedisTemplate stringRedisTemplate;

    public RefreshTokenInterceptor(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 刷新token有效期
     * @param request
     * @param response
     * @param handler
     * @return
     * @throws Exception
     */

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        //1.判断用户是否存在
        String token = request.getHeader("authorization");

        if (token == null || token.length() == 0) {
           return true;
        }
        //2.如果存在,从redis中取出user对象,保存到threadlocal
        Map<Object, Object> usermap = stringRedisTemplate.opsForHash().entries(LOGIN_USER_KEY + token);

        log.info("usermap:{}",usermap);

        //判断token是否有效
        if(usermap.isEmpty()){
            log.info("token无效");
            return true;
        }

        //如果存在,保存到threadlocal
        UserDTO userDTO = BeanUtil.fillBeanWithMap(usermap,new UserDTO(),false);
        UserHolder.saveUser(userDTO);

        //3.刷新token有效期

       stringRedisTemplate.expire(LOGIN_USER_KEY + token, LOGIN_USER_TTL, TimeUnit.MINUTES);

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {

    }
}
