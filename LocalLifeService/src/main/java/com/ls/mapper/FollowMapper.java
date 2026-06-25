package com.ls.mapper;

import com.ls.entity.Follow;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 *  Mapper 接口
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface FollowMapper extends BaseMapper<Follow> {

    /**
     * 查询是否关注了用户
     */
    @Select("select * from tb_follow where user_id = #{userId} and follow_user_id = #{followUserId}")
    Follow isFollowUser(Long userId, Long followUserId);
}
