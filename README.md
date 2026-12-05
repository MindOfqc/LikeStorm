# LikeStorm

LikeStorm 是一个以博客点赞为核心的全栈社区示例，包含内容浏览、QQ 邮箱账号、实时对话和管理员统计。

## 界面预览

<p align="center">
  <img src="readme-assets/home-full-2026-12-01.jpg" alt="LikeStorm 当前首页完整页面" width="100%" />
</p>
<p align="center"><sub>首页完整页面：主视觉、社区概览、文章广场、热门排行与页脚。</sub></p>
<p align="center"><sub>文章与排行由后端提供；本地若显示“文章加载失败”，请先启动后端并确认 MySQL 可连接。</sub></p>

<details>
  <summary>查看登录页面</summary>
  <p align="center">
    <img src="readme-assets/login-full-2026-12-01.jpg" alt="LikeStorm 当前登录页面完整截图" width="100%" />
  </p>
</details>

## 功能

- **博客发现与点赞：**浏览博客列表和详情，按发布时间或点赞热度查看内容；登录后可点赞或取消点赞。
- **QQ 邮箱账号：**通过邮箱验证码注册，并使用邮箱和密码登录。点击登录后触发图形滑块验证；发送注册验证码前也需完成验证。
- **实时对话室：**登录用户通过 WebSocket 交流和反馈问题；新消息写入 MySQL，并广播给仍有效的登录会话。
- **个人资料：**登录后可修改昵称、个人签名并上传头像；头像会在浏览器中裁切压缩，保存后同步到导航和对话室。
- **管理员面板：**查看用户数、累计与当日登录、独立 IP、对话消息，以及近 14 天登录和对话趋势、登录地点分布和最近 100 条登录记录。公网 IP 地点由 ipwho.is 粗略查询；本机和内网地址会标记网络类型。只有在可信反向代理会覆盖转发头时，才设置 `LIKESTORM_FORWARD_HEADERS_STRATEGY=framework`；默认不信任转发头。

## 技术栈与职责

| 部分 | 技术 | 在 LikeStorm 中负责什么 |
| --- | --- | --- |
| 前端 | Vue 3、Pinia、Vue Router、Vite 6 | Vue 组件构成发现、登录、对话室和管理页面；Pinia 保存前端用户状态；Vue Router 管理页面切换；Vite 提供开发服务并代理 API 与 WebSocket。 |
| 应用服务 | Java 21、Spring Boot 3.4.3 | 提供以 `/api` 开头的 HTTP 接口和 `/api/ws/chat` 实时连接，处理账号、登录、博客、点赞、对话与管理员权限。 |
| 数据访问 | MySQL、MyBatis-Plus | 保存用户、博客、点赞、登录记录和聊天消息等需要长期保留的数据；MyBatis-Plus 承担 Java 对象与数据库操作的映射。 |
| 会话与即时状态 | Redis、Spring Session | 保存登录会话和需要快速读写的状态；点赞服务通过 Lua 脚本原子维护用户点赞状态，并使用 Redis 做认证请求限流。 |
| 异步消息 | Apache Pulsar | 接收点赞事件，让用户请求和点赞记录、博客计数的批量落库解耦；消费者按批次更新 MySQL。 |
| 外部服务 | QQ 邮箱 SMTP、ipwho.is | QQ 邮箱发送注册验证码；ipwho.is 根据公网 IP 查询粗略地点，用于管理员查看登录记录。 |

## 架构与请求链路

LikeStorm 是单体 Spring Boot 应用配合 Vue 单页前端。HTTP 接口、WebSocket、数据访问和后台消息消费者都由后端项目提供；MySQL 保存业务记录，Redis 管理会话及高频状态，Pulsar 专门传递点赞事件。

```mermaid
flowchart LR
    Browser["浏览器<br/>Vue 3 · Pinia · Vue Router"]
    App["Spring Boot 3.4.3<br/>REST API · WebSocket · 权限校验"]
    Session[("Redis<br/>登录会话 · 原子点赞状态 · 限流")]
    DB[("MySQL<br/>用户 · 博客 · 点赞 · 登录 · 聊天")]
    Queue["Apache Pulsar<br/>点赞事件"]
    Consumer["点赞批量消费者"]
    Mail["QQ 邮箱 SMTP"]
    Geo["ipwho.is"]

    Browser -->|HTTP /api| App
    Browser <-->|WebSocket /api/ws/chat| App
    App <--> Session
    App -->|账号、博客、聊天、登录记录| DB
    App -->|发布点赞事件| Queue
    Queue --> Consumer
    Consumer -->|事务批量写入点赞与计数| DB
    App -->|发送注册验证码| Mail
    App -->|公网 IP 地点查询| Geo
```

