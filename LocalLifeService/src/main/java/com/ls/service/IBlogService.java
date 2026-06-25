package com.ls.service;

import com.ls.dto.Result;
import com.ls.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IBlogService extends IService<Blog> {

    /**
     * 根据id查询探店博文
     * @param id
     * @return
     */
    Result queryById(Long id);

    /**
     * 点赞探店博文
     * @param id
     * @return
     */
    Result likeBlog(Long id);

    /**
     * 根据id查询点赞数量
     * @param id
     * @return
     */
    Result queryLikesById(Long id);

    /**
     * 保存博客
     * @param blog
     * @return
     */
    Result saveblog(Blog blog);

    Result queryBlogOfFollow(Long max, Integer offset);
}
