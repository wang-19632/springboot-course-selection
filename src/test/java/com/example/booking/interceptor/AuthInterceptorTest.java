package com.example.booking.interceptor;

import com.example.booking.annotation.RequireRole;
import com.example.booking.constant.UserRole;
import com.example.booking.entity.User;
import com.example.booking.service.TokenBlacklistService;
import com.example.booking.service.UserStatusCache;
import com.example.booking.util.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.method.HandlerMethod;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthInterceptorTest {

    @Mock
    private UserStatusCache userStatusCache;
    @Mock
    private TokenBlacklistService tokenBlacklistService;
    @Mock
    private com.example.booking.mapper.UserMapper userMapper;

    @InjectMocks
    private AuthInterceptor interceptor;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(interceptor, "objectMapper", new ObjectMapper());
        request = new MockHttpServletRequest("GET", "/test");
        response = new MockHttpServletResponse();
        when(tokenBlacklistService.isBlacklisted(anyString())).thenReturn(false);
    }

    // ---------- 测试用 Controller ----------

    public static class DummyController {
        public void open() {
        }

        @RequireRole({UserRole.ADMIN})
        public void adminOnly() {
        }

        @RequireRole({UserRole.TEACHER, UserRole.ADMIN})
        public void teacherOrAdmin() {
        }
    }

    @RequireRole(UserRole.ADMIN)
    public static class AdminClassController {
        public void list() {
        }

        @RequireRole(UserRole.STUDENT)
        public void studentOnly() {
        }
    }

    private HandlerMethod handlerOf(Class<?> clazz, String method) throws Exception {
        Object bean = clazz.getDeclaredConstructor().newInstance();
        return new HandlerMethod(bean, clazz.getMethod(method));
    }

    private String bearer(String userId, String role) {
        return "Bearer " + JwtUtil.generateAccess(Long.valueOf(userId), "user" + userId, role);
    }

    private User dbUser(long id, String role, int status) {
        User u = new User();
        u.setId(id);
        u.setUsername("user" + id);
        u.setRole(role);
        u.setStatus(status);
        return u;
    }

    private void blacklistPasses(String header) {
        String token = header.substring(7);
        when(tokenBlacklistService.isBlacklisted(token)).thenReturn(false);
    }

    // ---------- 401 / 403 基础门禁 ----------

    @Test
    @DisplayName("缺少 Authorization 头 → 401，不查缓存")
    void missingHeader_401() throws Exception {
        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "open"));

        assertFalse(pass);
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("未登录"));
        verify(userStatusCache, never()).get(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("非 Bearer 前缀 → 401")
    void nonBearerHeader_401() throws Exception {
        request.addHeader("Authorization", "Basic abc");
        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "open"));

        assertFalse(pass);
        assertEquals(401, response.getStatus());
    }

    @Test
    @DisplayName("令牌格式非法或签名被篡改 → 401")
    void malformedOrTamperedToken_401() throws Exception {
        request.addHeader("Authorization", "Bearer not-a-jwt");
        assertFalse(interceptor.preHandle(request, response, handlerOf(DummyController.class, "open")));
        assertEquals(401, response.getStatus());

        String valid = JwtUtil.generateAccess(2L, "u2", "STUDENT");
        String tampered = valid.substring(0, valid.length() - 2) + "xx";
        request = new MockHttpServletRequest("GET", "/test");
        response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer " + tampered);

        assertFalse(interceptor.preHandle(request, response, handlerOf(DummyController.class, "open")));
        assertEquals(401, response.getStatus());
        verify(userStatusCache, never()).get(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("refresh 令牌不能当 access 调业务接口 → 401，不查黑名单和用户缓存")
    void refreshTokenAsAccess_401() throws Exception {
        request.addHeader("Authorization", "Bearer " + JwtUtil.generateRefresh(2L, "user2", "STUDENT"));

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "open"));

        assertFalse(pass);
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("令牌类型不正确"));
        verify(tokenBlacklistService, never()).isBlacklisted(anyString());
        verify(userStatusCache, never()).get(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("令牌在黑名单中 → 401，不查用户缓存")
    void blacklistedToken_401() throws Exception {
        String header = bearer("2", "STUDENT");
        request.addHeader("Authorization", header);
        when(tokenBlacklistService.isBlacklisted(header.substring(7))).thenReturn(true);

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "open"));

        assertFalse(pass);
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("登录已失效"));
        verify(userStatusCache, never()).get(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("用户不存在 → 403")
    void userNotFound_403() throws Exception {
        String header = bearer("999", "STUDENT");
        request.addHeader("Authorization", header);
        blacklistPasses(header);
        when(userStatusCache.get(999L)).thenReturn(null);

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "open"));

        assertFalse(pass);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("账户不存在或已禁用"));
    }

    @Test
    @DisplayName("用户已禁用 → 403")
    void userDisabled_403() throws Exception {
        String header = bearer("4", "STUDENT");
        request.addHeader("Authorization", header);
        blacklistPasses(header);
        when(userStatusCache.get(4L)).thenReturn(dbUser(4, "STUDENT", 0));

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "open"));

        assertFalse(pass);
        assertEquals(403, response.getStatus());
    }

    // ---------- 角色鉴权（P0-6 以库内角色为准）----------

    @Test
    @DisplayName("降权立即生效：token 写 ADMIN 但库内已是 STUDENT → 403")
    void tokenRoleAdminButDbStudent_403() throws Exception {
        String header = bearer("2", "ADMIN");
        request.addHeader("Authorization", header);
        blacklistPasses(header);
        when(userStatusCache.get(2L)).thenReturn(dbUser(2, "STUDENT", 1));

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "adminOnly"));

        assertFalse(pass);
        assertEquals(403, response.getStatus());
        assertNull(request.getAttribute("role"));
    }

    @Test
    @DisplayName("升权立即生效：token 写 STUDENT 但库内已是 ADMIN → 放行且属性为 ADMIN")
    void tokenRoleStudentButDbAdmin_passes() throws Exception {
        String header = bearer("2", "STUDENT");
        request.addHeader("Authorization", header);
        blacklistPasses(header);
        when(userStatusCache.get(2L)).thenReturn(dbUser(2, "ADMIN", 1));

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "adminOnly"));

        assertTrue(pass);
        assertEquals(2L, request.getAttribute("userId"));
        assertEquals("ADMIN", request.getAttribute("role"));
    }

    @Test
    @DisplayName("角色不匹配 → 403")
    void roleNotAllowed_403() throws Exception {
        String header = bearer("2", "STUDENT");
        request.addHeader("Authorization", header);
        blacklistPasses(header);
        when(userStatusCache.get(2L)).thenReturn(dbUser(2, "STUDENT", 1));

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "adminOnly"));

        assertFalse(pass);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("无权访问该接口"));
    }

    @Test
    @DisplayName("角色匹配 → 放行并写入 userId / role 请求属性")
    void roleAllowed_passesAndSetsAttributes() throws Exception {
        String header = bearer("11", "TEACHER");
        request.addHeader("Authorization", header);
        blacklistPasses(header);
        when(userStatusCache.get(11L)).thenReturn(dbUser(11, "TEACHER", 1));

        boolean pass = interceptor.preHandle(request, response, handlerOf(DummyController.class, "teacherOrAdmin"));

        assertTrue(pass);
        assertEquals(11L, request.getAttribute("userId"));
        assertEquals("TEACHER", request.getAttribute("role"));
    }

    @Test
    @DisplayName("接口无 @RequireRole → 登录且账号正常即可访问")
    void noRequireRole_anyAuthenticatedUserPasses() throws Exception {
        String header = bearer("2", "STUDENT");
        request.addHeader("Authorization", header);
        blacklistPasses(header);
        when(userStatusCache.get(2L)).thenReturn(dbUser(2, "STUDENT", 1));

        assertTrue(interceptor.preHandle(request, response, handlerOf(DummyController.class, "open")));
        assertEquals("STUDENT", request.getAttribute("role"));
    }

    @Test
    @DisplayName("类上的 @RequireRole 对未标注的方法生效")
    void classLevelRequireRole_applies() throws Exception {
        String studentHeader = bearer("2", "STUDENT");
        request.addHeader("Authorization", studentHeader);
        blacklistPasses(studentHeader);
        when(userStatusCache.get(2L)).thenReturn(dbUser(2, "STUDENT", 1));
        assertFalse(interceptor.preHandle(request, response, handlerOf(AdminClassController.class, "list")));
        assertEquals(403, response.getStatus());

        MockHttpServletRequest adminReq = new MockHttpServletRequest("GET", "/test");
        MockHttpServletResponse adminRes = new MockHttpServletResponse();
        String adminHeader = bearer("12", "ADMIN");
        adminReq.addHeader("Authorization", adminHeader);
        blacklistPasses(adminHeader);
        when(userStatusCache.get(12L)).thenReturn(dbUser(12, "ADMIN", 1));
        assertTrue(interceptor.preHandle(adminReq, adminRes, handlerOf(AdminClassController.class, "list")));
        assertEquals("ADMIN", adminReq.getAttribute("role"));
    }

    @Test
    @DisplayName("方法上的 @RequireRole 优先于类上的")
    void methodAnnotationOverridesClass() throws Exception {
        String studentHeader = bearer("2", "STUDENT");
        request.addHeader("Authorization", studentHeader);
        blacklistPasses(studentHeader);
        when(userStatusCache.get(2L)).thenReturn(dbUser(2, "STUDENT", 1));
        assertTrue(interceptor.preHandle(request, response, handlerOf(AdminClassController.class, "studentOnly")));

        MockHttpServletRequest adminReq = new MockHttpServletRequest("GET", "/test");
        MockHttpServletResponse adminRes = new MockHttpServletResponse();
        String adminHeader = bearer("12", "ADMIN");
        adminReq.addHeader("Authorization", adminHeader);
        blacklistPasses(adminHeader);
        when(userStatusCache.get(12L)).thenReturn(dbUser(12, "ADMIN", 1));
        assertFalse(interceptor.preHandle(adminReq, adminRes, handlerOf(AdminClassController.class, "studentOnly")));
        assertEquals(403, adminRes.getStatus());
    }

    @Test
    @DisplayName("非 Controller 方法（静态资源等）直接放行，不校验 token")
    void nonHandlerMethod_passes() throws Exception {
        assertTrue(interceptor.preHandle(request, response, new Object()));
        verify(tokenBlacklistService, never()).isBlacklisted(anyString());
    }
}
