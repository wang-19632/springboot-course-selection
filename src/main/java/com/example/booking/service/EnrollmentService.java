package com.example.booking.service;

import com.example.booking.common.PageResult;
import com.example.booking.vo.CourseStudentVO;
import com.example.booking.vo.EnrollmentVO;

import java.util.List;

public interface EnrollmentService {

    /**
     * 选课，扣名额并写记录
     *
     * @param courseId
     * @param studentId
     */
    void enroll(Long courseId, Long studentId);

    /**
     * 退课，改状态并释放名额
     *
     * @param courseId
     * @param studentId
     */
    void drop(Long courseId, Long studentId);

    /**
     * 查学生的课表，只含 SELECTED， 按星期和时间排序
     *
     * @param studentId
     * @return
     */
    List<EnrollmentVO> listMine(Long studentId);

    /**
     * 查课程名单，先校验课程存在和归属
     *
     * @param courseId
     * @param userId
     * @param role
     * @return
     */
    List<CourseStudentVO> listCourseStudents(Long courseId, Long userId, String role);

    /**
     * 管理员全量分页，含已退记录
     *
     * @param page
     * @param size
     * @return
     */
    PageResult<EnrollmentVO> pageAll(int page, int size);
}
