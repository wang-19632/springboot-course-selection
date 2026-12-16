package com.example.booking.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.booking.entity.User;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.AuthService;
import com.example.booking.service.TokenBlacklistService;
import com.example.booking.util.JwtUtil;
import com.example.booking.vo.TokenVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class AuthServiceImpl implements AuthService {

    //    加密
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private TokenBlacklistService tokenBlacklistService;

    /**
     * 注册
     *
     * @param username
     * @param password
     */
    @Override
    public void register(String username, String password) {
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("密码至少 6 位");
        }
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user != null) {
            throw new IllegalArgumentException("用户名已存在");
        }
        String hash = encoder.encode(password);
        // 自助注册只能是学生；教师和管理员由管理员在后台创建（TASK-10）
        User entity = new User();
        entity.setUsername(username);
        entity.setPassword(hash);
        entity.setRole("STUDENT");
        entity.setStatus(1);
        entity.setCreatedAt(LocalDateTime.now());
        userMapper.insert(entity);
    }

    /**
     * 登录
     *
     * @param username
     * @param password
     * @return
     */
    @Override
    public TokenVO login(String username, String password) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        // 不区分"用户不存在"和"密码错误"，避免被用来枚举用户名；password 为 null 也走同一提示
        if (user == null || password == null || !encoder.matches(password, user.getPassword())) {
            throw new IllegalArgumentException("用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new IllegalArgumentException("账号已禁用");
        }
        return new TokenVO(
                JwtUtil.generateAccess(user.getId(), user.getUsername(), user.getRole()),
                JwtUtil.generateRefresh(user.getId(), user.getUsername(), user.getRole()));
    }

    /**
     * 用 refresh 令牌换新 access，角色取库里的当前值
     */
    @Override
    public TokenVO refresh(String refreshToken) {
        Long userId = JwtUtil.getUserId(refreshToken);
        if (userId == null || !JwtUtil.TYPE_REFRESH.equals(JwtUtil.getTokenType(refreshToken))) {
            throw new IllegalArgumentException("刷新令牌无效或已过期");
        }
        if (tokenBlacklistService.isBlacklisted(refreshToken)) {
            throw new IllegalArgumentException("登录已失效，请重新登录");
        }
        User user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            throw new IllegalArgumentException("账号不可用");
        }
        String accessToken = JwtUtil.generateAccess(user.getId(), user.getUsername(), user.getRole());
        return new TokenVO(accessToken, refreshToken);
    }
}
