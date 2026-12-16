package com.example.booking.service;

import com.example.booking.entity.User;

public interface UserStatusCache {

    /**
     * 从缓存取用户，没有则查库并写入，10秒过期
     * @param userId
     * @return
     */
    User get(Long userId);

    /**
     * 清除指定用户缓存，改状态后调用
     * @param userId
     */
    void evict(Long userId);
}
