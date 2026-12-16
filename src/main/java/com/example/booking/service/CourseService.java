package com.example.booking.service;

import com.example.booking.dto.CourseSaveDTO;
import com.example.booking.vo.CourseVO;

import java.util.List;

public interface CourseService {

    /**
     * 创建课程，返回新课程id。教师落到自己名下，管理员按 dto.teacherId 指定
     * @param dto
     * @param userId
     * @param role
     * @return
     */
    Long create(CourseSaveDTO dto, Long userId, String role);

    /**
     * 修改课程，先校验归属再校验状态和字段
     * @param courseId
     * @param dto
     * @param userId
     * @param role
     */
    void update(Long courseId, CourseSaveDTO dto, Long userId, String role);

    /**
     * 发布/下架/重新上架，非法流转抛400
     * @param courseId
     * @param targetstatus
     * @param userId
     * @param role
     */
    void changeStatus(Long courseId, String targetstatus, Long userId, String role);

    /**
     * 教师查自己的课；管理员查全部
     * @param userId
     * @param role
     * @return
     */
    List<CourseVO> listMine(Long userId, String role);

    /**
     * 课程详情，不存在抛400。学生只能看已发布的课
     * @param courseId
     * @param role
     * @return
     */
    CourseVO getDetail(Long courseId, String role);

    /**
     * 课程市场列表，只返回已发布课程，支持按名称或编号模糊搜
     * @param keyword
     * @return
     */
    List<CourseVO> listPublished(String keyword);
}
