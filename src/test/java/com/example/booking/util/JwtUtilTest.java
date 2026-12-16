package com.example.booking.util;


import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


public class JwtUtilTest {

    private static final Long USER_ID = 1001L;
    private static final String USERNAME = "student01";
    private static final String ROLE = "STUDENT";

    @Test
    @DisplayName("access：生成后解析，userId 一致")
    void generateAccess_thenGetUserId_shouldReturnSameId() {
        String token = JwtUtil.generateAccess(USER_ID, USERNAME, ROLE);
        assertEquals(USER_ID, JwtUtil.getUserId(token));
    }

    @Test
    @DisplayName("access：生成后解析，角色一致")
    void generateAccess_thenGetRole_shouldReturnRole() {
        String token = JwtUtil.generateAccess(USER_ID, USERNAME, ROLE);
        assertEquals(ROLE, JwtUtil.getRole(token));
    }

    @Test
    @DisplayName("access：tokenType 为 access")
    void generateAccess_tokenTypeIsAccess() {
        String token = JwtUtil.generateAccess(USER_ID, USERNAME, ROLE);
        assertEquals(JwtUtil.TYPE_ACCESS, JwtUtil.getTokenType(token));
    }

    @Test
    @DisplayName("refresh：tokenType 为 refresh，且与 access 不是同一个串")
    void generateRefresh_tokenTypeIsRefresh() {
        String refresh = JwtUtil.generateRefresh(USER_ID, USERNAME, ROLE);
        String access = JwtUtil.generateAccess(USER_ID, USERNAME, ROLE);
        assertEquals(JwtUtil.TYPE_REFRESH, JwtUtil.getTokenType(refresh));
        assertNotEquals(access, refresh);
        assertEquals(USER_ID, JwtUtil.getUserId(refresh));
        assertEquals(ROLE, JwtUtil.getRole(refresh));
    }

    @Test
    @DisplayName("格式非法的 token 返回 null，不抛异常")
    void getters_shouldReturnNull_whenTokenMalformed() {
        assertNull(JwtUtil.getUserId("not-a-jwt"));
        assertNull(JwtUtil.getRole("not-a-jwt"));
        assertNull(JwtUtil.getTokenType("not-a-jwt"));
    }

    @Test
    @DisplayName("签名被篡改的 token 返回 null")
    void getRole_shouldReturnNull_whenTokenTampered() {
        String token = JwtUtil.generateAccess(USER_ID, USERNAME, ROLE);
        String tampered = token.substring(0, token.length() - 3) + "abc";
        assertNull(JwtUtil.getUserId(tampered));
        assertNull(JwtUtil.getRole(tampered));
        assertNull(JwtUtil.getUsername(tampered));
        assertNull(JwtUtil.getTokenType(tampered));
        assertNull(JwtUtil.getExpiration(tampered));
    }

    @Test
    @DisplayName("生成后解析，登录名一致")
    void generate_thenGetUsername_shouldReturnSameName() {
        String token = JwtUtil.generateAccess(USER_ID, USERNAME, ROLE);
        assertEquals(USERNAME, JwtUtil.getUsername(token));
    }

    @Test
    @DisplayName("access 过期时间约等于 30 分钟后")
    void generateAccess_expiresInAboutThirtyMinutes() {
        long before = System.currentTimeMillis();
        String token = JwtUtil.generateAccess(USER_ID, USERNAME, ROLE);
        var expiration = JwtUtil.getExpiration(token);
        long after = System.currentTimeMillis();
        assertNotNull(expiration);
        long exp = expiration.getTime();
        long expected = 30 * 60 * 1000L;
        assertTrue(exp >= before + expected - 1000, "access 过期时间不应早于 30 分钟后");
        assertTrue(exp <= after + expected + 1000, "access 过期时间不应晚于 30 分钟后");
    }

    @Test
    @DisplayName("refresh 过期时间约等于 7 天后")
    void generateRefresh_expiresInAboutSevenDays() {
        long before = System.currentTimeMillis();
        String token = JwtUtil.generateRefresh(USER_ID, USERNAME, ROLE);
        var expiration = JwtUtil.getExpiration(token);
        long after = System.currentTimeMillis();
        assertNotNull(expiration);
        long exp = expiration.getTime();
        long expected = 7L * 24 * 60 * 60 * 1000L;
        assertTrue(exp >= before + expected - 1000, "refresh 过期时间不应早于 7 天后");
        assertTrue(exp <= after + expected + 1000, "refresh 过期时间不应晚于 7 天后");
    }

    @Test
    @DisplayName("空串返回 null，不抛异常")
    void getters_shouldReturnNull_whenTokenBlank() {
        assertNull(JwtUtil.getUserId(""));
        assertNull(JwtUtil.getRole(""));
        assertNull(JwtUtil.getUsername(""));
        assertNull(JwtUtil.getTokenType(""));
    }

}
