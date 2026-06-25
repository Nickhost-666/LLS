-- 1.参数列表
-- 1.1 优惠券id
local voucherId = ARGV[1]
-- 1.2 用户id
local userId = ARGV[2]
-- 1.3 订单id
local orderId = ARGV[3]


-- 2.数据key
-- 2.1 优惠券库存
local stockKey = "seckill:stock:" .. voucherId
-- 2.2 订单key（用于记录已购买的用户）
local orderKey = "seckill:order:" .. voucherId

-- 3.判断库存是否充足
local stock = redis.call('get', stockKey)
if not stock then
    return 1
end

if tonumber(stock) <= 0 then
    return 1
end

-- 4.库存充足，判断用户是否已经下单
if redis.call('sismember', orderKey, userId) == 1 then
    return 2
end

-- 5.用户未下单，执行扣减库存和记录订单
-- 5.1 扣减库存（decr是原子操作）
redis.call('decr', stockKey)
-- 5.2 将用户添加到已购买集合中
redis.call('sadd', orderKey, userId)
-- 5.3 发送消息到消息队列
redis.call('xadd', 'stream.orders', '*', 'id', orderId, 'userId', userId, 'voucherId', voucherId)


-- 6.返回0表示成功
return 0

