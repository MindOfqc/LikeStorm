# LikeStorm

LikeStorm 是一个全栈博客发现与点赞社区示例，展示从账号注册、内容互动到实时交流的完整界面与服务端架构。

项目使用 Spring Boot 3.4、Java 21、MyBatis-Plus、MySQL、Redis、Apache Pulsar，以及 Vue 3、Pinia 和 Vite。

## 界面预览

<div align="center">
  <img src="screenshots/home.jpg" alt="LikeStorm 首页：文章发现与手绘插画" width="49%" />
  <img src="screenshots/login.jpg" alt="LikeStorm 登录页：QQ 邮箱与密码登录" width="49%" />
</div>

截图来自当前前端页面，展示首页和登录页的桌面端视觉。博客数据、账号功能和实时对话由后端及其依赖服务提供。

## 功能概览

- **博客发现与点赞：**浏览博客列表和详情，按最新或热度查看内容；登录后可点赞或取消点赞。
- **QQ 邮箱账号：**使用邮箱验证码注册，再用邮箱和密码登录；点击登录后会弹出图形滑块验证，发送注册验证码也需先完成验证。
- **实时对话室：**登录用户可通过 WebSocket 交流并反馈使用问题；消息会保存到 MySQL 并广播给仍然登录的会话。
- **管理员面板：**查看用户和对话统计、登录 IP、地点及时间；管理员账号使用特别头像装饰和标识。
- **手绘多彩图标：**页面导航、内容卡片和功能入口使用与插画风格统一的彩色手绘 SVG 图标。

## 功能与架构

```mermaid
flowchart LR
    Browser[Vue 3 页面] -->|/api| API[Spring Boot API]
    API -->|博客与用户查询| MySQL[(MySQL)]
    API -->|Lua 原子更新| Redis[(Redis)]
    API -->|Redis Lua 成功后异步发送事件| Pulsar[Apache Pulsar]
    Pulsar --> Consumer[批量消费者]
    Consumer -->|事务写入| MySQL
    Reconcile[Redis 与数据库对账任务] --> Redis
    Reconcile --> MySQL
```

- 默认点赞实现通过 Redis Lua 脚本原子维护用户点赞状态，再异步发送点赞事件。
- Pulsar 消费者按批次更新博客计数和点赞记录，并在数据库事务中持久化。
- 对账任务检查 Redis 与数据库状态，处理 Redis 已有状态但数据库缺少记录的情况。
- 项目还保留按时间片同步 Redis 数据的实现，以及 HeavyKeeper 热点识别和 Caffeine 缓存组件，便于对照不同方案。
- 登录地点通过 ipwho.is 查询公网 IP，内网与本机地址单独标记，查询失败显示“未知”。反向代理部署时需正确配置可信代理，否则记录的是代理地址。

默认点赞链路需要 MySQL、Redis 和 Pulsar 都可连接。Pulsar 未启动时，前端页面仍可加载，异步点赞持久化无法完整演示。

## 本地运行

### 环境要求

- JDK 21
- Node.js 18 或更新版本
- MySQL、Redis、Apache Pulsar

默认连接地址为 MySQL `127.0.0.1:3306/thumb_db`、Redis `127.0.0.1:6379`（使用数据库 15）和 Pulsar `pulsar://127.0.0.1:6650`。数据库名与 `sql/create_table.sql` 创建的库一致；Redis 使用独立的 15 号库，便于隔离不同项目的数据。需要远程服务时，修改本地配置或对应的 `LIKESTORM_*` 环境变量。

QQ 邮件使用 SMTP 授权码。本机配置可在 `likestorm.mail.username` 和 `likestorm.mail.password` 中填写，也可用 `LIKESTORM_MAIL_USER` 和 `LIKESTORM_MAIL_PASSWORD` 环境变量覆盖。数据库、Redis 和 Pulsar 可分别用 `LIKESTORM_DB_*`、`LIKESTORM_REDIS_*` 和 `LIKESTORM_PULSAR_*` 环境变量覆盖。密码只保存在本地忽略文件或环境变量中，不要提交到版本库。

