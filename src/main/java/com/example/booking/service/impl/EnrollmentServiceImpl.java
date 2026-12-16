package com.example.booking.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.booking.common.ForbiddenException;
import com.example.booking.common.PageResult;
import com.example.booking.constant.UserRole;
import com.example.booking.entity.Course;
import com.example.booking.entity.Enrollment;
import com.example.booking.mapper.CourseMapper;
import com.example.booking.mapper.EnrollmentMapper;
import com.example.booking.service.ConfigService;
import com.example.booking.service.EnrollmentService;
import com.example.booking.vo.CourseStudentVO;
import com.example.booking.vo.EnrollmentVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class EnrollmentServiceImpl implements EnrollmentService {


    @Autowired
    private EnrollmentMapper enrollmentMapper;
    @Autowired
    private CourseMapper courseMapper;
    @Autowired
    private ConfigService configService;

    /**
     * 选课，扣名额并写记录
     *
     * @param courseId
     * @param studentId
     */
    @Override
    @Transactional
    public void enroll(Long courseId, Long studentId) {
//        1.课程存在且发布
        Course course = loadOpenCourse(courseId);

//        2.查寻他的选课记录
        Enrollment enrollment = enrollmentMapper.selectByStudentAndCourse(studentId, courseId);

//        3.判断是否选过这门课
        if (enrollment != null && "SELECTED".equals(enrollment.getStatus())) {
            throw new IllegalArgumentException("课程已选");
        }

//        4.时间校验
        assertNoConflict(studentId, course);

//        5.扣除名额,返回受影响的条数,要是0的话就是满了
        if (courseMapper.tryOccupySeat(courseId) == 0) {
            throw new IllegalArgumentException("名额已满");
        }
//        6.选课,插入数据
        if (enrollment == null) {
            enrollmentMapper.insert(new Enrollment(null, studentId, courseId, "SELECTED", LocalDateTime.now(), null));
        } else if (enrollmentMapper.markSelected(enrollment.getId()) == 0) {
            // 并发重选：另一请求已把状态改掉，抛异常回滚本事务刚扣的名额
            throw new IllegalArgumentException("选课状态已变更，请刷新后重试");
        }

    }

    /**
     * 退课，改状态并释放名额
     *
     * @param courseId
     * @param studentId
     */
    @Override
    @Transactional
    public void drop(Long courseId, Long studentId) {

//        1.查寻他的选课记录
        Enrollment enrollment = enrollmentMapper.selectByStudentAndCourse(studentId, courseId);
//        2.判断是否退过这门课
        if (enrollment != null && "DROPPED".equals(enrollment.getStatus())) {
            throw new IllegalArgumentException("课程已退");
        }
        if (enrollment == null) {
            throw new IllegalArgumentException("从未选过本门课");
        }

//        3.退课,条件更新选课表，只有真正从 SELECTED 改成 DROPPED 的那一次才释放名额
        if (enrollmentMapper.markDropped(enrollment.getId()) == 0) {
            throw new IllegalArgumentException("课程已退");
        }
//        4.释放名额
        courseMapper.releaseSeat(courseId);

    }

    /**
     * 查学生的课表，只含 SELECTED， 按星期和时间排序
     *
     * @param studentId
     * @return
     */
    @Override
    public List<EnrollmentVO> listMine(Long studentId) {
        return enrollmentMapper.selectByStudent(studentId);

    }

    /**
     * 查课程名单，先校验课程存在和归属
     *
     * @param courseId
     * @param userId
     * @param role
     * @return
     */
    @Override
    public List<CourseStudentVO> listCourseStudents(Long courseId, Long userId, String role) {
        loadOwned(courseId, userId, role);
        return enrollmentMapper.selectByCourse(courseId);

    }

    /**
     * 管理员全量分页，含已退记录
     *
     * @param page
     * @param size
     * @return
     */
    @Override
    public PageResult<EnrollmentVO> pageAll(int page, int size) {
        int current = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);

        Page<EnrollmentVO> mpPage = new Page<>(current, pageSize);
//        不用返回，他的返回值会自动填充到mpPage中
        enrollmentMapper.selectAllPage(mpPage);
        return PageResult.of(mpPage);
    }


    /**
     * 查课程，不存在抛400，状态不是 PUBLISHED 抛400
     *
     * @param courseId
     * @return
     */
    private Course loadOpenCourse(Long courseId) {
        Course course = courseMapper.selectById(courseId);
        if (course == null || !"PUBLISHED".equals(course.getStatus())) {
            throw new IllegalArgumentException("课程不存在或者未发布");
        }
        assertSelectionOpen();
        return course;
    }

    /**
     * 数冲突课程，大于0抛400
     *
     * @param studentId
     * @param course
     */
    private void assertNoConflict(Long studentId, Course course) {

        if (enrollmentMapper.countTimeConflict(studentId, course.getId(), course.getDayOfWeek(), course.getStartTime(), course.getEndTime()) > 0) {
            throw new IllegalArgumentException("存在课程冲突");
        }
    }


    //    -------------自定义方法------------

    /**
     * 查课程并校验归属，教师操作别人的课直接403；管理员放行
     *
     * @param courseId
     * @param userId
     * @param role
     * @return
     */
    private Course loadOwned(Long courseId, Long userId, String role) {
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new IllegalArgumentException("课程不存在");
        }
        if (UserRole.ADMIN.name().equals(role)) {
            return course;
        }
        if (!Objects.equals(course.getTeacherId(), userId)) {
            throw new ForbiddenException("无权操作该课程");
        }
        return course;
    }

    private void assertSelectionOpen() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime open = configService.getDateTime("selection_open");
        LocalDateTime close = configService.getDateTime("selection_close");
        if (open != null && now.isBefore(open)) {
            throw new IllegalArgumentException("选课尚未开始");
        }
        if (close != null && now.isAfter(close)) {
            throw new IllegalArgumentException("选课已结束");
        }
    }
}
