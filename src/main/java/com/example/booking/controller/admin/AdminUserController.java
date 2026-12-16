package com.example.booking.controller.admin;

import com.example.booking.annotation.OpLog;
import com.example.booking.annotation.RequireRole;
import com.example.booking.common.PageResult;
import com.example.booking.common.Result;
import com.example.booking.constant.UserRole;
import com.example.booking.dto.UserRoleDTO;
import com.example.booking.dto.UserStatusDTO;
import com.example.booking.service.AdminUserService;
import com.example.booking.vo.UserVO;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/users")
@RequireRole(UserRole.ADMIN)
@Slf4j
@Validated
public class AdminUserController {

    @Autowired
    private AdminUserService adminUserService;

    /**
     * 分页查用户，可按角色筛选、按用户名/姓名模糊搜
     *
     * @param page
     * @param size
     * @param role
     * @param keyword
     * @return
     */
    @GetMapping
    public Result<PageResult<UserVO>> page(@RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "10") int size,
                                           @RequestParam(required = false) String role,
                                           @RequestParam(required = false) String keyword) {
        log.info("分页查询用户表，当前页码： {}，每页数： {}", page, size);
        PageResult<UserVO> page1 = adminUserService.page(page, size, role, keyword);
        return Result.ok(page1);
    }

    /**
     * 改角色
     * @param id
     * @param userRoleDTO
     * @param operatorId
     * @return
     */
    @PatchMapping("/{id}/role")
    @OpLog("修改用户角色")
    public Result<Void> changeRole(@PathVariable Long id,
                                   @RequestBody @Valid UserRoleDTO userRoleDTO,
                                   @RequestAttribute("userId") Long operatorId) {
        log.info("{}把{}的角色改为{}",operatorId,id,userRoleDTO.getRole());
        adminUserService.changeRole(id, userRoleDTO.getRole(), operatorId);
        return Result.ok(null);
    }

    /**
     * 启用/禁用
     * @param id
     * @param userStatusDTO
     * @param operatorId
     * @return
     */
    @PatchMapping("/{id}/status")
    @OpLog("启用或禁用用户")
    public Result<Void> changeStatus(@PathVariable Long id,
                                     @RequestBody @Valid UserStatusDTO userStatusDTO,
                                     @RequestAttribute("userId") Long operatorId) {
        log.info("{}把{}的状态改为{}，1启用0禁止",operatorId,id,userStatusDTO.getStatus());
        adminUserService.changeStatus(id,userStatusDTO.getStatus(),operatorId);
        return Result.ok(null);
    }

}
