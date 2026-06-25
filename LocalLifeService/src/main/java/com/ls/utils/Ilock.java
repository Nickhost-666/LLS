package com.ls.utils;

public interface Ilock {

    /**
     * 获取锁
     */

    public boolean trylock(long tomeout);

    /**
     * 释放锁
     */
    public void unlock();
}
