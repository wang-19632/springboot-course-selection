package com.example.booking.controller;

import com.example.booking.annotation.RateLimit;
import com.example.booking.common.Result;
import com.example.booking.dto.RefreshDTO;
import com.example.booking.entity.User;
import com.example.booking.service.AuthService;
import com.example.booking.service.TokenBlacklistService;
import com.example.booking.util.JwtUtil;
import com.example.booking.vo.TokenVO;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Date;

/**
 * 登录注册相关接口
 */
@RestController
@RequestMapping("/auth")
@Slf4j
public class AuthController {

    @Autowired
    private AuthService authService;
    @Autowired
    private TokenBlacklistService tokenBlacklistService;


    @PostMapping("/register")
    public Result<String> register(@RequestBody User req) {
        log.info("注册：{}", req.getUsername());
        authService.register(req.getUsername(), req.getPassword());
        return Result.ok(null);
    }

    @PostMapping("/login")
    @RateLimit(permitsPerSecond = 0.17) //登录限流，约 10 次/分钟
    public Result<TokenVO> login(@RequestBody User req) {
        log.info("登录：{}", req.getUsername());
        TokenVO tokens = authService.login(req.getUsername(), req.getPassword());
        return Result.ok(tokens);
    }

    /**
     * 用 refresh 令牌换新的 access 令牌；该接口在 WebConfig 里放行，不带 Authorization
     */
    @PostMapping("/refresh")
    public Result<TokenVO> refresh(@RequestBody @Valid RefreshDTO dto) {
        return Result.ok(authService.refresh(dto.getRefreshToken()));
    }


    @GetMapping("/me")
    public Result<Long> me(@RequestAttribute("userId") Long userId) {
        return Result.ok(userId);
    }

    /**
     * 退出登录：header 里的 access 和 body 里的 refresh 都要拉黑
     */
    @PostMapping("/logout")
    public Result<Void> logout(@RequestHeader("Authorization") String authorization,
                               @RequestBody(required = false) RefreshDTO dto) {
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            Date expiry = JwtUtil.getExpiration(token);
            tokenBlacklistService.blacklist(token, expiry);
        }
        if (dto != null && dto.getRefreshToken() != null && !dto.getRefreshToken().isBlank()) {
            String refreshToken = dto.getRefreshToken();
            tokenBlacklistService.blacklist(refreshToken, JwtUtil.getExpiration(refreshToken));
        }
        return Result.ok(null);
    }
}
