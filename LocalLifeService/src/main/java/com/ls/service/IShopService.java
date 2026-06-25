package com.ls.service;

import com.ls.dto.Result;
import com.ls.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IShopService extends IService<Shop> {

    /**
     * 更新商铺信息
     *
     * @param shop 商铺数据
     * @return 无
     */
    Result uodate(Shop shop);


    /**
     * 查询商铺信息
     */

    Result queryById(Long id);

    /**
     * 根据商铺类型分页查询商铺信息
     *
     * @param typeId    商铺类型
     * @param current   页码
     * @param x         经度
     * @param y         纬度
     * @return 商铺列表
     */
    Result queryShopByType(Integer typeId, Integer current, Double x, Double y);
}
