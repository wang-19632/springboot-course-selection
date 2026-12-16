package com.example.booking.service.impl;

import com.example.booking.common.ForbiddenException;
import com.example.booking.common.PageResult;
import com.example.booking.entity.Course;
import com.example.booking.entity.Enrollment;
import com.example.booking.mapper.CourseMapper;
import com.example.booking.mapper.EnrollmentMapper;
import com.example.booking.service.ConfigService;
import com.example.booking.vo.CourseStudentVO;
import com.example.booking.vo.EnrollmentVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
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
class EnrollmentServiceImplTest {

    @Mock
    private EnrollmentMapper enrollmentMapper;
    @Mock
    private CourseMapper courseMapper;
    @Mock
    private ConfigService configService;

    @InjectMocks
    private EnrollmentServiceImpl service;

    @BeforeEach
    void setUpWindow() {
        when(configService.getDateTime("selection_open")).thenReturn(LocalDateTime.now().minusDays(1));
        when(configService.getDateTime("selection_close")).thenReturn(LocalDateTime.now().plusDays(1));
    }

    private Course publishedCourse() {
        Course c = new Course();
        c.setId(1L);
        c.setStatus("PUBLISHED");
        c.setTeacherId(11L);
        c.setCapacity(50);
        c.setEnrolled(5);
        c.setDayOfWeek(1);
        c.setStartTime(LocalTime.of(8, 0));
        c.setEndTime(LocalTime.of(9, 40));
        return c;
    }

    // ---------------- enroll ----------------

