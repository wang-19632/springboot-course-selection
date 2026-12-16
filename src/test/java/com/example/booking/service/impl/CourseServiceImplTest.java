package com.example.booking.service.impl;

import com.example.booking.common.ForbiddenException;
import com.example.booking.dto.CourseSaveDTO;
import com.example.booking.entity.Course;
import com.example.booking.entity.User;
import com.example.booking.mapper.CourseMapper;
import com.example.booking.mapper.UserMapper;
import com.example.booking.vo.CourseVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CourseServiceImplTest {

    @Mock
    private CourseMapper courseMapper;
    @Mock
    private UserMapper userMapper;

    @InjectMocks
    private CourseServiceImpl service;

    private CourseSaveDTO dto() {
        CourseSaveDTO d = new CourseSaveDTO();
        d.setCode("CS101");
        d.setName("数据结构");
        d.setCredit(new BigDecimal("4.0"));
        d.setCapacity(60);
        d.setSemester("2026-2027-1");
        d.setDayOfWeek(1);
        d.setStartTime(LocalTime.of(8, 0));
        d.setEndTime(LocalTime.of(9, 40));
        d.setLocation("A301");
        return d;
    }

    private Course course(Long id, String status, Long teacherId) {
        Course c = new Course();
        c.setId(id);
        c.setCode("CS101");
        c.setName("数据结构");
        c.setTeacherId(teacherId);
        c.setCredit(new BigDecimal("4.0"));
        c.setCapacity(60);
        c.setEnrolled(10);
        c.setStatus(status);
        c.setSemester("2026-2027-1");
        c.setDayOfWeek(1);
        c.setStartTime(LocalTime.of(8, 0));
        c.setEndTime(LocalTime.of(9, 40));
        c.setLocation("A301");
        return c;
    }

    // ---------------- create ----------------

    @Test
    @DisplayName("创建：教师创建强制落到自己名下，忽略请求体里的 teacherId")
    void create_teacherForcesSelfAsTeacher() {
        CourseSaveDTO d = dto();
        d.setTeacherId(99L);
        doAnswer(inv -> {
            inv.<Course>getArgument(0).setId(100L);
            return 1;
        }).when(courseMapper).insert(any(Course.class));

        Long id = service.create(d, 11L, "TEACHER");

        assertEquals(100L, id);
        ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
        verify(courseMapper).insert(captor.capture());
        Course saved = captor.getValue();
        assertEquals(11L, saved.getTeacherId());
        assertEquals("DRAFT", saved.getStatus());
        assertEquals(0, saved.getEnrolled());
    }

    @Test
    @DisplayName("创建：管理员未指定教师，拒绝")
    void create_adminWithoutTeacher_rejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.create(dto(), 12L, "ADMIN"));
        assertEquals("管理员创建课程时必须指定授课教师", ex.getMessage());
        verify(courseMapper, never()).insert(any(Course.class));
    }

    @Test
    @DisplayName("创建：管理员指定的用户不存在或不是教师，拒绝")
    void create_adminWithNonTeacher_rejected() {
        CourseSaveDTO d = dto();
        d.setTeacherId(2L);
        User student = new User();
        student.setId(2L);
        student.setRole("STUDENT");
        when(userMapper.selectById(2L)).thenReturn(student);

        assertThrows(IllegalArgumentException.class, () -> service.create(d, 12L, "ADMIN"));
        verify(courseMapper, never()).insert(any(Course.class));
    }

    @Test
    @DisplayName("创建：管理员指定合法教师，落到该教师名下")
    void create_adminWithValidTeacher_ok() {
        CourseSaveDTO d = dto();
        d.setTeacherId(9L);
        User teacher = new User();
        teacher.setId(9L);
        teacher.setRole("TEACHER");
        when(userMapper.selectById(9L)).thenReturn(teacher);

        service.create(d, 12L, "ADMIN");

        ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
        verify(courseMapper).insert(captor.capture());
        assertEquals(9L, captor.getValue().getTeacherId());
    }

    @Test
    @DisplayName("创建：开始时间晚于结束时间，拒绝")
    void create_startAfterEnd_rejected() {
        CourseSaveDTO d = dto();
        d.setStartTime(LocalTime.of(10, 0));
        d.setEndTime(LocalTime.of(9, 0));

        assertThrows(IllegalArgumentException.class, () -> service.create(d, 11L, "TEACHER"));
        verify(courseMapper, never()).insert(any(Course.class));
    }

    // ---------------- update ----------------

    @Test
    @DisplayName("修改：请求体里的 teacherId 被忽略，归属保持不变")
    void update_ignoresTeacherIdInBody() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "DRAFT", 11L));
        CourseSaveDTO d = dto();
        d.setTeacherId(99L);

        service.update(1L, d, 11L, "TEACHER");

        ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
        verify(courseMapper).updateById(captor.capture());
        assertEquals(11L, captor.getValue().getTeacherId());
    }

    @Test
    @DisplayName("修改：教师改别人的课抛 403")
    void update_notOwner_forbidden() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "DRAFT", 11L));

        assertThrows(ForbiddenException.class, () -> service.update(1L, dto(), 9L, "TEACHER"));
        verify(courseMapper, never()).updateById(any(Course.class));
    }

    @Test
    @DisplayName("修改：课程不存在抛 400")
    void update_courseMissing_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.update(1L, dto(), 11L, "TEACHER"));
    }

    @Test
    @DisplayName("修改：已发布课程改名称被锁定")
    void update_publishedLockedFields_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLISHED", 11L));
        CourseSaveDTO d = dto();
        d.setName("新名字");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.update(1L, d, 11L, "TEACHER"));

        assertEquals("已发布课程只能修改地点和容量", ex.getMessage());
        verify(courseMapper, never()).updateById(any(Course.class));
    }

    @Test
    @DisplayName("修改：已发布课程可改地点和容量")
    void update_publishedAllowsLocationAndCapacity() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLISHED", 11L));
        CourseSaveDTO d = dto();
        d.setCapacity(80);
        d.setLocation("B202");

        service.update(1L, d, 11L, "TEACHER");

        ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
        verify(courseMapper).updateById(captor.capture());
        assertEquals(80, captor.getValue().getCapacity());
        assertEquals("B202", captor.getValue().getLocation());
    }

    @Test
    @DisplayName("修改：容量小于已选人数，拒绝")
    void update_capacityBelowEnrolled_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLISHED", 11L)); // enrolled = 10
        CourseSaveDTO d = dto();
        d.setCapacity(5);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.update(1L, d, 11L, "TEACHER"));

        assertTrue(ex.getMessage().contains("容量不能小于已选人数"));
        verify(courseMapper, never()).updateById(any(Course.class));
    }

    // ---------------- changeStatus ----------------

    @Test
    @DisplayName("状态机：合法流转全部放行")
    void changeStatus_legalTransitions_allowed() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "DRAFT", 11L));
        service.changeStatus(1L, "PUBLISHED", 11L, "TEACHER");

        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLISHED", 11L));
        service.changeStatus(1L, "CLOSED", 11L, "TEACHER");

        when(courseMapper.selectById(1L)).thenReturn(course(1L, "CLOSED", 11L));
        service.changeStatus(1L, "PUBLISHED", 11L, "TEACHER");

        verify(courseMapper, org.mockito.Mockito.times(3)).updateById(any(Course.class));
    }

    @Test
    @DisplayName("状态机：DRAFT 直接 CLOSED 被拒绝")
    void changeStatus_draftToClosed_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "DRAFT", 11L));
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(1L, "CLOSED", 11L, "TEACHER"));
        verify(courseMapper, never()).updateById(any(Course.class));
    }

    @Test
    @DisplayName("状态机：PUBLISHED 回 DRAFT 被拒绝")
    void changeStatus_publishedToDraft_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "PUBLISHED", 11L));
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(1L, "DRAFT", 11L, "TEACHER"));
        verify(courseMapper, never()).updateById(any(Course.class));
    }

    @Test
    @DisplayName("状态机：非法目标状态被拒绝")
    void changeStatus_unknownTarget_rejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.changeStatus(1L, "ARCHIVED", 11L, "TEACHER"));
        assertTrue(ex.getMessage().contains("非法的课程状态"));
        verify(courseMapper, never()).selectById(anyLong());
    }

    @Test
    @DisplayName("状态机：教师改别的老师的课状态抛 403")
    void changeStatus_notOwner_forbidden() {
        when(courseMapper.selectById(1L)).thenReturn(course(1L, "DRAFT", 11L));
        assertThrows(ForbiddenException.class, () -> service.changeStatus(1L, "PUBLISHED", 9L, "TEACHER"));
    }

    // ---------------- getDetail / list ----------------

    @Test
    @DisplayName("详情：学生对未发布课程表现为不存在")
    void getDetail_studentCannotSeeUnpublished() {
        CourseVO vo = new CourseVO();
        vo.setId(7L);
        vo.setStatus("DRAFT");
        when(courseMapper.selectVOById(7L)).thenReturn(vo);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.getDetail(7L, "STUDENT"));
        assertEquals("课程不存在", ex.getMessage());
    }

    @Test
    @DisplayName("详情：学生可看已发布，教师可看草稿，课程不存在抛 400")
    void getDetail_visibilityMatrix() {
        CourseVO draft = new CourseVO();
        draft.setId(7L);
        draft.setStatus("DRAFT");
        when(courseMapper.selectVOById(7L)).thenReturn(draft);
        assertEquals("DRAFT", service.getDetail(7L, "TEACHER").getStatus());
        assertEquals("DRAFT", service.getDetail(7L, "ADMIN").getStatus());

        CourseVO published = new CourseVO();
        published.setId(8L);
        published.setStatus("PUBLISHED");
        when(courseMapper.selectVOById(8L)).thenReturn(published);
        assertEquals("PUBLISHED", service.getDetail(8L, "STUDENT").getStatus());

        when(courseMapper.selectVOById(9L)).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.getDetail(9L, "TEACHER"));
    }

    @Test
    @DisplayName("列表：教师查自己，管理员查全部，课程市场委托关键词查询")
    void listQueries_delegate() {
        List<CourseVO> rows = List.of(new CourseVO());
        when(courseMapper.selectVOByTeacher(11L)).thenReturn(rows);
        when(courseMapper.selectVOByTeacher(null)).thenReturn(rows);
        when(courseMapper.selectPublishedVO("数据")).thenReturn(rows);

        assertEquals(rows, service.listMine(11L, "TEACHER"));
        assertEquals(rows, service.listMine(12L, "ADMIN"));
        assertEquals(rows, service.listPublished("数据"));

        verify(courseMapper).selectVOByTeacher(11L);
        verify(courseMapper).selectVOByTeacher(null);
        verify(courseMapper).selectPublishedVO("数据");
    }
}
