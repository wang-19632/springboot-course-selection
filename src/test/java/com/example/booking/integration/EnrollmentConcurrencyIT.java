package com.example.booking.integration;

import com.example.booking.mapper.CourseMapper;
import com.example.booking.service.EnrollmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真 MySQL 并发集成测试（P0-1 回归）。
 * 使用独立临时库 booking_it，每次运行会重建，不碰 booking 库。
 * 默认 mvn test 不会执行（类名以 IT 结尾），手动执行：
 *   mvn -o test -Dtest=EnrollmentConcurrencyIT
 * 可用 -Dit.db.host/-Dit.db.port/-Dit.db.user/-Dit.db.password 覆盖连接信息。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIf("dbAvailable")
class EnrollmentConcurrencyIT {

    private static final String HOST = System.getProperty("it.db.host", "localhost");
    private static final String PORT = System.getProperty("it.db.port", "3306");
    private static final String USER = System.getProperty("it.db.user", "root");
    private static final String PASSWORD = System.getProperty("it.db.password", "123456");
    private static final String DB = "booking_it";
    private static final String PARAMS = "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false";

    private static String serverUrl() {
        return "jdbc:mysql://" + HOST + ":" + PORT + "/" + PARAMS;
    }

    private static String dbUrl() {
        return "jdbc:mysql://" + HOST + ":" + PORT + "/" + DB + PARAMS;
    }

