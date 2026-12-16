package com.example.booking.service.impl;

import com.example.booking.config.CacheConfig;
import com.example.booking.entity.User;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.UserStatusCache;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class UserStatusCacheImpl implements UserStatusCache {

    @Autowired
    private UserMapper userMapper;
    @Autowired
    private CacheManager cacheManager;


    /**
     * 从缓存取用户，没有则查库并写入，10秒过期
     *
     * @param userId
     * @return
     */
    public User get(Long userId) {
        Cache cache = cacheManager.getCache(CacheConfig.USER_STATUS);
        return cache.get(userId, () -> userMapper.selectById(userId));//,前面是如果命中就返回，没命中就执行后面的，后面是无参数的lambda表达式
    }

    /**
     * 清除指定用户缓存，改状态后调用
     *
     * @param userId
     */
    @Override
    public void evict(Long userId) {
        Cache cache = cacheManager.getCache(CacheConfig.USER_STATUS);
        if (cache != null) {
            cache.evict(userId);
        }
    }
}