首次部署可通过 `LIKESTORM_ADMIN_EMAIL` 和 `LIKESTORM_ADMIN_PASSWORD` 初始化管理员。已存在的邮箱不会被覆盖或自动提升权限。登录和发送邮箱验证码时会按操作弹出滑块验证；这用于基础交互校验，生产部署应结合更完善的风控措施。

### 初始化数据库

```powershell
Get-Content sql/create_table.sql | mysql -h 127.0.0.1 -u root -p
```

已有数据库需先备份，并在对应数据库中执行一次 `sql/account_migration.sql`。原有用户和博客数据会保留，旧用户需要重新注册邮箱账号。

在空库中创建一组演示用户和博客。请在同一个 MySQL 会话中执行，以便读取自动生成的 ID：

```sql
INSERT INTO `user` (`username`) VALUES ('demo-user');
SET @demo_user_id = LAST_INSERT_ID();

INSERT INTO `blog` (`userId`, `title`, `content`, `thumbCount`)
VALUES (@demo_user_id, 'LikeStorm 本地演示', '用来验证博客列表、点赞和取消点赞流程。', 0);

SELECT @demo_user_id AS user_id, LAST_INSERT_ID() AS blog_id;
```

### 配置并启动后端

```powershell
Copy-Item src/main/resources/application-local.example.yml src/main/resources/application-local.yml
```

编辑 `src/main/resources/application-local.yml`，填入本机 MySQL 用户名和密码，确认 Redis 与 Pulsar 地址，并在 `likestorm.mail.username`、`likestorm.mail.password` 中填写 QQ 邮箱和 SMTP 授权码；也可用对应的 `LIKESTORM_*` 环境变量设置。该本地配置已加入 `.gitignore`。

```powershell
.\mvnw.cmd spring-boot:run
```

后端默认监听 `http://localhost:9199`。

### 启动前端

在另一个终端执行：

```powershell
cd likestorm-front
npm ci
npm run dev
```

打开 Vite 输出的地址，通常为 `http://localhost:5173`。开发服务器会将 `/api` 请求转发到后端 `9199` 端口。

### 演示流程

1. 确认数据库中已有演示用户和博客记录，并且 MySQL、Redis、Pulsar 均已启动。
2. 使用 QQ 邮箱注册，然后使用邮箱和密码登录。
3. 在博客卡片或详情页点击点赞，再次点击可取消点赞。
4. 刷新页面，检查点赞状态和博客计数。

## API 摘要

后端 API 前缀为 `/api`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/api/user/captcha` | 获取滑块验证图 |
| `POST` | `/api/user/captcha` | 验证滑块位置 |
| `POST` | `/api/user/send-code` | 发送注册验证码 |
| `POST` | `/api/user/register` | 注册 QQ 邮箱账号 |
| `POST` | `/api/user/login` | 使用邮箱和密码登录 |
| `POST` | `/api/user/logout` | 退出当前会话 |
| `GET` | `/api/admin/overview` | 管理员统计和登录记录 |
| `GET` | `/api/user/get/login` | 获取当前会话用户 |
| `GET` | `/api/blog/list` | 获取博客列表和当前用户的点赞状态 |
| `GET` | `/api/blog/get?blogId={id}` | 获取博客详情 |
| `POST` | `/api/thumb/do` | 点赞，JSON 请求体为 `{"blogId": 123}` |
| `POST` | `/api/thumb/undo` | 取消点赞，JSON 请求体为 `{"blogId": 123}` |

对话室使用需登录会话的 WebSocket 端点 `/api/ws/chat`；普通用户不能访问管理员统计接口。

## 构建与测试

```powershell
# 在项目根目录
.\mvnw.cmd -DskipTests package

# 在 likestorm-front 目录
npm ci
npm run build
```

集成测试会连接配置的服务；其中部分测试会写入 50,000 条用户记录。运行前请先阅读 [TESTING.md](TESTING.md)，并使用可丢弃的开发数据库。

## 相关文档

- [Spring Boot](https://spring.io/projects/spring-boot)
- [Redis 文档](https://redis.io/docs/latest/)
- [Apache Pulsar 架构概览](https://pulsar.apache.org/docs/concepts-architecture-overview/)
