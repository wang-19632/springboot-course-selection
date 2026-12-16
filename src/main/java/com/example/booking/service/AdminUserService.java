package com.example.booking.service;

import com.example.booking.common.PageResult;
import com.example.booking.vo.UserVO;


public interface AdminUserService {

//            1. 不能改自己的角色，targetId.equals(operatorId)抛400。否则管理员能把自己降成学生，然后没人能管系统。
//            2. 不能禁用自己，同理。
//            3. role 必须是 STUDENT / TEACHER / ADMIN 之一， status 只能是 0 或1。DTO 的校验注解管不了"值必须在枚举里"，service 里补。

    /**
     * 分页查用户，可按角色筛选、按用户名/姓名模糊搜
     * @param page
     * @param size
     * @param role
     * @param keyword
     * @return
     */
    PageResult<UserVO> page(int page, int size, String role, String keyword);

    /**
     * 改角色
     * @param targetId
     * @param role
     * @param operatorId
     */
    void changeRole(Long targetId, String role, Long operatorId);

    /**
     * 启用/禁用
     *
     * @param targetId
     * @param status
     * @param operatorId
     */
    void changeStatus(Long targetId, Integer status, Long operatorId);

}
