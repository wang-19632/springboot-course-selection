package com.example.booking.service.impl;

import com.example.booking.config.CacheConfig;
import com.example.booking.entity.Course;
import com.example.booking.mapper.CourseMapper;
import com.example.booking.mapper.UserMapper;
import com.example.booking.service.CourseService;
import com.example.booking.vo.CourseVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.math.BigDecimal;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通过真实的 Spring Cache 代理验证 @Cacheable / @CacheEvict 行为，
 * 重点是 P0-4：课程详情缓存不能跨角色复用。
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = CourseDetailCacheTest.TestConfig.class)
class CourseDetailCacheTest {

    @Configuration
    @Import({CacheConfig.class, CourseServiceImpl.class})
    static class TestConfig {
        @Bean
        CourseMapper courseMapper() {
            return Mockito.mock(CourseMapper.class);
        }

        @Bean
        UserMapper userMapper() {
            return Mockito.mock(UserMapper.class);
        }
    }

    @Autowired
    private CourseService courseService;
    @Autowired
    private CourseMapper courseMapper;
    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void reset() {
        Mockito.reset(courseMapper);
        for (String name : new String[]{CacheConfig.COURSE_LIST, CacheConfig.COURSE_DETAIL}) {
            var cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }

    private CourseVO vo(Long id, String status) {
        CourseVO vo = new CourseVO();
        vo.setId(id);
        vo.setCode("CS101");
        vo.setName("数据结构");
        vo.setStatus(status);
        vo.setTeacherId(11L);
        vo.setCapacity(60);
        vo.setEnrolled(10);
        return vo;
    }

    @Test
    @DisplayName("P0-4 回归：教师查过草稿课后，学生紧接着查同一 id 不能命中教师缓存")
    void teacherCachedDraft_doesNotLeakToStudent() {
        when(courseMapper.selectVOById(7L)).thenReturn(vo(7L, "DRAFT"));

        CourseVO teacherView = courseService.getDetail(7L, "TEACHER");
        assertEquals("DRAFT", teacherView.getStatus());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> courseService.getDetail(7L, "STUDENT"));
        assertEquals("课程不存在", ex.getMessage());

        // 学生走的是自己的缓存键，未命中后回源查库并做可见性校验
        verify(courseMapper, times(2)).selectVOById(7L);
    }

    @Test
    @DisplayName("同一角色重复查询命中缓存，只回源一次")
    void sameRole_hitsCache() {
        when(courseMapper.selectVOById(8L)).thenReturn(vo(8L, "PUBLISHED"));

        CourseVO first = courseService.getDetail(8L, "STUDENT");
        CourseVO second = courseService.getDetail(8L, "STUDENT");

        assertEquals("PUBLISHED", first.getStatus());
        assertEquals("PUBLISHED", second.getStatus());
        verify(courseMapper, times(1)).selectVOById(8L);
    }

    @Test
    @DisplayName("改状态后 @CacheEvict 清空详情缓存，学生立刻读到新状态")
    void changeStatus_evictsDetailCache() {
        Course course = new Course();
        course.setId(8L);
        course.setCode("EN101");
        course.setName("大学英语");
        course.setTeacherId(11L);
        course.setCredit(new BigDecimal("4.0"));
        course.setCapacity(55);
        course.setEnrolled(1);
        course.setStatus("PUBLISHED");
        course.setSemester("2026-2027-1");
        course.setDayOfWeek(1);
        course.setStartTime(LocalTime.of(14, 0));
        course.setEndTime(LocalTime.of(15, 40));
        course.setLocation("D201");

        when(courseMapper.selectById(8L)).thenReturn(course);
        when(courseMapper.selectVOById(8L))
                .thenReturn(vo(8L, "PUBLISHED"))
                .thenReturn(vo(8L, "CLOSED"));

        assertEquals("PUBLISHED", courseService.getDetail(8L, "STUDENT").getStatus());

        courseService.changeStatus(8L, "CLOSED", 11L, "TEACHER");
        verify(courseMapper, times(1)).updateById(any(Course.class));

        assertThrows(IllegalArgumentException.class, () -> courseService.getDetail(8L, "STUDENT"));
        verify(courseMapper, times(2)).selectVOById(8L);
    }
}
