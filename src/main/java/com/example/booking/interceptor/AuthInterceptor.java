package com.example.booking.interceptor;

import com.example.booking.annotation.RequireRole;
import com.example.booking.common.Result;
import com.example.booking.entity.User;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.TokenBlacklistService;
import com.example.booking.service.UserStatusCache;
import com.example.booking.util.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.Arrays;

/**
 * 注册拦截器
 */
@Component
@Slf4j
public class AuthInterceptor implements HandlerInterceptor {

    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private UserStatusCache userStatusCache;
    @Autowired
    private TokenBlacklistService tokenBlacklistService;


    /**
     * 在 Controller 方法执行之前调用，返回 false 会直接中断本次请求。
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param handler  被拦截到的处理器，若是 Controller 方法则是 HandlerMethod
     * @return true 放行，false 拦截
     */
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        //判断当前拦截到的是Controller的方法还是其他资源
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            //当前拦截到的不是动态方法，直接放行
            // 例如访问静态资源时 handler 是 ResourceHttpRequestHandler，这类请求不需要鉴权
            return true;
        }

        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return reject(response, 401, "未登录");
        }
        String token = authorization.substring(7);
        Long userId = JwtUtil.getUserId(token);
        String role = JwtUtil.getRole(token);
        if (userId == null || role == null) {
            return reject(response, 401, "登录已过期或令牌无效");
        }
        // refresh 只能拿去 /auth/refresh 换票，不能当 access 调业务接口
        if (!JwtUtil.TYPE_ACCESS.equals(JwtUtil.getTokenType(token))) {
            return reject(response, 401, "令牌类型不正确");
        }

        //检验签名是否有效
        if (tokenBlacklistService.isBlacklisted(token)) {
            return reject(response,401,"登录已失效，请重新登录");
        }

        // 以缓存中的库内角色为准：改角色后旧 token 携带的角色立即失效
        User user = userStatusCache.get(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            return reject(response, 403, "账户不存在或已禁用");
        }
        String currentRole = user.getRole() != null ? user.getRole() : role;

        // 方法上的注解优先于类上的
        RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (requireRole != null) {
            boolean allowed = Arrays.stream(requireRole.value())
                    .anyMatch(item -> item.name().equals(currentRole));
            if (!allowed) {
                return reject(response, 403, "无权访问该接口");
            }
        }

        request.setAttribute("userId", userId);
        request.setAttribute("role", currentRole);

        return true;
    }

    /**
     * 直接写 JSON 响应并中断请求，不走异常栈
     */
    private boolean reject(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, message)));
        return false;
    }
}
