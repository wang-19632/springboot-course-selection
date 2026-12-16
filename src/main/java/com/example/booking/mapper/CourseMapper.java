package com.example.booking.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.booking.entity.Course;
import com.example.booking.vo.CourseCheckVO;
import com.example.booking.vo.CourseVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CourseMapper extends BaseMapper<Course> {

    List<CourseCheckVO> selectEnrolledMismatch();

    /**
     * 连表查某个教师的课程；teacherId传null时查全部
     * @param teacherId
     * @return
     */
    List<CourseVO> selectVOByTeacher(Long teacherId);

    /**
     * 连表查单条，用于详情
     * @param id
     * @return
     */
    CourseVO selectVOById(Long id);

    /**
     * 课程市场：只查已发布，keyword 为空则不过滤
     * @param keyword
     * @return
     */
    List<CourseVO> selectPublishedVO(@Param("keyword") String keyword);

    /**
     * 条件更新扣名额，返回影响行数
     * @param courseId
     * @return
     */
    int tryOccupySeat(@Param("courseId") Long courseId);

    /**
     * 释放名额， WHERE enrolled > 0 防负数
     * @param courseId
     * @return
     */
    int releaseSeat(@Param("courseId") Long courseId);

}
