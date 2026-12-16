package com.example.booking.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.booking.entity.Enrollment;
import com.example.booking.vo.CourseStudentVO;
import com.example.booking.vo.EnrollmentVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalTime;
import java.util.List;

/**
 * 选课记录数据访问。查询"我的课表""课程名单"的方法由你在 TASK-09 补充。
 */
public interface EnrollmentMapper extends BaseMapper<Enrollment> {
    /**
     * 查一条选课记录，含已退的
     *
     * @param studentId
     * @param courseId
     * @return
     */
    Enrollment selectByStudentAndCourse(@Param("studentId") Long studentId, @Param("courseId") Long courseId);

    /**
     * 数冲突课程节数
     *
     * @param studentId
     * @param courseId
     * @param dayOfWeek
     * @param startTime
     * @param endTime
     * @return
     */
    int countTimeConflict(@Param("studentId") Long studentId, @Param("courseId") Long courseId, @Param("dayOfWeek") Integer dayOfWeek, @Param("startTime") LocalTime startTime, @Param("endTime") LocalTime endTime);

    /**
     * 把已退记录改回已选，WHERE status='DROPPED' 保证并发下只有一次成功
     *
     * @param id
     * @return 影响行数，0 说明状态已被并发改掉
     */
    int markSelected(@Param("id") Long id);

    /**
     * 把已选记录改为已退，WHERE status='SELECTED' 保证并发下只有一次成功
     *
     * @param id
     * @return 影响行数，0 说明状态已被并发改掉
     */
    int markDropped(@Param("id") Long id);


    /**
     * 连表查学生课表
     *
     * @param studentId
     * @return
     */
    List<EnrollmentVO> selectByStudent(@Param("studentId") Long studentId);

    /**
     * 连表查课程名单
     *
     * @param courseId
     * @return
     */
    List<CourseStudentVO> selectByCourse(@Param("courseId") Long courseId);

    /**
     * 分页查全部，参数是 IPage 不是 Page
     *
     * @param page
     * @return
     */
    IPage<EnrollmentVO> selectAllPage(IPage<EnrollmentVO> page);
}
