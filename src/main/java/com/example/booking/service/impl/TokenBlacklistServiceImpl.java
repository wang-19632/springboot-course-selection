package com.example.booking.service.impl;

import com.example.booking.service.TokenBlacklistService;
import com.google.common.hash.Hashing;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class TokenBlacklistServiceImpl implements TokenBlacklistService {

    private static final String KEY_PREFIX = "jwt:blacklist:";

    private final StringRedisTemplate redisTemplate;

    public TokenBlacklistServiceImpl(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void blacklist(String token, Date expiry) {
        if (token == null || expiry == null) {
            return;
        }
        long remain = Duration.between(LocalDateTime.now(), toLocal(expiry)).getSeconds();
        if (remain <= 0) {
            return;                     // token 本身已过期，写它没意义
        }
        try {
            redisTemplate.opsForValue().set(key(token), "1", remain, TimeUnit.SECONDS);
        } catch (Exception e) {
            // 写失败不影响登出接口返回，但意味着这个 token 还能继续用
            log.warn("写登出黑名单失败", e);
        }
    }

    /**
     * Redis 不可用时返回 false（宽松降级）：宁可登出暂时失效，也不要全站 401
     */
    public boolean isBlacklisted(String token) {
        if (token == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(key(token)));
        } catch (Exception e) {
            log.warn("查登出黑名单失败，按未命中处理", e);
            return false;
        }
    }

    /**
     * key 存 sha256 摘要而不是原文：长度固定 32 位，Redis 里也看不到 token
     */
    private String key(String token) {
        return KEY_PREFIX + Hashing.sha256().hashString(token,StandardCharsets.UTF_8);
    }

    private LocalDateTime toLocal(Date date) {
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }
}
