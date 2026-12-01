# LikeStorm

LikeStorm 是一个全栈点赞系统示例，用来展示 Redis 原子点赞状态、Pulsar 异步消息和 MySQL 批量持久化之间的协作。

项目使用 Spring Boot 3.4、Java 21、MyBatis-Plus、MySQL、Redis、Apache Pulsar，以及 Vue 3、Pinia 和 Vite。

## 界面预览

![LikeStorm 登录页面](screenshots/login.jpg)

截图来自项目实际运行的 Vue 登录页。截图时后端服务未连通，因此它证明前端页面可以渲染，不代表登录和点赞 API 已完成端到端验证。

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
- 前端提供博客列表、博客详情、QQ 邮箱注册、账号密码登录、点赞、对话室和管理员面板。
- 登录地点通过 ipwho.is 查询公网 IP，内网与本机地址单独标记，查询失败显示“未知”。反向代理部署时需正确配置可信代理，否则记录的是代理地址。

默认点赞链路需要 MySQL、Redis 和 Pulsar 都可连接。Pulsar 未启动时，前端页面仍可加载，异步点赞持久化无法完整演示。

## 本地运行

### 环境要求

- JDK 21
- Node.js 18 或更新版本
- MySQL、Redis、Apache Pulsar

默认连接地址为 MySQL `127.0.0.1:3306`、Redis `127.0.0.1:6379` 和 Pulsar `pulsar://127.0.0.1:6650`。需要远程服务时，修改本地配置中的地址。

QQ 邮件使用 SMTP 授权码。通过环境变量 `LIKESTORM_MAIL_USER` 和 `LIKESTORM_MAIL_PASSWORD` 设置发件账号与授权码。密码不应提交到版本库。

首次部署可通过 `LIKESTORM_ADMIN_EMAIL` 和 `LIKESTORM_ADMIN_PASSWORD` 初始化管理员。已存在的邮箱不会被覆盖或自动提升权限。滑块验证用于基础交互校验，生产部署应结合更完善的风控措施。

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

编辑 `src/main/resources/application-local.yml`，填入本机 MySQL 用户名和密码，并确认 Redis 与 Pulsar 地址。该本地配置已加入 `.gitignore`。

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
