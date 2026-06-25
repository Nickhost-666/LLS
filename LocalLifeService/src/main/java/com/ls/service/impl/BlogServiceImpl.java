package com.ls.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.ls.dto.Result;
import com.ls.dto.ScrollResult;
import com.ls.dto.UserDTO;
import com.ls.entity.Blog;
import com.ls.entity.Follow;
import com.ls.entity.User;
import com.ls.mapper.BlogMapper;
import com.ls.service.IBlogService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ls.service.IFollowService;
import com.ls.service.IUserService;
import com.ls.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static com.ls.utils.RedisConstants.BLOG_LIKED_KEY;
import static com.ls.utils.RedisConstants.FEED_KEY;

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
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {

    @Autowired
    private BlogMapper blogMapper;
    @Autowired
    private IUserService userService;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private IFollowService followService;

    /**
     * 根据id查询探店博文
     *
     * @param id
     * @return
     */
    @Override
    public Result queryById(Long id) {
        //1.根据id查询探店博文
        Blog blog = blogMapper.selectById(id);
        if (blog == null) {
            return Result.fail("探店博文不存在");
        }

        //2.查询探店博主信息
        User user = userService.getById(blog.getUserId());

        //3.判断用户有没有点赞过
        isBlogLiked(blog);

        //4.封装博文信息
        blog.setIcon(user.getIcon());
        blog.setName(user.getNickName());


        return Result.ok(blog);
    }


    /**
     * 点赞探店博文
     *
     * @param id
     * @return
     */
    @Override
    public Result likeBlog(Long id) {

        //1.判断用户有没有点过赞
        String key = "blog:liked:" + id;
        Long userId = UserHolder.getUser().getId();
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());

        //2.如果点过赞，取消赞
        if (score != null) {
            //1.从redis中删除用户点赞的博文id
            stringRedisTemplate.opsForZSet().remove(key, userId.toString());
            //2.更新探店博文的点赞数
            this.update().setSql("liked = liked - 1").eq("id", id).update();
            return Result.ok();
        }

        //3.没点过赞,更新探店博文的点赞数
        // 点赞数加1
        boolean isSuccess = this.update().setSql("liked = liked + 1").eq("id", id).update();
        if (isSuccess) {
            //1.将用户点赞的博文id添加到redis中
            stringRedisTemplate.opsForZSet().add(key, userId.toString(), System.currentTimeMillis());
            return Result.ok();
        }
        //数据库修改失败
        stringRedisTemplate.opsForSet().remove(key, userId.toString());
        return Result.fail("点赞失败");


    }

    /**
     * 根据id查询点赞排行
     *
     * @param id
     * @return
     */
    @Override
    public Result queryLikesById(Long id) {
        //1.查询点赞前五的用户id
        String key = BLOG_LIKED_KEY + id;
        Set<String> range = stringRedisTemplate.opsForZSet().range(key, 0, 4);

        //判断点赞列表是否存在
        if (range == null || range.isEmpty()) {
            log.info("没人点赞该博文");
            return Result.ok(Collections.emptyList());
        }

        //2.查询点赞前五的用户信息
        String ids = StrUtil.join(",", range);

        List<User> users = userService.query().in("id", range).last("ORDER BY FIELD(id, " + ids + ")").list();

        //判断有没有查询到用户信息
        if (users == null || users.isEmpty()) {
            log.info("没人点赞该博文");
            return Result.ok();
        }

        //3.封装成用户DTO
        List<UserDTO> userDTOS = users.stream().
                map(user -> BeanUtil.copyProperties(user, UserDTO.class))
                .collect(Collectors.toList());
        return Result.ok(userDTOS);
    }

    /**
     * 保存博客
     *
     * @param blog
     * @return
     */
    @Override
    public Result saveblog(Blog blog) {
        Long userId = UserHolder.getUser().getId();
        blog.setUserId(userId);
        boolean isSuccess = save(blog);
        if (!isSuccess) {
            return Result.fail("保存博客失败");
        }
        //通知所有粉丝
        //1.查询粉丝列表
        List<Follow> followList = followService.query().eq("follow_user_id", userId).list();
        if (followList == null || followList.isEmpty()) {
            log.info("用户没有粉丝");
            return Result.ok(blog.getId());
        }
        for (Follow follow : followList) {
            //获取粉丝的id
            Long id = follow.getUserId();
            //发送通知，也就是存入到粉丝的ZSet集合
            stringRedisTemplate.opsForZSet().add(FEED_KEY + id, blog.getId().toString(), System.currentTimeMillis());
        }


        return Result.ok(blog.getId());
    }

    /**
     * 滚动查询探店博文
     *
     * @param max    最大id
     * @param offset 偏移量
     * @return
     */
    @Override
    public Result queryBlogOfFollow(Long max, Integer offset) {
        //1.查询博客ids

        //1.1获取当前用户id
        Long userId = UserHolder.getUser().getId();

        //1.2查询粉丝的收件箱,通过分数查询

        Set<ZSetOperations.TypedTuple<String>> typedTuples = stringRedisTemplate
                .opsForZSet()
                .reverseRangeByScoreWithScores(FEED_KEY + userId, 0, max, offset, 2);
        //1.3判断非空
        if (typedTuples == null || typedTuples.isEmpty()) {
            log.info("收件箱为空");
            ScrollResult scrollResult = new ScrollResult();
            scrollResult.setList(Collections.emptyList());
            scrollResult.setMinTime(max);
            scrollResult.setOffset(offset);
            return Result.ok(scrollResult);
        }

        List<Long> ids = new ArrayList<>(typedTuples.size());
        long mingTime = 0L;
        int nums = 1;
        //1.4解析数据
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            //获取id
            ids.add(Long.parseLong(typedTuple.getValue()));
            //获取score和与最小值相同的博文数量
            long time = typedTuple.getScore().longValue();
            if (time == mingTime) {
                nums++;
            } else {
                //如果不一样，重置计数器和最小值
                mingTime = time;
                nums = 1;
            }
        }

        //2查询博客
        List<Blog> blogs = getBlogs(ids);
        //2.1封装结果
        ScrollResult scrollResult = new ScrollResult();
        scrollResult.setList(blogs);
        scrollResult.setMinTime(mingTime);
        scrollResult.setOffset(nums);
        return Result.ok(scrollResult);
    }


    //根据ids查询探店博文
    private List<Blog> getBlogs(List<Long> ids) {
        //2.1根据ids查询探店博文
        String idsStr = StrUtil.join(",", ids);
        List<Blog> blogs = this.query().in("id", ids).last("ORDER BY FIELD(id, " + idsStr + ")").list();
        //2.2查询探店博主信息
        for (Blog blog : blogs) {
            User user = userService.getById(blog.getUserId());
            //3.判断用户有没有点赞过
            isBlogLiked(blog);
            //4.封装博文信息
            blog.setIcon(user.getIcon());
            blog.setName(user.getNickName());
        }
        return blogs;
    }


    //判断用户有没有点赞过
    private void isBlogLiked(Blog blog) {
        String key = BLOG_LIKED_KEY + blog.getId();
        UserDTO user = UserHolder.getUser();
        ////如果用户没有登录，直接返回
        //if (user == null) {
        //    log.info("用户没有登录,不能判断是否点赞过");
        //    return;
        //}
        Long userId = user.getId();
        Double score = stringRedisTemplate.opsForZSet().score(key, userId.toString());
        blog.setIsLike(score != null);
    }

}
