SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS booking DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE booking;

-- 训练/开发环境专用：每次执行都会清空重建，不要在生产库上跑
-- 后两行清理预约系统遗留表，可在下个版本移除
DROP TABLE IF EXISTS enrollment;
DROP TABLE IF EXISTS course;
DROP TABLE IF EXISTS system_config;
DROP TABLE IF EXISTS user;
DROP TABLE IF EXISTS reservation;
DROP TABLE IF EXISTS resource;
DRop TABLE IF EXISTS operation_log;

CREATE TABLE user
(
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    username   VARCHAR(50)  NOT NULL UNIQUE COMMENT '登录名',
    password   VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文',
    role       VARCHAR(20)  NOT NULL DEFAULT 'STUDENT' COMMENT 'STUDENT / TEACHER / ADMIN',
    real_name  VARCHAR(50)           DEFAULT NULL COMMENT '真实姓名',
    status     TINYINT      NOT NULL DEFAULT 1 COMMENT '1 正常 0 禁用',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_role (role)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户：学生、教师、管理员共用';

CREATE TABLE course
(
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(30)   NOT NULL COMMENT '课程编号，如 CS101',
    name        VARCHAR(100)  NOT NULL COMMENT '课程名称',
    teacher_id  BIGINT        NOT NULL COMMENT '授课教师 user.id',
    credit      DECIMAL(3, 1) NOT NULL DEFAULT 2.0 COMMENT '学分',
    capacity    INT           NOT NULL DEFAULT 30 COMMENT '容量上限',
    enrolled    INT           NOT NULL DEFAULT 0 COMMENT '已选人数，由条件更新维护',
    status      VARCHAR(20)   NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT 草稿 / PUBLISHED 已发布 / CLOSED 已下架',
    semester    VARCHAR(20)   NOT NULL COMMENT '学期，如 2026-2027-1',
    day_of_week TINYINT       NOT NULL COMMENT '1-7 表示周一到周日',
    start_time  TIME          NOT NULL,
    end_time    TIME          NOT NULL,
    location    VARCHAR(100)           DEFAULT NULL,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_code_semester (code, semester),
    KEY idx_teacher (teacher_id),
    KEY idx_status (status),
    -- 兜底防线：即使应用层 SQL 写错，数据库也不允许超额或负数
    CONSTRAINT chk_enrolled CHECK (enrolled >= 0 AND enrolled <= capacity)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='课程，enrolled 与 capacity 决定剩余名额';

CREATE TABLE enrollment
(
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    student_id BIGINT      NOT NULL COMMENT '学生 user.id',
    course_id  BIGINT      NOT NULL COMMENT '课程 course.id',
    status     VARCHAR(20) NOT NULL DEFAULT 'SELECTED' COMMENT 'SELECTED 已选 / DROPPED 已退',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    dropped_at DATETIME             DEFAULT NULL,
    -- 一个学生对一门课只有一行记录：防重复选课；退课是改状态，重选是改回来，不新增行
    UNIQUE KEY uk_enroll (student_id, course_id),
    KEY idx_course (course_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='选课记录，退课不物理删除以保留历史';

CREATE TABLE system_config
(
    config_key   VARCHAR(50) PRIMARY KEY,
    config_value VARCHAR(200) NOT NULL,
    description  VARCHAR(200)          DEFAULT NULL,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='系统配置，如选课时间窗';

CREATE TABLE operation_log
(
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id    BIGINT                DEFAULT NULL,
    username   VARCHAR(50)           DEFAULT NULL,
    action     VARCHAR(100) NOT NULL COMMENT '注解上写的动作',
    method     VARCHAR(200) NOT NULL COMMENT '类名.方法名',
    detail     VARCHAR(500)          DEFAULT NULL COMMENT '关键参数，脱敏后',
    success    TINYINT      NOT NULL DEFAULT 1,
    cost_ms    INT          NOT NULL DEFAULT 0,
    trace_id   VARCHAR(50)           DEFAULT NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_user (user_id),
    KEY idx_created (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4;