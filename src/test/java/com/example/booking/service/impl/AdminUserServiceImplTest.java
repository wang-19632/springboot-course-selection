package com.example.booking.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.booking.common.PageResult;
import com.example.booking.entity.User;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.UserStatusCache;
import com.example.booking.vo.UserVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminUserServiceImplTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private UserStatusCache userStatusCache;

    @InjectMocks
    private AdminUserServiceImpl service;

    private User user(Long id, String role, int status) {
        User u = new User();
        u.setId(id);
        u.setUsername("u" + id);
        u.setRole(role);
        u.setStatus(status);
        return u;
    }

    @Test
    @DisplayName("改角色：成功更新并驱逐用户缓存")
    void changeRole_success_evictsCache() {
        when(userMapper.selectById(2L)).thenReturn(user(2L, "STUDENT", 1));

        service.changeRole(2L, "TEACHER", 12L);

        verify(userMapper).updateById(any(User.class));
        verify(userStatusCache, times(1)).evict(2L);
    }

    @Test
    @DisplayName("改角色：不能改自己，且不驱逐缓存")
    void changeRole_self_rejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.changeRole(12L, "STUDENT", 12L));
        assertEquals("不能操作自己的账户权限", ex.getMessage());
        verify(userMapper, never()).updateById(any(User.class));
        verify(userStatusCache, never()).evict(anyLong());
    }

    @Test
    @DisplayName("改角色：非法角色值被拒绝")
    void changeRole_invalidRole_rejected() {
        assertThrows(IllegalArgumentException.class, () -> service.changeRole(2L, "SUPERMAN", 12L));
        verify(userMapper, never()).selectById(anyLong());
        verify(userStatusCache, never()).evict(anyLong());
    }

    @Test
    @DisplayName("改角色：目标用户不存在被拒绝")
    void changeRole_userMissing_rejected() {
        when(userMapper.selectById(2L)).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.changeRole(2L, "TEACHER", 12L));
        verify(userStatusCache, never()).evict(anyLong());
    }

    @Test
    @DisplayName("禁用：成功更新后立即驱逐缓存（P0 回归）")
    void changeStatus_success_evictsCache() {
        when(userMapper.selectById(4L)).thenReturn(user(4L, "STUDENT", 1));

        service.changeStatus(4L, 0, 12L);

        verify(userMapper).updateById(any(User.class));
        verify(userStatusCache, times(1)).evict(4L);
    }

    @Test
    @DisplayName("启用：同样驱逐缓存")
    void changeStatus_enable_evictsCache() {
        when(userMapper.selectById(4L)).thenReturn(user(4L, "STUDENT", 0));

        service.changeStatus(4L, 1, 12L);

        verify(userStatusCache, times(1)).evict(4L);
    }

    @Test
    @DisplayName("禁用：不能禁用自己")
    void changeStatus_self_rejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.changeStatus(12L, 0, 12L));
        assertEquals("不能操作自己的账户权限", ex.getMessage());
        verify(userMapper, never()).updateById(any(User.class));
        verify(userStatusCache, never()).evict(anyLong());
    }

    @Test
    @DisplayName("禁用：status 不是 0/1 被拒绝")
    void changeStatus_invalidValue_rejected() {
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(4L, 2, 12L));
        verify(userMapper, never()).selectById(anyLong());
        verify(userStatusCache, never()).evict(anyLong());
    }

    @Test
    @DisplayName("禁用：目标用户不存在，不驱逐缓存")
    void changeStatus_userMissing_rejected() {
        when(userMapper.selectById(4L)).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(4L, 0, 12L));
        verify(userStatusCache, never()).evict(anyLong());
    }

    @Test
    @DisplayName("用户分页：VO 不含密码，分页参数被夹紧")
    @SuppressWarnings("unchecked")
    void page_mapsToVoWithoutPassword_andClamps() {
        User u = user(2L, "STUDENT", 1);
        u.setPassword("$2a$10$secret");
        u.setRealName("林晓");
        doAnswer(inv -> {
            Page<User> p = inv.getArgument(0);
            p.setRecords(List.of(u));
            p.setTotal(1);
            return p;
        }).when(userMapper).selectPage(any(Page.class), any());

        PageResult<UserVO> result = service.page(0, 999, "STUDENT", "林");

        assertEquals(1, result.getTotal());
        assertEquals(1, result.getPage());
        assertEquals(100, result.getSize());
        assertEquals(1, result.getRecords().size());
        UserVO vo = result.getRecords().get(0);
        assertEquals("u2", vo.getUsername());
        assertEquals("林晓", vo.getRealName());
        assertEquals("STUDENT", vo.getRole());
        // UserVO 没有 password 字段，密码不可能随响应带出
        assertEquals(false, java.util.Arrays.stream(UserVO.class.getDeclaredFields())
                .anyMatch(f -> f.getName().equalsIgnoreCase("password")));
    }
}
