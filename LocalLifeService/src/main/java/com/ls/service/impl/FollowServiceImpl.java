package com.ls.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.ls.dto.Result;
import com.ls.dto.UserDTO;
import com.ls.entity.Follow;
import com.ls.entity.User;
import com.ls.mapper.FollowMapper;
import com.ls.service.IFollowService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ls.service.IUserService;
import com.ls.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    private final FollowMapper followMapper;
    private final StringRedisTemplate stringRedisTemplate;
    @Autowired
    private IUserService userService;

    public FollowServiceImpl(FollowMapper followMapper, StringRedisTemplate stringRedisTemplate) {
        this.followMapper = followMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 关注用户
     *
     * @param followUserId
     * @return
     */
    @Override
    public Result followUser(Long followUserId, Boolean isFollow) {

        // 1.获取当前登录用户
        Long userId = UserHolder.getUser().getId();
        String key = "follow:" + userId;

        // 用户不能关注自己
        if (userId.equals(followUserId)) {
            log.info("用户不能关注自己");
            return Result.fail("用户不能关注自己");
        }


        //2..如果是取关操作
        if (!isFollow) {

            // 判断是否关注了用户
            Follow follow = followMapper.isFollowUser(userId, followUserId);
            if (follow == null) {
                return Result.fail("用户未关注该用户");
            }
            // 4.删除关注记录
            removeById(follow.getId());
            //删除redis中的数据
            stringRedisTemplate.opsForSet().remove(key, followUserId.toString());
            // 5.返回结果
            return Result.ok();
        }

        // 4.如果是关注操作
        // 判断是否关注了用户
        // 根据userId查询关联用户
        Follow follow = followMapper.isFollowUser(userId, followUserId);
        if (follow != null) {
            return Result.fail("您已关注该用户");
        }
        // 新建关注对象
        follow = new Follow();
        follow.setUserId(userId);
        follow.setFollowUserId(followUserId);
        follow.setCreateTime(LocalDateTime.now());

        // 保存关注
        boolean save = save(follow);

        // 返回结果
        if (save) {
            // 关注成功
            log.info("关注成功，用户id：{}，关注用户id：{}", userId, followUserId);
            // 数据库保存成功，添加到redis
            stringRedisTemplate.opsForSet().add(key, followUserId.toString());
            return Result.ok();
        }
        return Result.fail("关注失败");
    }

    /**
     * 查询是否关注了用户
     *
     * @param followUserId
     * @return
     */
    @Override
    public Result isFollowUser(Long followUserId) {
        //1.根据userId查询用户
        Long userId = UserHolder.getUser().getId();
        //2.根据userId查询用户是否关注了followUserId
        Follow follow = followMapper.isFollowUser(userId, followUserId);

        //3.判断是否关注了用户
        if (follow == null) {
            return Result.ok(false);
        }
        //4.返回关注结果
        return Result.ok(true);
    }

    /**
     * 查询共同关注用户列表
     *
     * @param followUserId
     * @return
     */
    @Override
    public Result commonFollowUser(Long followUserId) {

        Long userId = UserHolder.getUser().getId();
        String key1 = "follow:" + userId;
        String key2 = "follow:" + followUserId;
        // 2.查询共同关注用户列表
        //redis中查询两个集合的交集
        Set<String> set = stringRedisTemplate.opsForSet().intersect(key1, key2);
        //如果为空，返回空列表
        if(set == null || set.isEmpty()){
            return Result.ok(Collections.emptyList());
        }
        // 3.根据用户id查询用户信息
        List<User> users = userService.listByIds(set.stream().map(Long::parseLong).collect(Collectors.toList()));

        // 4.转换为用户DTO
        List<UserDTO> userDTOList = users.stream().map(user -> {
            return BeanUtil.copyProperties(user, UserDTO.class);
        }).collect(Collectors.toList());


        return Result.ok(userDTOList);
    }

}