    @Test
    @DisplayName("选课：首次选课，扣名额后插入 SELECTED 记录")
    void enroll_firstTime_insertsSelected() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L)).thenReturn(null);
        when(enrollmentMapper.countTimeConflict(2L, 1L, 1, LocalTime.of(8, 0), LocalTime.of(9, 40))).thenReturn(0);
        when(courseMapper.tryOccupySeat(1L)).thenReturn(1);
        when(enrollmentMapper.insert(any(Enrollment.class))).thenReturn(1);

        service.enroll(1L, 2L);

        verify(courseMapper).tryOccupySeat(1L);
        verify(enrollmentMapper).insert(any(Enrollment.class));
        verify(enrollmentMapper, never()).markSelected(anyLong());
    }

    @Test
    @DisplayName("选课：退课后重选，走条件更新而不是新插一行")
    void enroll_afterDrop_marksSelected() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        Enrollment dropped = new Enrollment(10L, 2L, 1L, "DROPPED", LocalDateTime.now().minusDays(1), LocalDateTime.now().minusHours(1));
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L)).thenReturn(dropped);
        when(enrollmentMapper.countTimeConflict(2L, 1L, 1, LocalTime.of(8, 0), LocalTime.of(9, 40))).thenReturn(0);
        when(courseMapper.tryOccupySeat(1L)).thenReturn(1);
        when(enrollmentMapper.markSelected(10L)).thenReturn(1);

        service.enroll(1L, 2L);

        verify(enrollmentMapper).markSelected(10L);
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    @DisplayName("选课：并发重选输掉的一方抛异常回滚（markSelected 影响 0 行）")
    void enroll_reEnrollRaceLost_throws() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        Enrollment dropped = new Enrollment(10L, 2L, 1L, "DROPPED", LocalDateTime.now().minusDays(1), LocalDateTime.now().minusHours(1));
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L)).thenReturn(dropped);
        when(enrollmentMapper.countTimeConflict(2L, 1L, 1, LocalTime.of(8, 0), LocalTime.of(9, 40))).thenReturn(0);
        when(courseMapper.tryOccupySeat(1L)).thenReturn(1);
        when(enrollmentMapper.markSelected(10L)).thenReturn(0);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));

        assertTrue(ex.getMessage().contains("状态已变更"), ex.getMessage());
        verify(enrollmentMapper).markSelected(10L);
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    @DisplayName("选课：课程不存在或未发布，提前拒绝且不查时间窗不扣名额")
    void enroll_courseNotOpen_rejected() {
        Course draft = publishedCourse();
        draft.setStatus("DRAFT");
        when(courseMapper.selectById(1L)).thenReturn(draft);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));

        assertTrue(ex.getMessage().contains("不存在或者未发布"));
        verify(courseMapper, never()).tryOccupySeat(anyLong());
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
        verify(configService, never()).getDateTime(any());
    }

    @Test
    @DisplayName("选课：课程不存在同样拒绝")
    void enroll_courseMissing_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));
        verify(courseMapper, never()).tryOccupySeat(anyLong());
    }

    @Test
    @DisplayName("选课：时间窗未开始，拒绝")
    void enroll_beforeOpen_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        when(configService.getDateTime("selection_open")).thenReturn(LocalDateTime.now().plusHours(1));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));

        assertEquals("选课尚未开始", ex.getMessage());
        verify(courseMapper, never()).tryOccupySeat(anyLong());
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    @DisplayName("选课：时间窗已结束，拒绝")
    void enroll_afterClose_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        when(configService.getDateTime("selection_close")).thenReturn(LocalDateTime.now().minusMinutes(1));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));

        assertEquals("选课已结束", ex.getMessage());
        verify(courseMapper, never()).tryOccupySeat(anyLong());
    }

    @Test
    @DisplayName("选课：已选过同一门课，拒绝")
    void enroll_alreadySelected_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L))
                .thenReturn(new Enrollment(1L, 2L, 1L, "SELECTED", LocalDateTime.now(), null));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));

        assertEquals("课程已选", ex.getMessage());
        verify(courseMapper, never()).tryOccupySeat(anyLong());
        verify(enrollmentMapper, never()).markSelected(anyLong());
    }

    @Test
    @DisplayName("选课：时间冲突，拒绝且不扣名额")
    void enroll_timeConflict_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L)).thenReturn(null);
        when(enrollmentMapper.countTimeConflict(2L, 1L, 1, LocalTime.of(8, 0), LocalTime.of(9, 40))).thenReturn(1);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));

        assertEquals("存在课程冲突", ex.getMessage());
        verify(courseMapper, never()).tryOccupySeat(anyLong());
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
    }

    @Test
    @DisplayName("选课：名额已满（条件更新影响 0 行），拒绝且不写记录")
    void enroll_seatFull_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L)).thenReturn(null);
        when(enrollmentMapper.countTimeConflict(2L, 1L, 1, LocalTime.of(8, 0), LocalTime.of(9, 40))).thenReturn(0);
        when(courseMapper.tryOccupySeat(1L)).thenReturn(0);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.enroll(1L, 2L));

        assertEquals("名额已满", ex.getMessage());
        verify(enrollmentMapper, never()).insert(any(Enrollment.class));
        verify(enrollmentMapper, never()).markSelected(anyLong());
    }

    // ---------------- drop ----------------

    @Test
    @DisplayName("退课：正常退课，条件更新成功后释放一次名额")
    void drop_success_releasesSeatOnce() {
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L))
                .thenReturn(new Enrollment(5L, 2L, 1L, "SELECTED", LocalDateTime.now(), null));
        when(enrollmentMapper.markDropped(5L)).thenReturn(1);

        service.drop(1L, 2L);

        verify(enrollmentMapper).markDropped(5L);
        verify(courseMapper).releaseSeat(1L);
    }

    @Test
    @DisplayName("退课：并发退课输掉的一方抛异常，绝不再次释放名额")
    void drop_raceLost_throwsWithoutReleasingSeat() {
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L))
                .thenReturn(new Enrollment(5L, 2L, 1L, "SELECTED", LocalDateTime.now(), null));
        when(enrollmentMapper.markDropped(5L)).thenReturn(0);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.drop(1L, 2L));

        assertEquals("课程已退", ex.getMessage());
        verify(courseMapper, never()).releaseSeat(anyLong());
    }

    @Test
    @DisplayName("退课：记录已是 DROPPED，拒绝且不释放名额")
    void drop_alreadyDropped_rejected() {
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L))
                .thenReturn(new Enrollment(5L, 2L, 1L, "DROPPED", LocalDateTime.now(), LocalDateTime.now()));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.drop(1L, 2L));

        assertEquals("课程已退", ex.getMessage());
        verify(enrollmentMapper, never()).markDropped(anyLong());
        verify(courseMapper, never()).releaseSeat(anyLong());
    }

    @Test
    @DisplayName("退课：从未选过，拒绝")
    void drop_neverEnrolled_rejected() {
        when(enrollmentMapper.selectByStudentAndCourse(2L, 1L)).thenReturn(null);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.drop(1L, 2L));

        assertEquals("从未选过本门课", ex.getMessage());
        verify(courseMapper, never()).releaseSeat(anyLong());
    }

    // ---------------- 查询与权限 ----------------

    @Test
    @DisplayName("课程名单：教师查别人的课抛 403，不查名单")
    void listCourseStudents_notOwner_forbidden() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse()); // teacherId = 11

        assertThrows(ForbiddenException.class, () -> service.listCourseStudents(1L, 9L, "TEACHER"));

        verify(enrollmentMapper, never()).selectByCourse(anyLong());
    }

    @Test
    @DisplayName("课程名单：课程不存在抛 400")
    void listCourseStudents_courseMissing_rejected() {
        when(courseMapper.selectById(1L)).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.listCourseStudents(1L, 9L, "TEACHER"));
    }

    @Test
    @DisplayName("课程名单：本人课程与管理员放行")
    void listCourseStudents_ownerAndAdmin_allowed() {
        when(courseMapper.selectById(1L)).thenReturn(publishedCourse());
        List<CourseStudentVO> roster = List.of(new CourseStudentVO(2L, "student02", "林晓", LocalDateTime.now()));
        when(enrollmentMapper.selectByCourse(1L)).thenReturn(roster);

        assertEquals(roster, service.listCourseStudents(1L, 11L, "TEACHER"));
        assertEquals(roster, service.listCourseStudents(1L, 12L, "ADMIN"));
        verify(enrollmentMapper, org.mockito.Mockito.times(2)).selectByCourse(1L);
    }

    @Test
    @DisplayName("我的课表：直接委托 mapper")
    void listMine_delegates() {
        List<EnrollmentVO> rows = List.of(new EnrollmentVO());
        when(enrollmentMapper.selectByStudent(2L)).thenReturn(rows);
        assertEquals(rows, service.listMine(2L));
    }

    @Test
    @DisplayName("管理员分页：page<1 归 1，size>100 截到 100")
    void pageAll_clampsParams() {
        doAnswer(inv -> inv.getArgument(0)).when(enrollmentMapper).selectAllPage(any());

        PageResult<EnrollmentVO> result = service.pageAll(0, 500);

        assertEquals(1, result.getPage());
        assertEquals(100, result.getSize());
        assertEquals(0, result.getTotal());
    }
}
