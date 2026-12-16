package com.example.booking.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;

public class JwtUtil {

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";
    public static final String CLAIM_TOKEN_TYPE = "tokenType";

    //    设置固定密钥
    private static final String JWT_SECRET = "kf9s72nG!pR8@mT4$vB6^sK2&jL9*hD3";
    //    access 进门票 30 分钟；refresh 换票券 7 天
    private static final long ACCESS_EXPIRE_MS = 30 * 60 * 1000L;
    private static final long REFRESH_EXPIRE_MS = 7 * 24 * 60 * 60 * 1000L;

    /**
     * 获取签名密钥
     *
     * @return
     */
    public static SecretKey getSecretKey() {
        return Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 生成 access 令牌（30 分钟）
     */
    public static String generateAccess(Long userId, String username, String role) {
        return build(userId, username, role, TYPE_ACCESS, ACCESS_EXPIRE_MS);
    }

    /**
     * 生成 refresh 令牌（7 天）
     */
    public static String generateRefresh(Long userId, String username, String role) {
        return build(userId, username, role, TYPE_REFRESH, REFRESH_EXPIRE_MS);
    }

    private static String build(Long userId, String username, String role, String tokenType, long expireMs) {
        HashMap<String, Object> claims = new HashMap<>();
        claims.put("UserId", userId);
        claims.put("UserName", username);
        claims.put("Role", role);
        claims.put(CLAIM_TOKEN_TYPE, tokenType);
        Date now = new Date();
        Date expirDate = new Date(now.getTime() + expireMs);
        return Jwts.builder()
                .claims(claims)
                .issuedAt(now)
                .expiration(expirDate)
                .signWith(getSecretKey())
                .compact();
    }

    private static Claims parseOrNull(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(getSecretKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 解析jwt令牌里的用户id
     */
    public static Long getUserId(String token) {
        Claims claims = parseOrNull(token);
        if (claims == null) {
            return null;
        }
        Number userId = claims.get("UserId", Number.class);
        return userId == null ? null : userId.longValue();
    }

    /**
     * 解析jwt令牌里的角色
     */
    public static String getRole(String token) {
        Claims claims = parseOrNull(token);
        return claims == null ? null : claims.get("Role", String.class);
    }

    /**
     * 取令牌里的登录名。审计日志切面用，避免为了一个 username 再查一次 user 表。
     * 解析失败返回 null，调用方按「未记录」处理。
     */
    public static String getUsername(String token) {
        Claims claims = parseOrNull(token);
        return claims == null ? null : claims.get("UserName", String.class);
    }

    /**
     * 取令牌类型：access / refresh；解析失败返回 null
     */
    public static String getTokenType(String token) {
        Claims claims = parseOrNull(token);
        return claims == null ? null : claims.get(CLAIM_TOKEN_TYPE, String.class);
    }

    public static Date getExpiration(String token) {
        Claims claims = parseOrNull(token);
        return claims == null ? null : claims.getExpiration();
    }
}
