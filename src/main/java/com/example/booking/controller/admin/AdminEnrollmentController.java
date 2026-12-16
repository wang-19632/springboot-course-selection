package com.example.booking.controller.admin;

import com.example.booking.annotation.RequireRole;
import com.example.booking.common.PageResult;
import com.example.booking.common.Result;
import com.example.booking.constant.UserRole;
import com.example.booking.service.EnrollmentService;
import com.example.booking.vo.EnrollmentVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@Slf4j
public class AdminEnrollmentController {

    @Autowired
    private EnrollmentService enrollmentService;

    /**
     * 分页查询全部
     * @param page
     * @param size
     * @return
     */
    @GetMapping("/enrollments")
    @RequireRole(UserRole.ADMIN)
    public Result<PageResult<EnrollmentVO>> page(@RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue ="10") int size){
        log.info("分页查询全部");
        PageResult<EnrollmentVO> enrollmentVOPageResult = enrollmentService.pageAll(page, size);
        return  Result.ok(enrollmentVOPageResult);
    }
}
