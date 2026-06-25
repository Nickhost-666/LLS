package com.ls;

import com.ls.entity.Shop;
import com.ls.service.IShopService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.*;
import java.util.stream.Collectors;

@SpringBootTest
public class GeoTest {
    @Autowired
    private IShopService  shopService;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void loadShopData(){
        //1.查询店铺信息
        List<Shop> list = shopService.list();
        //2.按照shopId分组
        Map<Long, List<Shop>> shopMap = list.stream()
                .collect(Collectors.groupingBy(Shop::getTypeId));
        //3.保存到redis
        for (Map.Entry<Long, List<Shop>> entry : shopMap.entrySet()) {
            //得到店铺类型
            Long shopTypeId = entry.getKey();
            String key = "shop:geo:" + shopTypeId;
            //得到店铺集合
            List<Shop> value = entry.getValue();
            List<RedisGeoCommands.GeoLocation<String>> locations = new ArrayList<>(value.size());
            //封装每一个坐标
            for (Shop shop : value) {
                locations.add(new RedisGeoCommands.GeoLocation<>(
                        shop.getId().toString(),
                        new Point(shop.getX(), shop.getY())
                ));
            }
            //for (Shop shop : value) {
            //    stringRedisTemplate.opsForGeo().add(key,new Point(shop.getX(), shop.getY()),shop.getId().toString());
            //}

            //批量添加坐标
            stringRedisTemplate.opsForGeo().add(key, locations);

        }


    }

}
