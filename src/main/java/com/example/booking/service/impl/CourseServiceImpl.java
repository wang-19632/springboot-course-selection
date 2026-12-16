package com.example.booking.service.impl;

import com.example.booking.common.ForbiddenException;
import com.example.booking.config.CacheConfig;
import com.example.booking.constant.UserRole;
import com.example.booking.dto.CourseSaveDTO;
import com.example.booking.entity.Course;
import com.example.booking.entity.User;
import com.example.booking.mapper.CourseMapper;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.CourseService;
import com.example.booking.vo.CourseVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@Slf4j
public class CourseServiceImpl implements CourseService {

    private static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED", "CLOSED");

    @Autowired
    private CourseMapper courseMapper;
    @Autowired
    private UserMapper userMapper;

    /**
     * 创建课程，返回新课程id。教师落到自己名下，管理员按 dto.teacherId 指定
     * 教师自己创建的时候就传入教师自己的id，要是管理员创建，就返回教师的id
     *
     * @param dto
     * @param userId
     * @param role
     * @return
     */
    @Override
    @CacheEvict(value = {CacheConfig.COURSE_LIST, CacheConfig.COURSE_DETAIL}, allEntries = true)
    public Long create(CourseSaveDTO dto, Long userId, String role) {

        if (dto.getStartTime().isAfter(dto.getEndTime())) {
            throw new IllegalArgumentException("开始时间要在结束时间之前");
        }
        Course course = new Course();
        Long teacherId = resolveTeacherId(dto, userId, role);
        BeanUtils.copyProperties(dto, course);
        course.setTeacherId(teacherId);
        course.setCreatedAt(LocalDateTime.now());
        course.setUpdatedAt(LocalDateTime.now());
        course.setStatus("DRAFT");
        course.setEnrolled(0);
        courseMapper.insert(course);
        return course.getId();
    }

    /**
     * 修改课程，先校验归属再校验状态和字段
     *
     * @param courseId
     * @param dto
     * @param userId
     * @param role
     */
    @CacheEvict(value = {CacheConfig.COURSE_LIST, CacheConfig.COURSE_DETAIL}, allEntries = true)
    public void update(Long courseId, CourseSaveDTO dto, Long userId, String role) {
        Course course = loadOwned(courseId, userId, role);
        // 授课教师归属只能在创建时确定，修改请求体里的 teacherId 一律忽略
        Long teacherId = course.getTeacherId();

        if (dto.getStartTime().isAfter(dto.getEndTime())) {
            throw new IllegalArgumentException("开始时间要在结束时间之前");
        }

        assertEditable(course, dto);

        if (dto.getCapacity() < course.getEnrolled()) {
            throw new IllegalArgumentException("容量不能小于已选人数 " + course.getEnrolled());
        }

        BeanUtils.copyProperties(dto, course);
        course.setTeacherId(teacherId);
        courseMapper.updateById(course);
    }

    /**
     * 发布/下架/重新上架，非法流转抛400
     *
     * @param courseId
     * @param targetstatus
     * @param userId
     * @param role
     */
    @CacheEvict(value = {CacheConfig.COURSE_LIST, CacheConfig.COURSE_DETAIL}, allEntries = true)
    public void changeStatus(Long courseId, String targetstatus, Long userId, String role) {
        if (!STATUSES.contains(targetstatus)) {
            throw new IllegalArgumentException("存在非法的课程状态:" + targetstatus);
        }
        Course course = loadOwned(courseId, userId, role);
        assertTransition(course.getStatus(), targetstatus);
        course.setStatus(targetstatus);
        courseMapper.updateById(course);
    }

    /**
     * 教师查自己的课；管理员查全部
     * 在coursemapper里面实现的功能
     *
     * @param userId
     * @param role
     * @return
     */
    @Override
    public List<CourseVO> listMine(Long userId, String role) {
//        判断是否为管理员，是的返回空，即全查，反之返回用户id即教师id
        Long teacherId = UserRole.ADMIN.name().equals(role) ? null : userId;
        return courseMapper.selectVOByTeacher(teacherId);
    }

    /**
     * 课程详情，不存在抛400。学生只能看已发布的课
     *
     * @param courseId
     * @param role
     * @return
     */
    // 缓存键必须带角色：学生与非学生看到的是两套可见性结果（未发布课程对学生不可见），不能共用一条缓存
    @Cacheable(value = CacheConfig.COURSE_DETAIL, key = "#courseId + ':' + #role")
    public CourseVO getDetail(Long courseId, String role) {
        CourseVO coursevo = courseMapper.selectVOById(courseId);
        // 草稿和已下架的课对学生表现为不存在，避免通过猜 id 看到未公开的课
        if (coursevo == null || (UserRole.STUDENT.name().equals(role) && !"PUBLISHED".equals(coursevo.getStatus()))) {
            throw new IllegalArgumentException("课程不存在");
        }
        return coursevo;
    }

    @Cacheable(value = CacheConfig.COURSE_LIST, key = "#keyword==null?'':#keyword")
    public List<CourseVO> listPublished(String keyword) {
        return courseMapper.selectPublishedVO(keyword);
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

    /**
     * 按状态判断哪些字段被锁定， PUBLISHED 改了不该改的字段抛400
     * 已发布课程只允许改地点和容量，其余字段锁定
     *
     * @param course
     * @param dto
     */
    private void assertEditable(Course course, CourseSaveDTO dto) {
        if (!"PUBLISHED".equals(course.getStatus())) {
//            未发布的课程不校验
            return;
        }
//一个个比较，除了容量和地点，其他必须一样
        if (course.getCredit().compareTo(dto.getCredit()) != 0
                || !Objects.equals(course.getName(), dto.getName())
                || !Objects.equals(course.getCode(), dto.getCode())
                || !Objects.equals(course.getSemester(), dto.getSemester())
                || !Objects.equals(course.getDayOfWeek(), dto.getDayOfWeek())
                || !Objects.equals(course.getStartTime(), dto.getStartTime())
                || !Objects.equals(course.getEndTime(), dto.getEndTime())) {
            throw new IllegalArgumentException("已发布课程只能修改地点和容量");
        }
    }

    /**
     * 状态机校验，对照上面那表
     *
     * @param from
     * @param to
     */
    private void assertTransition(String from, String to) {
        boolean allowed = switch (from) {
            case "DRAFT" -> "PUBLISHED".equals(to);
            case "PUBLISHED" -> "CLOSED".equals(to);
            case "CLOSED" -> "PUBLISHED".equals(to);
            default -> false;
        };
        if (!allowed) {
            throw new IllegalArgumentException("不允许的状态流转：" + from + " → " + to);
        }
    }


    /**
     * 教师自己创建的时候就传入教师自己的id，要是管理员创建，就返回教师的id
     *
     * @param dto
     * @param userId
     * @param role
     * @return
     */
    private Long resolveTeacherId(CourseSaveDTO dto, Long userId, String role) {
//        教师自己创建,返回用户id
        if (UserRole.TEACHER.name().equals(role)) {
            return userId;
        }
        if (dto.getTeacherId() == null) {
            throw new IllegalArgumentException("管理员创建课程时必须指定授课教师");
        }
        User teacher = userMapper.selectById(dto.getTeacherId());
        if (teacher == null || !UserRole.TEACHER.name().equals(teacher.getRole())) {
            throw new IllegalArgumentException("指定的授课教师不存在或不是教师角色");
        }
        return teacher.getId();

    }
}
