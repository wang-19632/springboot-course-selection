# 校园选课系统

基于 **Spring Boot 3 + MyBatis-Plus + MySQL + Redis** 的教务选课系统，内置学生 / 教师 / 管理员三角色 Web 前端（随应用一起打包，无需单独构建）。

项目重点不在功能数量，而在把**并发选课下的名额一致性与防重**压在数据库层解决：条件更新扣名额、唯一索引防重复、状态守卫条件更新驱动退课 / 重选，并用真实 MySQL 并发集成测试验证。

> 个人项目（Demo）。单模块分层架构，不引入微服务、消息队列与分布式锁。

---

## 功能特性

**认证与会话**
- 注册（自助注册仅学生，BCrypt 加密存储，密码至少 6 位）、登录、刷新令牌、登出
- 双令牌：`access`（30 分钟）+ `refresh`（7 天），以 `tokenType` 隔离用途，`refresh` 不能访问业务接口
- 登出令牌写入 Redis 黑名单（SHA-256 摘要为 key，TTL = 令牌剩余寿命）
- 角色与账号状态实时生效：每个请求以缓存中的库内角色、状态为准，改角色 / 禁用后旧令牌立即受限

**学生**
- 浏览已发布课程（按名称 / 课程号搜索）、查看课程详情
- 选课：校验选课时间窗、课程状态、同一天上课时间段冲突，接口限流 5 次 / 秒
- 退课：记录状态改为 `DROPPED` 并释放名额，不物理删除，允许重新选课
- 我的课表：仅返回 `SELECTED` 记录，按星期、上课时间排序

**教师**
- 创建课程（初始为 `DRAFT`）、修改课程、发布 / 关闭 / 重新发布
- 已发布课程只允许修改上课地点与容量，且容量不得低于已选人数
- 查看本人课程与选课学生名单

**管理员**
- 用户分页查询（按角色、关键字筛选）、修改角色、启用 / 禁用
- 全量课程管理（含非本人课程）、全量选课记录分页（含已退课）
- 操作日志分页（按动作筛选）、查看与修改选课时间窗
- 选课一致性诊断：返回 `course.enrolled` 与 `SELECTED` 记录数不一致的课程

**系统能力**
- 统一响应体 `{ code, message, data }`，统一异常出口按语义映射 HTTP 状态码（400 / 401 / 403 / 404 / 429 / 500）
- TraceId：MDC 日志、响应头 `X-Trace-Id`、操作审计表三处关联
- AOP 操作审计：记录操作人、动作、方法、脱敏并截断的入参、成功与否、耗时
- Caffeine 本地缓存：课程列表、课程详情（按角色隔离）、用户状态

---

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言 / 运行时 | Java 21 |
| 框架 | Spring Boot 3.2.5、Spring MVC、Spring AOP |
| 持久层 | MyBatis-Plus 3.5.5 + MyBatis XML、MySQL 8.4、HikariCP |
| 缓存 / 会话 | Caffeine（本地缓存）、Redis 7（登出令牌黑名单） |
| 安全 | JJWT 0.12.5、BCrypt（spring-security-crypto）、自定义 `@RequireRole` |
| 校验 | Jakarta Bean Validation、`@Valid` |
| 测试 | JUnit 5 + Mockito |
| 构建 / 部署 | Maven、多阶段 Dockerfile、Docker Compose |
| 其他 | Lombok、Guava RateLimiter |

---

## 核心设计

### 1. 并发选课一致性（核心）

**防超卖：条件更新代替「先查再改」**

```sql
UPDATE course
SET enrolled = enrolled + 1
WHERE id = #{courseId}
  AND status = 'PUBLISHED'
  AND capacity > enrolled
```

判断与扣减在同一条 SQL 内完成，由 InnoDB 行锁保证原子性；Service 层以影响行数为 `0` 判定满员并抛业务异常，从根上消除 check-then-act 竞态窗口。

