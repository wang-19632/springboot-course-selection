package com.example.booking.controller.admin;

import com.example.booking.annotation.RequireRole;
import com.example.booking.common.PageResult;
import com.example.booking.common.Result;
import com.example.booking.constant.UserRole;
import com.example.booking.entity.OperationLog;
import com.example.booking.service.OperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequireRole(UserRole.ADMIN)
@RequestMapping("/admin")
public class AdminLogController {

    @Autowired
    private OperationLogService operationLogService;

    @GetMapping("/logs")
    public Result<PageResult<OperationLog>> page(@RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size,
                                                 @RequestParam(required = false) String action) {
        log.info("分页查询日志");
        return Result.ok(operationLogService.page(page, size, action));
    }
}