### 点赞如何保存

用户登录后发起点赞，后端先校验会话，再通过 Redis Lua 脚本原子更新点赞状态，避免重复点击造成状态错乱。点赞事件随后异步发送到 Pulsar；消费者批量写入 MySQL 的点赞记录并更新博客计数。消息发送失败时，服务会回滚 Redis 中本次状态。要运行这条完整链路，需要 MySQL、Redis 和 Pulsar 均可用。

### 登录、对话与管理数据

注册验证码由 QQ 邮箱 SMTP 发送，登录使用邮箱和密码；用户点击登录后才会触发滑块验证。Spring Session 将登录会话保存在 Redis，供 HTTP 接口和 WebSocket 握手共享。对话室只接受已登录会话，新消息写入 MySQL 后再发送给当前有效的连接。管理员接口按权限返回统计数据和登录记录；公网 IP 地点是第三方查询结果，通常只能定位到国家、省市或城市，不能定位街道。部署在反向代理后，需要由可信代理覆盖客户端传入的转发头，并设置 `LIKESTORM_FORWARD_HEADERS_STRATEGY=framework`。

## 仓库结构

| 目录 | 内容 |
| --- | --- |
| `likestorm-front/` | Vue 3 单页前端、路由、状态管理和页面样式。 |
| `src/main/java/` | Spring Boot 控制器、业务服务、WebSocket、Pulsar 消费者和定时任务。 |
| `src/main/resources/mapper/` | MyBatis-Plus 使用的 SQL 映射文件及运行配置。 |
| `sql/` | 建表、旧库迁移和首页演示数据脚本。 |
| `readme-assets/` | README 引用的完整页面截图；本地临时截图目录 `screenshots/` 不纳入版本控制。 |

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

初始化表结构后，可向当前配置的 LikeStorm 数据库导入首页演示内容：

```powershell
Get-Content -Raw sql/seed_demo_data.sql | mysql -h 127.0.0.1 -u root -p likestorm_dev
```

将 `likestorm_dev` 替换为 `application-local.yml` 中实际配置的数据库名。该脚本可重复执行，会补充 5 篇示例文章、热门榜点赞记录和标记为 `likestorm-demo-*` 的演示账号；演示账号没有邮箱和密码，不能用于登录。已有业务记录不会被删除。

旧数据库启用个人资料字段时，在项目数据库中运行一次迁移：

```powershell
Get-Content -Raw sql/profile_migration.sql | mysql -h 127.0.0.1 -u root -p likestorm_dev
```

将数据库名替换为当前配置值。新建数据库已在 `sql/create_table.sql` 中包含这些字段。

## API 速览

后端 HTTP 路径统一以 `/api` 开头。

| 功能 | 主要接口 |
| --- | --- |
| 注册与验证 | `GET/POST /api/user/captcha`、`POST /api/user/send-code`、`POST /api/user/register` |
| 登录与会话 | `POST /api/user/login`、`POST /api/user/logout`、`GET /api/user/get/login` |
| 个人资料 | `PUT /api/user/profile`，需要登录会话 |
| 博客 | `GET /api/blog/list`、`GET /api/blog/get?blogId={id}` |
| 点赞 | `POST /api/thumb/do`、`POST /api/thumb/undo` |
| 管理员 | `GET /api/admin/overview`，仅管理员可访问 |
| 对话室 | WebSocket `/api/ws/chat`，需要登录会话 |

## 构建

后端打包（不运行测试）：

```powershell
.\mvnw.cmd -DskipTests package
```

前端构建（在 `likestorm-front` 目录运行）：

```powershell
npm run build
```

## 项目文件

- [本地配置模板](src/main/resources/application-local.example.yml)
- [数据库建表脚本](sql/create_table.sql)
- [旧数据库迁移脚本](sql/account_migration.sql)
- [个人资料字段迁移脚本](sql/profile_migration.sql)
- [首页演示数据脚本](sql/seed_demo_data.sql)
