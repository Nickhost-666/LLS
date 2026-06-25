package com.ls.service;

import com.ls.dto.Result;
import com.ls.entity.VoucherOrder;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IVoucherOrderService extends IService<VoucherOrder> {

    /**
     * 用户购买优惠券
     * @param voucherId
     * @return
     */
    Result seckillVoucher(Long voucherId);


    void createVoucherOrder(VoucherOrder voucherOrder);
}