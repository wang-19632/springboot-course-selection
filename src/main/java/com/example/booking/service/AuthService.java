package com.example.booking.service;

import com.example.booking.vo.TokenVO;

public interface AuthService {
    /**
     * 注册
     *
     * @param username
     * @param password
     */
    void register(String username, String password);

    /**
     * 登录，返回 access + refresh 两张令牌
     *
     * @param username
     * @param password
     * @return
     */
    TokenVO login(String username, String password);

    /**
     * 用 refresh 令牌换一张新的 access 令牌（refresh 本身不变）
     *
     * @param refreshToken
     * @return
     */
    TokenVO refresh(String refreshToken);
}
