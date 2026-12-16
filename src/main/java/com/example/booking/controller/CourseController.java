package com.example.booking.controller;

import com.example.booking.annotation.OpLog;
import com.example.booking.annotation.RequireRole;
import com.example.booking.common.Result;
import com.example.booking.constant.UserRole;
import com.example.booking.dto.CourseSaveDTO;
import com.example.booking.dto.CourseStatusDTO;
import com.example.booking.service.CourseService;
import com.example.booking.service.EnrollmentService;
import com.example.booking.vo.CourseStudentVO;
import com.example.booking.vo.CourseVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 课程相关接口
 */
@Slf4j
@RestController
@RequestMapping("/courses")
@Validated
public class CourseController {

    @Autowired
    private CourseService courseService;
    @Autowired
    private EnrollmentService enrollmentService;

    /**
     * 创建课程表，成功返回课程id
     *
     * @param dto
     * @param userId
     * @param role
     * @return
     */
    @OpLog("创建课程")
    @PostMapping
    @RequireRole({UserRole.TEACHER, UserRole.ADMIN})
    public Result<Long> create(@RequestBody @Valid CourseSaveDTO dto,
                               @RequestAttribute("userId") Long userId,
                               @RequestAttribute("role") String role) {
        log.info("用户id： {} ，身份： {} ，创建课程表： {}", userId, dto, role);
        Long id = courseService.create(dto, userId, role);
        return Result.ok(id);

    }

    /**
     * 根据课程id修改课程
     *
     * @param id
     * @param dto
     * @param userId
     * @param role
     * @return
     */
    @PutMapping("/{id}")
    @RequireRole({UserRole.TEACHER, UserRole.ADMIN})
    public Result<Void> update(@PathVariable Long id,
                               @RequestBody @Valid CourseSaveDTO dto,
                               @RequestAttribute("userId") Long userId,
                               @RequestAttribute("role") String role) {
        log.info("根据课程id：{}修改课程内容：{}", id, dto);
        courseService.update(id, dto, userId, role);
        return Result.ok(null);
    }

    /**
     * 更改课程状态
     *
     * @param id
     * @param courseStatusDTO
     * @param userId
     * @param role
     * @return
     */
    @PatchMapping("/{id}/status")
    @OpLog("发布或者下架课程")
    @RequireRole({UserRole.TEACHER, UserRole.ADMIN})
    public Result<Void> changeStatus(@PathVariable Long id,
                                     @RequestBody CourseStatusDTO courseStatusDTO,
                                     @RequestAttribute("userId") Long userId,
                                     @RequestAttribute("role") String role) {
        log.info("课程id为：{}，状态改为：{}", id, courseStatusDTO);
        courseService.changeStatus(id, courseStatusDTO.getStatus(), userId, role);
        return Result.ok(null);
    }

    /**
     * 查询课程，返回所属的全部的课程内容
     * 教师查自己的，管理员查全部
     *
     * @param userId
     * @param role
     * @return
     */
    @GetMapping("/mine")
    @RequireRole({UserRole.TEACHER, UserRole.ADMIN})
    public Result<List<CourseVO>> listMine(@RequestAttribute("userId") Long userId,
                                           @RequestAttribute("role") String role) {
        log.info("查询课程");
        List<CourseVO> coursevos = courseService.listMine(userId, role);
        return Result.ok(coursevos);
    }

    /**
     * 根据课程id查询课程详情
     *
     * @param id
     * @return
     */
    /**
     * 课程市场：所有登录用户可看，只返回已发布课程
     */
    @GetMapping
    @RequireRole({UserRole.STUDENT, UserRole.TEACHER, UserRole.ADMIN})
    public Result<List<CourseVO>> list(@RequestParam(required = false) String keyword) {
        return Result.ok(courseService.listPublished(keyword));
    }

    @GetMapping("/{id}")
    @RequireRole({UserRole.STUDENT, UserRole.TEACHER, UserRole.ADMIN})
    public Result<CourseVO> getDetail(@PathVariable Long id,
                                      @RequestAttribute("role") String role) {
        log.info("根据课程id查询课程详情");
        return Result.ok(courseService.getDetail(id, role));
    }

    /**
     *老师或管理员查询选择这门课程的学生名单
     * @param id 课程id
     * @param userId
     * @param role
     * @return
     */
    @GetMapping("/{id}/students")
    @RequireRole({UserRole.TEACHER, UserRole.ADMIN})
    public Result<List<CourseStudentVO>> students(@PathVariable @Min(1) Long id,
                                                  @RequestAttribute("userId") Long userId,
                                                  @RequestAttribute("role") String role) {
        log.info("老师或管理员查询选择这门课程的学生名单");
        List<CourseStudentVO> courseStudentVOS = enrollmentService.listCourseStudents(id, userId, role);
        return Result.ok(courseStudentVOS);
    }

}
