package com.example.booking.service.impl;

import com.example.booking.entity.User;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.TokenBlacklistService;
import com.example.booking.util.JwtUtil;
import com.example.booking.vo.TokenVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private TokenBlacklistService tokenBlacklistService;

    @InjectMocks
    private AuthServiceImpl service;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    @DisplayName("注册：密码不足 6 位被拒绝，不查库")
    void register_shortPassword_rejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.register("newbie", "12345"));
        assertEquals("密码至少 6 位", ex.getMessage());
        verify(userMapper, never()).selectOne(any());
        verify(userMapper, never()).insert(any(User.class));
    }

    @Test
    @DisplayName("注册：密码为 null 被拒绝")
    void register_nullPassword_rejected() {
        assertThrows(IllegalArgumentException.class, () -> service.register("newbie", null));
        verify(userMapper, never()).insert(any(User.class));
    }

    @Test
    @DisplayName("注册：用户名已存在被拒绝")
    void register_duplicateUsername_rejected() {
        when(userMapper.selectOne(any())).thenReturn(new User());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.register("student01", "123456"));
        assertEquals("用户名已存在", ex.getMessage());
        verify(userMapper, never()).insert(any(User.class));
    }

    @Test
    @DisplayName("注册：成功入库为 STUDENT，密码存 BCrypt 密文而非明文")
    void register_success_hashesPasswordAndForcesStudentRole() {
        when(userMapper.selectOne(any())).thenReturn(null);
        when(userMapper.insert(any(User.class))).thenReturn(1);

        service.register("newbie", "secret123");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        User saved = captor.getValue();
        assertEquals("newbie", saved.getUsername());
        assertEquals("STUDENT", saved.getRole());
        assertEquals(1, saved.getStatus());
        assertNotNull(saved.getPassword());
        assertTrue(!saved.getPassword().equals("secret123"), "不能存明文");
        assertTrue(saved.getPassword().startsWith("$2"), "应为 BCrypt 密文");
        assertTrue(encoder.matches("secret123", saved.getPassword()));
    }

    @Test
    @DisplayName("登录：成功返回 access + refresh 两张令牌，access 带用户 id 与角色")
    void login_success_returnsAccessAndRefresh() {
        User u = new User();
        u.setId(1L);
        u.setUsername("student01");
        u.setPassword(encoder.encode("123456"));
        u.setRole("STUDENT");
        u.setStatus(1);
        when(userMapper.selectOne(any())).thenReturn(u);

        TokenVO tokens = service.login("student01", "123456");

        assertNotNull(tokens);
        String access = tokens.getAccessToken();
        String refresh = tokens.getRefreshToken();
        assertNotNull(access);
        assertNotNull(refresh);
        assertEquals(JwtUtil.TYPE_ACCESS, JwtUtil.getTokenType(access));
        assertEquals(JwtUtil.TYPE_REFRESH, JwtUtil.getTokenType(refresh));
        assertEquals(1L, JwtUtil.getUserId(access));
        assertEquals("STUDENT", JwtUtil.getRole(access));
        assertEquals("student01", JwtUtil.getUsername(access));
        assertEquals(1L, JwtUtil.getUserId(refresh));
    }

    @Test
    @DisplayName("登录：用户不存在与密码错误返回同一提示，防用户名枚举")
    void login_failure_messagesIdentical() {
        when(userMapper.selectOne(any())).thenReturn(null);
        IllegalArgumentException missing = assertThrows(IllegalArgumentException.class,
                () -> service.login("ghost", "123456"));

        User u = new User();
        u.setPassword(encoder.encode("right-password"));
        u.setRole("STUDENT");
        u.setStatus(1);
        when(userMapper.selectOne(any())).thenReturn(u);
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> service.login("student01", "wrong-password"));

        assertEquals("用户名或密码错误", missing.getMessage());
        assertEquals(missing.getMessage(), wrong.getMessage());
    }

    @Test
    @DisplayName("登录：密码为 null 不抛 500，按密码错误处理")
    void login_nullPassword_treatedAsWrong() {
        User u = new User();
        u.setPassword(encoder.encode("123456"));
        when(userMapper.selectOne(any())).thenReturn(u);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.login("student01", null));
        assertEquals("用户名或密码错误", ex.getMessage());
    }

    @Test
    @DisplayName("登录：已禁用账号被拒绝")
    void login_disabled_rejected() {
        User u = new User();
        u.setId(4L);
        u.setUsername("student04");
        u.setPassword(encoder.encode("123456"));
        u.setRole("STUDENT");
        u.setStatus(0);
        when(userMapper.selectOne(any())).thenReturn(u);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.login("student04", "123456"));
        assertEquals("账号已禁用", ex.getMessage());
    }

    // ---------------- refresh ----------------

    @Test
    @DisplayName("刷新：用 refresh 换到新 access，角色取库里的当前值，refresh 原样返回")
    void refresh_success_returnsNewAccessWithDbRole() {
        String refresh = JwtUtil.generateRefresh(2L, "student02", "STUDENT");
        when(tokenBlacklistService.isBlacklisted(refresh)).thenReturn(false);
        User u = new User();
        u.setId(2L);
        u.setUsername("student02");
        u.setRole("TEACHER"); // 库里的角色已变化，新 access 必须用这个
        u.setStatus(1);
        when(userMapper.selectById(2L)).thenReturn(u);

        TokenVO tokens = service.refresh(refresh);

        String access = tokens.getAccessToken();
        assertEquals(JwtUtil.TYPE_ACCESS, JwtUtil.getTokenType(access));
        assertEquals(2L, JwtUtil.getUserId(access));
        assertEquals("TEACHER", JwtUtil.getRole(access));
        assertEquals(refresh, tokens.getRefreshToken());
    }

    @Test
    @DisplayName("刷新：拿 access 来调 refresh 被拒绝，且不查黑名单、不查库")
    void refresh_rejectsAccessToken() {
        String access = JwtUtil.generateAccess(2L, "student02", "STUDENT");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.refresh(access));

        assertEquals("刷新令牌无效或已过期", ex.getMessage());
        verify(tokenBlacklistService, never()).isBlacklisted(anyString());
        verify(userMapper, never()).selectById(anyLong());
    }

    @Test
    @DisplayName("刷新：令牌为空 / 乱码被拒绝")
    void refresh_rejectsMalformedToken() {
        assertThrows(IllegalArgumentException.class, () -> service.refresh(null));
        assertThrows(IllegalArgumentException.class, () -> service.refresh("not-a-jwt"));
        verify(tokenBlacklistService, never()).isBlacklisted(anyString());
    }

    @Test
    @DisplayName("刷新：refresh 在黑名单里被拒绝")
    void refresh_rejectsBlacklistedRefresh() {
        String refresh = JwtUtil.generateRefresh(2L, "student02", "STUDENT");
        when(tokenBlacklistService.isBlacklisted(refresh)).thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.refresh(refresh));

        assertEquals("登录已失效，请重新登录", ex.getMessage());
        verify(userMapper, never()).selectById(anyLong());
    }

    @Test
    @DisplayName("刷新：用户不存在或已禁用被拒绝")
    void refresh_rejectsMissingOrDisabledUser() {
        String refresh = JwtUtil.generateRefresh(4L, "student04", "STUDENT");
        when(tokenBlacklistService.isBlacklisted(refresh)).thenReturn(false);
        when(userMapper.selectById(4L)).thenReturn(null);

        IllegalArgumentException missing = assertThrows(IllegalArgumentException.class,
                () -> service.refresh(refresh));
        assertEquals("账号不可用", missing.getMessage());

        User disabled = new User();
        disabled.setId(4L);
        disabled.setUsername("student04");
        disabled.setRole("STUDENT");
        disabled.setStatus(0);
        when(userMapper.selectById(4L)).thenReturn(disabled);

        IllegalArgumentException off = assertThrows(IllegalArgumentException.class,
                () -> service.refresh(refresh));
        assertEquals("账号不可用", off.getMessage());
    }
}
