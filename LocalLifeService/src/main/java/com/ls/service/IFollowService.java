package com.ls.service;

import com.ls.dto.Result;
import com.ls.entity.Follow;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IFollowService extends IService<Follow> {

    /**
     * 关注用户
     * @param followUserId 关注用户id
     * @return
     */
    Result followUser(Long followUserId, Boolean isFollow);

    /**
     * 查询是否关注了用户
     * @param userId
     * @return
     */
    Result isFollowUser(Long userId);

    /**
     * 查询共同关注用户列表
     * @param followUserId 关注用户id
     * @return
     */
    Result commonFollowUser(Long followUserId);
}
