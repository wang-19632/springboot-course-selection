package com.example.booking.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.booking.common.PageResult;
import com.example.booking.entity.User;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.AdminUserService;
import com.example.booking.service.UserStatusCache;
import com.example.booking.vo.UserVO;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class AdminUserServiceImpl implements AdminUserService {

    // 1. 不能改自己的角色，targetId.equals(operatorId)抛400。否则管理员能把自己降成学生，然后没人能管系统。
    // 2. 不能禁用自己，同理。
    // 3. role 必须是 STUDENT / TEACHER / ADMIN 之一， status 只能是 0 或1。DTO 的校验注解管不了"值必须在枚举里"，service 里补。

    private static final Set<String> ROLE = Set.of("STUDENT", "TEACHER", "ADMIN");
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private UserStatusCache userStatusCache;

    /**
     * 判断角色是否合法
     *
     * @param role
     */
    private void isInRole(String role) {
        if (!ROLE.contains(role)) {
            throw new IllegalArgumentException("role 必须是 STUDENT / TEACHER / ADMIN 之一");

        }
    }

    /**
     * 判断是否操作自己的账号
     *
     * @param targetId
     * @param operatorId
     */
    private void extracted(Long targetId, Long operatorId) {
        if (targetId.equals(operatorId)) {
            throw new IllegalArgumentException("不能操作自己的账户权限");
        }
    }

    private UserVO toVO(User user) {
        UserVO vo = new UserVO();
        BeanUtils.copyProperties(user, vo);
        return vo;
    }


    /**
     * 分页查用户，可按角色筛选、按用户名/姓名模糊搜
     *
     * @param page
     * @param size
     * @param role
     * @param keyword
     * @return
     */
    @Override
    public PageResult<UserVO> page(int page, int size, String role, String keyword) {

//        确保分页的参数没问题
        int current = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);

//        按角色或者姓名等匹配
        LambdaQueryWrapper<User> qw = new LambdaQueryWrapper<>();
        if (role != null && !role.isBlank()) {
            qw.eq(User::getRole, role);
        }
        if (keyword != null && !keyword.isBlank()) {
            qw.and(w -> w.like(User::getUsername, keyword).or().like(User::getRealName, keyword));
        }
        qw.orderByAsc(User::getId);
//        分页查询
        Page<User> mpPage = new Page<>(current, pageSize);
        userMapper.selectPage(mpPage, qw);

        Page<UserVO> voPage = (Page<UserVO>) mpPage.convert(this::toVO);
        return PageResult.of(voPage);

    }

    /**
     * 改角色
     *
     * @param targetId   要修改的用户的id
     * @param role
     * @param operatorId 现在操作的用户的id
     */
    @Override
    public void changeRole(Long targetId, String role, Long operatorId) {
        extracted(targetId, operatorId);
        isInRole(role);
        User user = userMapper.selectById(targetId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        user.setRole(role);
        userMapper.updateById(user);
        userStatusCache.evict(targetId);
    }

    /**
     * 启用/禁用
     *
     * @param targetId
     * @param status
     * @param operatorId
     */
    @Override
    public void changeStatus(Long targetId, Integer status, Long operatorId) {
        extracted(targetId, operatorId);
        if (status != 0 && status != 1) {
            throw new IllegalArgumentException("status 只能是 0 或1");
        }
        User user = userMapper.selectById(targetId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        user.setStatus(status);
        userMapper.updateById(user);
        // 驱逐缓存，否则旧状态下最多还能用 10 秒
        userStatusCache.evict(targetId);
    }

}
