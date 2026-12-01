# LikeStorm

LikeStorm 是一个以博客点赞为核心的全栈社区示例，包含内容浏览、QQ 邮箱账号、实时对话和管理员统计。

## 界面预览

<p align="center">
  <img src="screenshots/home.jpg" alt="LikeStorm 首页首屏" width="100%" />
</p>
<p align="center"><sub>首页首屏：内容发现、热门排行和对话室入口。</sub></p>

<details>
  <summary>查看登录页面</summary>
  <p align="center">
    <img src="screenshots/login.jpg" alt="QQ 邮箱和密码登录页面" width="100%" />
  </p>
</details>

## 功能

- **博客发现与点赞：**浏览博客列表和详情，按发布时间或点赞热度查看内容；登录后可点赞或取消点赞。
- **QQ 邮箱账号：**通过邮箱验证码注册，并使用邮箱和密码登录。点击登录后触发图形滑块验证；发送注册验证码前也需完成验证。
- **实时对话室：**登录用户通过 WebSocket 交流和反馈问题；新消息写入 MySQL，并广播给仍有效的登录会话。
- **管理员面板：**查看用户、登录和对话统计，以及近期登录 IP、地点和时间。公网 IP 地点由 ipwho.is 粗略查询；反向代理部署时应确认真实客户端 IP 已正确透传。管理员头像带有专属装饰和标识。
- **手绘图标：**导航和功能入口使用彩色 SVG 图标，与页面插画保持一致的视觉风格。

## 技术栈

- 后端：Java 21、Spring Boot 3.4.3、MyBatis-Plus
- 前端：Vue 3、Pinia、Vue Router、Vite 6
- 服务：MySQL、Redis、Apache Pulsar

## 架构

点赞操作先由 Redis Lua 脚本原子更新状态，再发送事件到 Pulsar；消费者批量更新 MySQL 中的博客计数和点赞记录。
完整演示点赞持久化链路时，需要同时运行 MySQL、Redis 和 Pulsar。

```mermaid
flowchart LR
    Web["Vue 3 前端"] -->|REST / WebSocket| API["Spring Boot"]
    API -->|账号、博客、登录记录、聊天消息| DB[("MySQL")]
    API -->|原子点赞状态与限流| Redis[("Redis")]
    API -->|点赞事件| Pulsar["Apache Pulsar"]
    Pulsar -->|批量消费| DB
```

## 快速开始

### 环境要求

- JDK 21
- Node.js 18 或更高版本
- MySQL、Redis、Apache Pulsar
- 如需注册邮箱账号，准备 QQ 邮箱 SMTP 授权码

### 1. 初始化数据库

在项目根目录运行：

```powershell
Get-Content -Raw sql/create_table.sql | mysql -h 127.0.0.1 -u root -p
```

该脚本会创建 `thumb_db` 和所需数据表。已有数据库升级时，先备份，再对 `thumb_db` 执行一次迁移：

```powershell
Get-Content -Raw sql/account_migration.sql | mysql -h 127.0.0.1 -u root -p thumb_db
```

迁移会保留现有用户和博客记录；原有用户需要重新注册邮箱账号。

### 2. 配置服务

复制本地配置模板：

```powershell
Copy-Item src/main/resources/application-local.example.yml src/main/resources/application-local.yml
```

根据本机服务修改 `application-local.yml`，或设置下表中的环境变量。默认连接信息如下：

| 服务 | 默认值 | 主要配置 |
| --- | --- | --- |
| MySQL | `127.0.0.1:3306/thumb_db`，用户 `root` | `LIKESTORM_DB_URL`、`LIKESTORM_DB_USER`、`LIKESTORM_DB_PASSWORD` |
| Redis | `127.0.0.1:6379`，数据库 15 | `LIKESTORM_REDIS_HOST`、`LIKESTORM_REDIS_PORT`、`LIKESTORM_REDIS_DATABASE`、`LIKESTORM_REDIS_PASSWORD` |
| Pulsar | `pulsar://127.0.0.1:6650` | `LIKESTORM_PULSAR_SERVICE_URL` |
| QQ 邮件 | `smtp.qq.com:465` | `LIKESTORM_MAIL_USER`、`LIKESTORM_MAIL_PASSWORD` |

`LIKESTORM_MAIL_USER` 填写发件 QQ 邮箱，`LIKESTORM_MAIL_PASSWORD` 填写 SMTP 授权码。不要把邮箱授权码、数据库密码或管理员密码提交到 Git。

可选地设置 `LIKESTORM_ADMIN_EMAIL` 和 `LIKESTORM_ADMIN_PASSWORD`，在首次启动时创建管理员。若该邮箱已存在，程序不会修改其角色或密码。

### 3. 启动后端

在项目根目录运行：

```powershell
.\mvnw.cmd spring-boot:run
```

后端默认地址为 `http://localhost:9199`。

### 4. 启动前端

在另一个终端运行：

```powershell
cd likestorm-front
npm ci
npm run dev
```

打开 Vite 显示的本地地址，默认是 `http://localhost:5173`。开发服务器会将 `/api` 和 WebSocket 请求转发到后端。

<details>
  <summary>可选：插入一篇本地演示博客</summary>

点赞演示需要至少一篇博客。下列 SQL 会创建一个博客作者和一篇演示内容；要执行点赞操作，请另外注册并登录邮箱账号。

```sql
INSERT INTO `user` (`username`) VALUES ('demo-user');
SET @demo_user_id = LAST_INSERT_ID();

INSERT INTO `blog` (`userId`, `title`, `content`, `thumbCount`)
VALUES (@demo_user_id, 'LikeStorm 本地演示', '用于体验博客浏览、点赞和取消点赞。', 0);
```
</details>

## API 速览

后端 HTTP 路径统一以 `/api` 开头。

| 功能 | 主要接口 |
| --- | --- |
| 注册与验证 | `GET/POST /api/user/captcha`、`POST /api/user/send-code`、`POST /api/user/register` |
| 登录与会话 | `POST /api/user/login`、`POST /api/user/logout`、`GET /api/user/get/login` |
| 博客 | `GET /api/blog/list`、`GET /api/blog/get?blogId={id}` |
| 点赞 | `POST /api/thumb/do`、`POST /api/thumb/undo` |
| 管理员 | `GET /api/admin/overview`，仅管理员可访问 |
| 对话室 | WebSocket `/api/ws/chat`，需要登录会话 |

## 构建与测试

后端打包（不运行测试）：

```powershell
.\mvnw.cmd -DskipTests package
```

前端构建（在 `likestorm-front` 目录运行）：

```powershell
npm run build
```

后端集成测试需要隔离的 MySQL、Redis 和 Pulsar 环境；现有 `addUser` 测试会写入 50,000 条用户记录。运行前请阅读 [TESTING.md](TESTING.md)。

## 项目文件

- [本地配置模板](src/main/resources/application-local.example.yml)
- [数据库建表脚本](sql/create_table.sql)
- [旧数据库迁移脚本](sql/account_migration.sql)
- [测试说明](TESTING.md)
