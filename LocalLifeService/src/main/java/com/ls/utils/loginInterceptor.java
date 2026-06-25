package com.ls.utils;

import com.ls.dto.UserDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@Slf4j
public class loginInterceptor implements HandlerInterceptor {


    /**
     * 登录校验
     * @param request
     * @param response
     * @param handler
     * @return
     * @throws Exception
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {

        //1.判断用户是否存在
        UserDTO user = UserHolder.getUser();
        //如果用户存在,则放行
        if(user != null){
            log.info("登录校验通过");
            return true;
        }else{
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            log.info("登录校验失败");
            return false;
        }


    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {

    }
}
