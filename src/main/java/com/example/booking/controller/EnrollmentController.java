package com.example.booking.controller;

import com.example.booking.annotation.RateLimit;
import com.example.booking.annotation.RequireRole;
import com.example.booking.common.Result;
import com.example.booking.constant.UserRole;
import com.example.booking.service.EnrollmentService;
import com.example.booking.vo.EnrollmentVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 选课相关接口
 */

@RestController
@Slf4j
@RequestMapping("/enrollments")
public class EnrollmentController {

    @Autowired
    private EnrollmentService enrollmentService;

    /**
     * 学生选课
     * @param courseId
     * @param userId
     * @return
     */
    @RateLimit(permitsPerSecond = 5)  //限流每秒允许的请求数为5
    @PostMapping("/{courseId}")
    @RequireRole(UserRole.STUDENT)
    public Result<Void> enroll(@PathVariable Long courseId, @RequestAttribute("userId") Long userId) {
        log.info("学生选课");
        enrollmentService.enroll(courseId, userId);
        return Result.ok(null);
    }

    /**
     * 学生退课
     * @param courseId
     * @param userId
     * @return
     */
    @DeleteMapping("/{courseId}")
    @RequireRole(UserRole.STUDENT)
    public Result<Void> drop(@PathVariable Long courseId, @RequestAttribute("userId") Long userId) {
        log.info("学生退课");
        enrollmentService.drop(courseId, userId);
        return Result.ok(null);
    }

    /**
     * 学生查询所有选课
     * @param userId
     * @return
     */
    @GetMapping("/mine")
    @RequireRole(UserRole.STUDENT)
    public Result<List<EnrollmentVO>> mine(@RequestAttribute("userId") Long userId){
        log.info("学生查询所有选课");
        List<EnrollmentVO> enrollmentVOS = enrollmentService.listMine(userId);
        return Result.ok(enrollmentVOS);
    }

}
