package com.ls.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ls.dto.LoginFormDTO;
import com.ls.dto.Result;
import com.ls.dto.UserDTO;
import com.ls.entity.User;
import com.ls.mapper.UserMapper;
import com.ls.service.IUserService;
import com.ls.utils.RegexUtils;
import com.ls.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.ls.utils.RedisConstants.*;
import static com.ls.utils.SystemConstants.USER_NICK_NAME_PREFIX;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    private final StringRedisTemplate stringRedisTemplate;

    public UserServiceImpl(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 发送手机验证码
     *
     * @param phone
     * @param session
     * @return
     */
    @Override
    public Result sendCode(String phone, HttpSession session) {
        //1.校验手机号
        if (RegexUtils.isPhoneInvalid(phone)) {
            log.error("手机号格式错误:{}", phone);
            //如果不符合格式返回错误信息
            return Result.fail("手机号格式错误");
        }
        //2.生成验证码
        String code = RandomUtil.randomNumbers(6);

        //3.保存验证码到redis
        //session.setAttribute("code",code);
        stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY + phone, code, LOGIN_CODE_TTL, TimeUnit.MINUTES);

        //4.发送验证码
        log.debug("发送验证码成功:{}", code);

        //5.返回结果
        return Result.ok();
    }

    /**
     * 登录功能
     *
     * @param loginForm
     * @param session
     * @return
     */
    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        //1.校验手机号
        String phone = loginForm.getPhone();
        if (RegexUtils.isPhoneInvalid(phone)) {
            log.error("手机号格式错误:{}", phone);
            //如果不符合格式返回错误信息
            return Result.fail("手机号格式错误");
        }

        //2.校验验证码
        String code = loginForm.getCode();//获取用户输入的验证码
        String cacheCode = stringRedisTemplate.opsForValue().get(LOGIN_CODE_KEY + phone);//从redis中获取验证码
        if (code == null || !code.equals(cacheCode)) {//如果为null说明没存过
            log.error("验证码错误:{}", code);
            //如果验证码错误返回错误信息
            return Result.fail("验证码错误");
        }

        //3.查询手机号
        User user = query().eq("phone", phone).one();
        if (user == null) {
            log.error("手机号不存在,自动注册: {}", phone);
            //用户不存在，自动注册
            user = createUserWithPhone(phone);
        }

        ////4.保存用户到session
        //session.setAttribute("user",user);

        //4.保存用户信息到redis
        //生成token
        String token = UUID.randomUUID().toString();
        //存储user对象
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        //将long类型转为string
        Map<String, Object> map = BeanUtil.beanToMap(
                userDTO,
                new HashMap<>(),
                CopyOptions.create().
                        setIgnoreNullValue(true).
                        setFieldValueEditor((field, value) -> value.toString()));

        stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY + token, map);

        //设置有效期
        stringRedisTemplate.expire(LOGIN_USER_KEY + token, LOGIN_USER_TTL, TimeUnit.MINUTES);
        //5.返回结果
        log.debug("登录成功:{}", user);
        log.info("生成token:{}", token);
        return Result.ok(token);
    }

    /**
     * 用户签到
     * @return
     */
    @Override
    public Result sign() {
        //1.获取当前用户
        Long userId = UserHolder.getUser().getId();
        //2.获取签到日期
        LocalDateTime now = LocalDateTime.now();
        //3.拼接key
        String key = USER_SIGN_KEY + userId + ":" + now.format(DateTimeFormatter.ofPattern("yyyy/MM"));
        //4.存入redis
        //获取今天是第几天
        int today = now.getDayOfMonth() - 1;
        //设置第几天为1
        Boolean b = stringRedisTemplate.opsForValue().setBit(key, today, true);
        if(BooleanUtil.isTrue(b)){
            return Result.fail("您已签到过");
        }
        return Result.ok();
    }

    /**
     * 统计截止到今天的连续签到次数
     * @return
     */
    @Override
    public Result countSign() {
        //1.获取当前用户
        Long userId = UserHolder.getUser().getId();
        //2.获取签到日期
        LocalDateTime now = LocalDateTime.now();
        //3.拼接key
        String key = USER_SIGN_KEY + userId + ":" + now.format(DateTimeFormatter.ofPattern("yyyy/MM"));
        //4.获取今天是第几天
        int today = now.getDayOfMonth() - 1;
        //5.取出签到数据
        List<Long> result = stringRedisTemplate.opsForValue().bitField(
                key,
                BitFieldSubCommands.create()
                        .get(BitFieldSubCommands.BitFieldType.unsigned(today + 1))
                        .valueAt(0)
        );

        if (result == null || result.isEmpty()) {
            return Result.ok(0);
        }
        //6.统计连续签到次数（从今天往前数）
        long num = result.get(0);
        int count = 0;
       while(true){
           if((num & 1) == 1){
               count++;
           }else{
               break;
           }
           num >>>= 1;
       }
        return Result.ok(count);
    }

    private User createUserWithPhone(String phone) {
        //1.创建用户
        User user = new User();
        user.setPhone(phone);
        user.setNickName(USER_NICK_NAME_PREFIX + RandomUtil.randomString(8));
        //2.保存用户
        save(user);
        return user;
    }
}