    static boolean dbAvailable() {
        try (Connection c = DriverManager.getConnection(serverUrl(), USER, PASSWORD)) {
            return c.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        try (Connection conn = DriverManager.getConnection(serverUrl(), USER, PASSWORD)) {
            runScript(conn, "sql/schema.sql");
            runScript(conn, "sql/seed-data.sql");
        } catch (Exception e) {
            throw new IllegalStateException("初始化集成测试库 " + DB + " 失败", e);
        }
        registry.add("spring.datasource.url", EnrollmentConcurrencyIT::dbUrl);
        registry.add("spring.datasource.username", () -> USER);
        registry.add("spring.datasource.password", () -> PASSWORD);
    }

    private static void runScript(Connection conn, String relativePath) throws Exception {
        String sql = Files.readString(Path.of(relativePath), StandardCharsets.UTF_8)
                .replaceAll("\\bbooking\\b", DB);
        ScriptUtils.executeSqlScript(conn,
                new EncodedResource(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8));
    }

    @Autowired
    private EnrollmentService enrollmentService;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CourseMapper courseMapper;

    @BeforeEach
    void resetFixture() {
        // 固定三个场景：
        // student3/course3 已选（退课并发），student7/course8 已退（重选并发），student8/course1 无记录（首次选课并发）
        jdbc.update("DELETE FROM enrollment WHERE student_id IN (3, 7, 8)");
        jdbc.update("INSERT INTO enrollment (student_id, course_id, status, created_at, dropped_at) VALUES (3, 3, 'SELECTED', NOW(), NULL)");
        jdbc.update("INSERT INTO enrollment (student_id, course_id, status, created_at, dropped_at) VALUES (7, 8, 'DROPPED', NOW(), NOW())");
        jdbc.update("UPDATE course c SET enrolled = (SELECT COUNT(*) FROM enrollment e WHERE e.course_id = c.id AND e.status = 'SELECTED')");
        jdbc.update("UPDATE system_config SET config_value = '2000-01-01 00:00:00' WHERE config_key = 'selection_open'");
        jdbc.update("UPDATE system_config SET config_value = '2099-12-31 23:59:59' WHERE config_key = 'selection_close'");
    }

    private record RaceResult(int success, List<Throwable> errors) {
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Exception;
    }

    private RaceResult race(int threads, ThrowingRunnable task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        Queue<Throwable> errors = new ConcurrentLinkedQueue<>();
        List<Future<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Boolean> callable = () -> {
                start.await();
                try {
                    task.run();
                    return true;
                } catch (Throwable t) {
                    errors.add(t);
                    return false;
                }
            };
            futures.add(pool.submit(callable));
        }
        start.countDown();
        int success = 0;
        for (Future<Boolean> f : futures) {
            if (Boolean.TRUE.equals(f.get(60, TimeUnit.SECONDS))) {
                success++;
            }
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        return new RaceResult(success, new ArrayList<>(errors));
    }

    private int enrolledOf(long courseId) {
        Integer value = jdbc.queryForObject("SELECT enrolled FROM course WHERE id = ?", Integer.class, courseId);
        return value == null ? -1 : value;
    }

    private int selectedCountOf(long courseId) {
        Integer value = jdbc.queryForObject(
                "SELECT COUNT(*) FROM enrollment WHERE course_id = ? AND status = 'SELECTED'", Integer.class, courseId);
        return value == null ? -1 : value;
    }

    @Test
    @DisplayName("P0-1 并发退课：20 个并发只有 1 个成功，名额只释放 1 次")
    void concurrentDrop_releasesSeatExactlyOnce() throws Exception {
        RaceResult result = race(20, () -> enrollmentService.drop(3L, 3L));

        assertEquals(1, result.success());
        assertEquals(19, result.errors().size());
        assertTrue(result.errors().stream().allMatch(e -> e instanceof IllegalArgumentException),
                () -> result.errors().stream().map(Object::toString).toList().toString());

        assertEquals(0, enrolledOf(3L));
        assertEquals(0, selectedCountOf(3L));
        assertEquals("DROPPED", jdbc.queryForObject(
                "SELECT status FROM enrollment WHERE student_id = 3 AND course_id = 3", String.class));
        assertNotNull(jdbc.queryForObject(
                "SELECT dropped_at FROM enrollment WHERE student_id = 3 AND course_id = 3", Object.class));
        assertTrue(courseMapper.selectEnrolledMismatch().isEmpty());
    }

    @Test
    @DisplayName("P0-1 并发重选：20 个并发只有 1 个成功，名额只扣 1 次，不产生重复记录")
    void concurrentReEnroll_occupiesSeatExactlyOnce() throws Exception {
        int before = enrolledOf(8L); // seed 后应为 1（student01）

        RaceResult result = race(20, () -> enrollmentService.enroll(8L, 7L));

        assertEquals(1, result.success());
        assertEquals(19, result.errors().size());
        assertTrue(result.errors().stream().allMatch(e -> e instanceof IllegalArgumentException),
                () -> result.errors().stream().map(Object::toString).toList().toString());

        assertEquals(before + 1, enrolledOf(8L));
        assertEquals(before + 1, selectedCountOf(8L));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM enrollment WHERE student_id = 7 AND course_id = 8", Integer.class));
        assertEquals("SELECTED", jdbc.queryForObject(
                "SELECT status FROM enrollment WHERE student_id = 7 AND course_id = 8", String.class));
        assertNull(jdbc.queryForObject(
                "SELECT dropped_at FROM enrollment WHERE student_id = 7 AND course_id = 8", Object.class));
        assertTrue(courseMapper.selectEnrolledMismatch().isEmpty());
    }

    @Test
    @DisplayName("P0-1 并发首次选课：20 个并发只有 1 个成功，唯一索引兜底且名额只扣 1 次")
    void concurrentFirstEnroll_occupiesSeatExactlyOnce() throws Exception {
        int before = enrolledOf(1L); // seed 后应为 3

        RaceResult result = race(20, () -> enrollmentService.enroll(1L, 8L));

        assertEquals(1, result.success());
        assertEquals(19, result.errors().size());
        assertTrue(result.errors().stream().allMatch(
                        e -> e instanceof DuplicateKeyException || e instanceof IllegalArgumentException),
                () -> result.errors().stream().map(Object::toString).toList().toString());

        assertEquals(before + 1, enrolledOf(1L));
        assertEquals(before + 1, selectedCountOf(1L));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM enrollment WHERE student_id = 8 AND course_id = 1", Integer.class));
        assertEquals("SELECTED", jdbc.queryForObject(
                "SELECT status FROM enrollment WHERE student_id = 8 AND course_id = 1", String.class));
        assertTrue(courseMapper.selectEnrolledMismatch().isEmpty());
    }
}
