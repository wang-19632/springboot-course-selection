package com.example.booking.controller;

import com.example.booking.common.Result;
import com.example.booking.dto.RefreshDTO;
import com.example.booking.entity.User;
import com.example.booking.service.AuthService;
import com.example.booking.service.TokenBlacklistService;
import com.example.booking.util.JwtUtil;
import com.example.booking.vo.TokenVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;
    @Mock
    private TokenBlacklistService tokenBlacklistService;

    @InjectMocks
    private AuthController controller;

    private User loginReq() {
        User u = new User();
        u.setUsername("student01");
        u.setPassword("123456");
        return u;
    }

    @Test
    @DisplayName("登录接口：原样包装 TokenVO（两张令牌）")
    void login_returnsBothTokens() {
        TokenVO tokens = new TokenVO("access-1", "refresh-1");
        when(authService.login("student01", "123456")).thenReturn(tokens);

        Result<TokenVO> result = controller.login(loginReq());

        assertEquals(0, result.getCode());
        assertSame(tokens, result.getData());
        assertEquals("access-1", result.getData().getAccessToken());
        assertEquals("refresh-1", result.getData().getRefreshToken());
    }

    @Test
    @DisplayName("刷新接口：把 DTO 里的 refreshToken 交给 service")
    void refresh_delegatesRefreshToken() {
        RefreshDTO dto = new RefreshDTO();
        dto.setRefreshToken("refresh-1");
        TokenVO tokens = new TokenVO("access-2", "refresh-1");
        when(authService.refresh("refresh-1")).thenReturn(tokens);

        Result<TokenVO> result = controller.refresh(dto);

        assertEquals(0, result.getCode());
        assertSame(tokens, result.getData());
    }

    @Test
    @DisplayName("登出接口：access 与 refresh 两张令牌都要写进黑名单")
    void logout_blacklistsBothTokens() {
        String access = JwtUtil.generateAccess(1L, "student01", "STUDENT");
        String refresh = JwtUtil.generateRefresh(1L, "student01", "STUDENT");
        RefreshDTO dto = new RefreshDTO();
        dto.setRefreshToken(refresh);

        controller.logout("Bearer " + access, dto);

        verify(tokenBlacklistService).blacklist(eq(access), any(Date.class));
        verify(tokenBlacklistService).blacklist(eq(refresh), any(Date.class));
    }

    @Test
    @DisplayName("登出接口：不带 body 时只拉黑 access，不报错")
    void logout_withoutBody_onlyBlacklistsAccess() {
        String access = JwtUtil.generateAccess(1L, "student01", "STUDENT");

        Result<Void> result = controller.logout("Bearer " + access, null);

        assertEquals(0, result.getCode());
        verify(tokenBlacklistService, times(1)).blacklist(anyString(), any(Date.class));
        verify(tokenBlacklistService).blacklist(eq(access), any(Date.class));
    }

    @Test
    @DisplayName("登出接口：Authorization 不是 Bearer 时不拉黑")
    void logout_nonBearer_doesNothing() {
        controller.logout("Basic abc", null);
        verify(tokenBlacklistService, never()).blacklist(anyString(), any(Date.class));
    }
}
