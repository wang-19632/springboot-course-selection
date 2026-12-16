SET NAMES utf8mb4;
USE booking;

-- 幂等填充：显式 id + INSERT IGNORE，重复执行不会重复插入。
-- 所有账号密码统一 123456（BCrypt cost 10）。
-- course.enrolled 必须与 enrollment 中 SELECTED 行数一致，否则数据不自洽。

INSERT IGNORE INTO user (id, username, password, role, real_name, status, created_at) VALUES
(1,  'student01', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '陈嘉宁', 1, '2026-11-25 09:00:00'),
(2,  'student02', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '林晓',   1, '2026-11-25 09:30:00'),
(3,  'student03', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '周子昂', 1, '2026-11-25 10:00:00'),
(4,  'student04', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '许安宁', 1, '2026-11-25 10:30:00'),
(5,  'student05', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '高远',   1, '2026-11-25 11:00:00'),
(6,  'student06', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '赵一鸣', 1, '2026-11-26 09:00:00'),
(7,  'student07', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '孙可',   1, '2026-11-26 09:30:00'),
(8,  'student08', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'STUDENT', '吴桐',   1, '2026-11-26 10:00:00'),
(9,  'teacher01', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'TEACHER', '张伟',   1, '2026-11-24 08:00:00'),
(10, 'teacher02', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'TEACHER', '李娜',   1, '2026-11-24 08:10:00'),
(11, 'teacher03', '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'TEACHER', '王强',   1, '2026-11-24 08:20:00'),
(12, 'admin01',   '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'ADMIN',   '系统管理员', 1, '2026-11-24 08:30:00'),
(13, 'admin02',   '$2b$10$VesVRuhnFklqHngcTtOO6OHhdbzTv4uUsR.BuHhZ0eeNwSo1N8Hzm', 'ADMIN',   '教务管理员', 1, '2026-11-24 08:40:00');

-- 10 门课：1 门 DRAFT（学生不可见）、1 门 CLOSED（已下架）、8 门 PUBLISHED
-- CS101 与 CS102 上课时间重叠，用于验证"同一学生不能选时间冲突的课"
INSERT IGNORE INTO course (id, code, name, teacher_id, credit, capacity, enrolled, status, semester, day_of_week, start_time, end_time, location) VALUES
(1,  'CS101', '数据结构',     11, 4.0, 60, 3, 'PUBLISHED', '2026-2027-1', 1, '08:00:00', '09:40:00', '教学楼 A301'),
(2,  'CS102', '操作系统',     11, 3.5, 50, 0, 'PUBLISHED', '2026-2027-1', 1, '09:00:00', '10:40:00', '教学楼 A302'),
(3,  'CS103', '计算机网络',   11, 3.0, 50, 1, 'PUBLISHED', '2026-2027-1', 3, '14:00:00', '15:40:00', '教学楼 A303'),
(4,  'CS104', '数据库原理',   11, 3.0, 45, 1, 'PUBLISHED', '2026-2027-1', 4, '08:00:00', '09:40:00', '实验楼 B201'),
(5,  'MA101', '高等数学',     9,  5.0, 80, 1, 'PUBLISHED', '2026-2027-1', 1, '10:00:00', '11:40:00', '教学楼 C101'),
(6,  'MA102', '线性代数',     9,  3.0, 70, 1, 'PUBLISHED', '2026-2027-1', 2, '08:00:00', '09:40:00', '教学楼 C102'),
(7,  'MA103', '概率论与数理统计', 9, 3.0, 60, 0, 'DRAFT', '2026-2027-1', 3, '10:00:00', '11:40:00', '教学楼 C103'),
(8,  'EN101', '大学英语',     10, 4.0, 55, 1, 'PUBLISHED', '2026-2027-1', 1, '14:00:00', '15:40:00', '外语楼 D201'),
(9,  'EN102', '英语写作',     10, 2.0, 30, 1, 'PUBLISHED', '2026-2027-1', 4, '10:00:00', '11:40:00', '外语楼 D202'),
(10, 'EN103', '英美文化',     10, 2.0, 40, 0, 'CLOSED',    '2026-2027-1', 5, '14:00:00', '15:40:00', '外语楼 D203');

-- 10 条选课记录，其中 id=10 已退课（DROPPED），不计入 enrolled
INSERT IGNORE INTO enrollment (id, student_id, course_id, status, created_at, dropped_at) VALUES
(1,  1, 1, 'SELECTED', '2026-12-01 09:00:00', NULL),
(2,  1, 8, 'SELECTED', '2026-12-01 09:01:00', NULL),
(3,  2, 1, 'SELECTED', '2026-12-01 09:02:00', NULL),
(4,  2, 5, 'SELECTED', '2026-12-01 09:03:00', NULL),
(5,  3, 3, 'SELECTED', '2026-12-01 09:04:00', NULL),
(6,  4, 4, 'SELECTED', '2026-12-01 09:05:00', NULL),
(7,  4, 9, 'SELECTED', '2026-12-01 09:06:00', NULL),
(8,  5, 6, 'SELECTED', '2026-12-01 09:07:00', NULL),
(9,  6, 1, 'SELECTED', '2026-12-01 09:08:00', NULL),
(10, 7, 8, 'DROPPED',  '2026-12-01 09:09:00', '2026-12-01 10:00:00');

INSERT IGNORE INTO system_config (config_key, config_value, description) VALUES
('current_semester', '2026-2027-1', '当前选课学期'),
('selection_open',   '2026-12-01 00:00:00', '选课开放时间'),
('selection_close',  '2026-12-31 23:59:59', '选课截止时间'),
('max_credits',      '25', '单个学生本学期最多可选学分');