**防重复 + 退课 / 重选状态机**

- `enrollment` 上建立 `UNIQUE(student_id, course_id)`，并发重复选课由唯一索引兜底，`DuplicateKeyException` 在全局异常处理器转成业务提示。
- 退课不删记录，只做状态迁移，并用带状态守卫的条件更新保证「只生效一次」：

```sql
-- 退课：只有当前是 SELECTED 才改成 DROPPED
UPDATE enrollment SET status = 'DROPPED', dropped_at = NOW()
WHERE id = #{id} AND status = 'SELECTED';

-- 重选：只有当前是 DROPPED 才改回 SELECTED
UPDATE enrollment SET status = 'SELECTED', dropped_at = NULL
WHERE id = #{id} AND status = 'DROPPED';
```

影响行数为 `0` 即说明并发下已被其他请求处理，本请求抛异常回滚，连带回滚刚扣减 / 恢复的名额，避免名额双扣或双还。

**事务边界**

`@Transactional` 放在 Service 层 public 方法上，扣名额与写 / 改选课记录位于同一事务，任一步失败整体回滚。

**时间冲突校验**

在 SQL 层用时间段重叠判定（`existing.start_time < new.end_time AND existing.end_time > new.start_time`，且 `day_of_week` 相同、`status = 'SELECTED'`），不把整张课表拉进内存。

**名额不缓存**

只缓存课程列表（60s）、课程详情（10s，缓存键含角色，防止学生命中教师缓存的未发布课程）、用户状态（10s）；剩余名额实时查库，写操作主动失效缓存。名额是强一致数据，缓存快照只会制造幻觉。

**实测**

`EnrollmentConcurrencyIT`（真实 MySQL、独立测试库）覆盖：20 线程并发退课仅 1 次成功、20 线程并发重选仅 1 次成功、20 线程重复选课由唯一索引兜底且名额只扣 1 次，`enrolled` 与记录数严格一致。

### 2. 三层权限隔离

| 层级 | 实现 |
| --- | --- |
| 接口级 | 自定义注解 `@RequireRole`，拦截器按登录角色判定，未授权返回 403 |
| 参数级 | `userId` 只从令牌解析并放入请求属性，接口不接受请求体传入的 `studentId` / `userId` |
| 数据级 | 教师只能操作 `teacher_id` 为本人 id 的课程；学生只能退本人的选课记录 |

课程编辑时归属字段以数据库快照回填，忽略请求体中的 `teacherId`。

### 3. 可观测性

- **统一异常出口**：`GlobalExceptionHandler` 覆盖参数校验、类型不匹配、请求体不可读、唯一键冲突、资源不存在（404）、限流（429）与兜底（500），`code` 与 HTTP 状态码保持一致。
- **TraceId**：`TraceIdInterceptor` 为每个请求生成 16 位 TraceId，写入 MDC、响应头 `X-Trace-Id` 与操作审计表，日志 pattern 直接输出 `[traceId]`。
- **操作审计**：`@OpLog` + 环绕通知记录写操作，过滤 `password` 字段、入参截断 500 字符、审计异常不影响主流程且不吞业务异常（保证事务正常回滚）。

### 4. 缓存与限流

- **缓存**：Caffeine 管理 `courseList`（60s）、`courseDetail`（10s，按 `courseId + role` 隔离）、`userStatus`（10s，改角色 / 禁用时主动清理）。
- **限流**：`@RateLimit` 注解 + Guava `RateLimiter`，按「用户 × 接口」维度独立令牌桶，限流器存 Caffeine 并在 10 分钟不活跃后回收；登录 0.17 次 / 秒（约 10 次 / 分钟），选课 5 次 / 秒。超限返回 429。

---

## 数据模型

