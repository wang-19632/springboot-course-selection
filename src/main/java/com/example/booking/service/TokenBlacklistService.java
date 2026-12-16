package com.example.booking.service;

import java.util.Date;

public interface TokenBlacklistService {

    /**
     * 把 token 写进黑名单，TTL = 剩余有效期
     * @param token
     * @param expiry
     */
    void blacklist(String token, Date expiry);

    /**
     * 查黑名单，Redis 异常时返回 false(宽松降级)
     * @param token
     * @return
     */
    boolean isBlacklisted(String token);
}
