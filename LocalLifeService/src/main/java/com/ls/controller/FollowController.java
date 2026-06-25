package com.ls.controller;


import com.ls.dto.Result;
import com.ls.service.IFollowService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Slf4j
@RestController
@RequestMapping("/follow")
public class FollowController {
    @Autowired
    private IFollowService followService;

    /**
     * 关注用户
     */
    @PutMapping("/{followUserId}/{isFollow}")
    public Result followUser(@PathVariable Long followUserId, @PathVariable Boolean isFollow) {
        log.info("关注用户:{}", followUserId);
        return  followService.followUser(followUserId, isFollow);
    }



    /**
     * 查询是否关注了用户
     */
    @GetMapping("/or/not/{followUserId}")
    public Result isFollowUser(@PathVariable Long followUserId) {
        log.info("查询是否关注了用户:{}", followUserId);
        return  followService.isFollowUser(followUserId);
    }


    /**
     * 查询共同关注用户列表
     */
    @GetMapping("/common/{followUserId}")
    public Result commonFollowUser(@PathVariable Long followUserId) {
        log.info("查询共同关注用户列表:{}", followUserId);
        return  followService.commonFollowUser(followUserId);

    }


}