| 表 | 说明 | 关键约束 |
| --- | --- | --- |
| `user` | 用户（学生 / 教师 / 管理员） | 用户名唯一，密码 BCrypt |
| `course` | 课程 | `UNIQUE(code, semester)`，`enrolled <= capacity` 由业务保证，`status ∈ {DRAFT, PUBLISHED, CLOSED}` |
| `enrollment` | 选课记录 | `UNIQUE(student_id, course_id)`，`status ∈ {SELECTED, DROPPED}` |
| `system_config` | 系统配置（当前学期、选课时间窗） | key-value |
| `operation_log` | 操作审计 | 含 `trace_id`、`cost_ms`、`success` |

初始数据（`sql/seed-data.sql`）：13 个用户（8 学生 / 3 教师 / 2 管理员）、10 门课程（含 1 门草稿、1 门已关闭）、10 条选课记录（含 1 条已退课）。所有账号密码统一为 `123456`。

课程状态机：

```
DRAFT ──发布──▶ PUBLISHED ──关闭──▶ CLOSED
                     ▲                 │
                     └────重新发布──────┘
```

---

## 接口概览

登录后需在请求头携带 `Authorization: Bearer <accessToken>`。除 `/auth/register`、`/auth/login`、`/auth/refresh`、`/health/**`、`/error` 外均需鉴权。

| 方法 | 路径 | 角色 | 说明 |
| --- | --- | --- | --- |
| POST | `/auth/register` | 公开 | 注册（仅学生）`{username, password}` |
| POST | `/auth/login` | 公开 | 登录，返回 `{accessToken, refreshToken}` |
| POST | `/auth/refresh` | 公开 | 用 refresh 换新 access，`{refreshToken}` |
| GET | `/auth/me` | 登录 | 当前用户 id |
| POST | `/auth/logout` | 登录 | 登出，令牌加入黑名单 |
| GET | `/courses` | 全部角色 | 已发布课程列表，可选 `keyword` |
| GET | `/courses/{id}` | 全部角色 | 课程详情（学生不可见非已发布课程） |
| GET | `/courses/mine` | 教师 / 管理员 | 教师查本人课程，管理员查全部 |
| POST | `/courses` | 教师 / 管理员 | 创建课程（DRAFT） |
| PUT | `/courses/{id}` | 教师（本人）/ 管理员 | 修改课程 |
| PATCH | `/courses/{id}/status` | 教师（本人）/ 管理员 | 状态流转 `{status}` |
| GET | `/courses/{id}/students` | 教师（本人）/ 管理员 | 选课学生名单 |
| POST | `/enrollments/{courseId}` | 学生 | 选课（5 次/秒限流） |
| DELETE | `/enrollments/{courseId}` | 学生 | 退课 |
| GET | `/enrollments/mine` | 学生 | 我的课表（仅 SELECTED） |
| GET | `/admin/users` | 管理员 | 用户分页，可选 `role`、`keyword` |
| PATCH | `/admin/users/{id}/role` | 管理员 | 修改角色 `{role}` |
| PATCH | `/admin/users/{id}/status` | 管理员 | 启用 / 禁用 `{status: 0\|1}` |
| GET | `/admin/enrollments` | 管理员 | 全量选课记录分页 |
| GET | `/admin/logs` | 管理员 | 操作日志分页，可选 `action` |
| GET | `/admin/config` | 管理员 | 全部系统配置 |
| PUT | `/admin/config/selection-window` | 管理员 | 设置选课时间窗 `{open, close}` |
| GET | `/diagnostic/enrolled-consistency` | 管理员 | 名单与名额一致性诊断 |
| GET | `/health` | 公开 | 应用存活 |
| GET | `/health/db` | 公开 | 数据库连通性 |

分页参数统一为 `page`（默认 1）、`size`（默认 10）。  
**响应示例**

```json
{ "code": 0, "message": null, "data": { "accessToken": "...", "refreshToken": "..." } }
```

---

## 快速开始

### 环境要求

- JDK 21、Maven 3.9+
- MySQL 8.4
- Redis 7（用于登出黑名单；Redis 不可用时降级为放行，不阻塞启动与主流程）

### 1. 初始化数据库

```bash
mysql -uroot -p < sql/schema.sql      # 建库建表（每次执行会清空重建，勿在生产库执行）
mysql -uroot -p < sql/seed-data.sql   # 初始数据，可重复执行
```

### 2. 修改配置

默认配置见 `src/main/resources/application.yml`（数据库 `root / 123456`，Redis `localhost:6379`）。可用环境变量覆盖：

```bash
SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/booking?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
SPRING_DATASOURCE_USERNAME=root
SPRING_DATASOURCE_PASSWORD=123456
SPRING_DATA_REDIS_HOST=localhost
```

### 3. 启动

```bash
mvn clean package -DskipTests
java -jar target/booking-0.0.1-SNAPSHOT.jar
```

访问 `http://localhost:8080/` 打开内置前端页面；验证服务：

```bash
curl http://localhost:8080/health        # {"code":0,"data":"ok"}
curl http://localhost:8080/health/db     # {"code":0,"data":1}
```

### 默认账号

| 角色 | 用户名 | 密码 |
| --- | --- | --- |
| 学生 | `student01` ~ `student08` | `123456` |
| 教师 | `teacher01` ~ `teacher03` | `123456` |
| 管理员 | `admin01`、`admin02` | `123456` |

### Docker Compose

```bash
docker compose up -d --build
```

编排包含 `mysql`、`redis`、`app` 三个服务：数据库初始化脚本挂载到 `/docker-entrypoint-initdb.d`，各服务带健康检查，`app` 在 MySQL 与 Redis 就绪后启动，数据通过命名卷持久化。启动后访问 `http://localhost:8080/`。

---

## 测试

```bash
mvn test
```

共 109 个单元 / 接口测试，覆盖业务规则（课程状态机、权限、选课 / 退课、缓存隔离）、拦截器、异常映射与 JWT。

真实 MySQL 并发集成测试使用独立库 `booking_it`（不触碰 `booking`），类名以 `IT` 结尾，默认不随 `mvn test` 执行：

```bash
mvn test -Dtest=EnrollmentConcurrencyIT
```

---

## 目录结构

```
├── src/main/java/com/example/booking
│   ├── annotation       # @RequireRole、@RateLimit、@OpLog
│   ├── aspect           # 限流与操作审计切面
│   ├── common           # Result、PageResult、全局异常与业务异常
│   ├── config           # 缓存、拦截器注册、MyBatis-Plus 配置
│   ├── constant         # 角色枚举
│   ├── controller       # 接口层（含 admin 子包）
│   ├── dto / vo         # 入参与出参模型
│   ├── entity           # 数据库实体
│   ├── interceptor      # TraceId 与鉴权拦截器
│   ├── mapper           # Mapper 接口与 XML（条件更新 SQL）
│   ├── service          # 业务接口与实现
│   └── util             # JWT 工具
├── src/main/resources
│   ├── application.yml
│   ├── com/example/booking/mapper   # MyBatis XML
│   └── static           # 内置三角色前端（原生 ES Module，无构建步骤）
├── src/test/java        # 单元测试与并发集成测试
├── sql                  # schema.sql / seed-data.sql
├── Dockerfile
├── docker-compose.yml
└── pom.xml
```

---

## 设计取舍与已知限制

- **不上分布式方案**：单机 MySQL 条件更新 + 唯一索引已足够支撑本项目的并发目标；缓存与限流为进程内状态，多实例部署时需迁移到 Redis 或引入网关限流。
- **refresh 未做轮换**：当前刷新不使旧 refresh 失效，也未做重放检测。
- **限流维度**：登录限流按客户端 IP（`getRemoteAddr`），部署在反向代理后需配置可信代理头，否则所有请求会共享代理 IP。
- **JWT 密钥与数据库口令**：默认值写在配置文件中，生产使用应通过环境变量注入。
