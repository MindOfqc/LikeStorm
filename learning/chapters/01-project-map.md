# 第 1 章：项目地图与启动入口

## 本章目标

看懂项目由哪些模块组成，并能从 Spring Boot 和 Vue 的入口找到应用启动顺序。

## 1. 项目在做什么

LikeStorm 是一个博客发现与点赞社区。前端展示博客列表、热门排行、博客详情、登录页、对话室和管理面板。后端提供用户、博客、点赞、管理统计和 WebSocket 服务。

当前代码没有博客发布或编辑 API。博客内容由 MySQL 中已有数据提供，因此“博客社区”指浏览与互动流程，不代表完整的内容管理系统。

## 2. 技术栈各自负责什么

| 技术 | 在本项目中的职责 |
| --- | --- |
| Java 21、Spring Boot 3.4.3 | 后端应用、HTTP API、任务调度和依赖注入 |
| MyBatis-Plus 3.5.10.1 | 实体 CRUD、条件查询和批量保存 |
| MySQL | 用户、博客、点赞、登录事件和聊天消息的持久化 |
| Redis | Session、验证码/频率限制和实时点赞状态 |
| Apache Pulsar | 缓冲点赞事件，使请求处理和数据库批量写入分开 |
| Vue 3、Vue Router、Pinia | 页面、路由和跨组件状态 |
| Vite、Axios | 前端开发服务器和 HTTP 请求封装 |

## 3. 根目录和代码分层

| 路径 | 内容 |
| --- | --- |
| `likestorm-front/src/views/` | Home、Login、BlogDetail、Chat、Admin 页面 |
| `likestorm-front/src/components/` | 博客卡片、点赞按钮、导航和通用状态组件 |
| `likestorm-front/src/stores/` | 用户、博客、点赞三个 Pinia Store |
| `likestorm-front/src/api/` | Axios 通用请求和业务 API 地址 |
| `src/main/java/.../controller/` | HTTP 接口入口和参数接收 |
| `src/main/java/.../service/` | 业务规则和存储协调 |
| `src/main/java/.../mapper/` | MyBatis-Plus Mapper 接口 |
| `src/main/java/.../listener/` | Pulsar 事件监听与批量消费 |
| `src/main/java/.../job/` | 对账和时间片同步任务 |
| `src/main/resources/` | Spring 配置和 MyBatis XML |
| `sql/` | 新数据库建表和既有数据库迁移脚本 |

## 4. 后端从哪里启动

`ThumbBackendApplication.main` 调用 `SpringApplication.run`。类上的三个注解决定启动范围：

- `@SpringBootApplication`：扫描本包及子包的 Controller、Service、配置类。
- `@MapperScan("com.qc.likestorm.mapper")`：把 Mapper 接口注册为 Spring Bean。
- `@EnableScheduling`：启用带有 `@Scheduled` 的任务。

Controller 接收请求，Service 决定业务步骤，Mapper 或 `JdbcTemplate` 访问 MySQL。点赞主链路另外使用 `RedisTemplate` 和 `PulsarTemplate`。

## 5. 前端从哪里启动

`likestorm-front/src/main.js` 创建 Vue 应用，加载 Pinia、Vue Router 和全局样式，最后挂载到 `index.html` 的 `#app`。路由使用懒加载，因此进入 `/chat` 时才加载 Chat 页面模块。

## 6. 请求路径拼接

后端监听 `9199` 端口，并把 Spring MVC Servlet 路径设置为 `/api`。`BlogController` 自己的路径是 `/blog`，因此组合后是 `/api/blog`。前端 Axios 的 `baseURL` 也是 `/api`；开发时 Vite 把 `/api` 转发到 `http://127.0.0.1:9199`。

```mermaid
flowchart LR
    B[浏览器 :5173] -->|/api 请求| V[Vite Proxy]
    V -->|转发| S[Spring Boot :9199]
    S --> C[Controller]
    C --> L[Service]
    L --> DB[(MySQL / Redis / Pulsar)]
```

## 7. 从启动类读出后端骨架

入口类的重点不是 main 里写了多少业务，而是启动时把哪些能力交给 Spring：

```java
@SpringBootApplication
@EnableScheduling
@MapperScan("com.qc.likestorm.mapper")
public class ThumbBackendApplication {
    public static void main(String[] args) {
        SpringApplication.run(ThumbBackendApplication.class, args);
    }
}
```

- SpringApplication.run 创建 Spring 容器并启动内嵌 Web 服务器。
- @SpringBootApplication 让 Spring 从应用包开始扫描 Controller、Service、配置和组件。
- @MapperScan 把 mapper 包中的接口注册成可注入对象，否则 BlogMapper 等接口不能直接使用。
- @EnableScheduling 允许 @Scheduled 方法被定时触发；本项目的每日点赞对账依赖它。

启动后大致经历「读配置 → 建 Spring 容器 → 建数据库/Redis/Pulsar 客户端 → 注册路由与任务 → 监听 9199 端口」。外部服务连接失败时，应用可能在启动阶段报错；因此排查页面接口前，先确认后端和依赖服务都起来了。

## 8. 一次 HTTP 请求如何分层

以前端博客列表为例，边界可以按下面方式读：

1. Home.vue 决定什么时候加载、如何显示加载状态。
2. blogStore.fetchBlogs 保存列表数据和加载结果，避免多个组件重复发请求。
3. blogApi.getList 只声明业务路径 /blog/list。
4. request.js 统一补上 /api、Cookie、超时和错误处理。
5. BlogController.list 接住 HTTP 请求，调用 BlogService。
6. BlogServiceImpl 把数据库 Blog 转成页面需要的 BlogVO。
7. MyBatis-Plus Mapper 执行数据库查询。

这样的分层让页面不需要知道 SQL，Controller 也不需要知道页面如何排序。读新功能时，可以从页面事件往后追，也可以从 Controller 的映射注解往前找调用者。

## 重点源码

- 后端入口：[src/main/java/com/qc/likestorm/ThumbBackendApplication.java](../../src/main/java/com/qc/likestorm/ThumbBackendApplication.java)
- 默认配置：[src/main/resources/application.yml](../../src/main/resources/application.yml)
- 前端入口：[likestorm-front/src/main.js](../../likestorm-front/src/main.js)
- 前端路由：[likestorm-front/src/router/index.js](../../likestorm-front/src/router/index.js)
- 开发代理：[likestorm-front/vite.config.js](../../likestorm-front/vite.config.js)

## 自查

- `/api` 是前端代理路径还是博客 Controller 自己声明的路径？两者分别在哪里配置？
- 哪个注解会让每日对账方法成为定时任务？


## 自查参考

- **答：** 前端 Axios 的 baseURL 和后端 application.yml 分别配置 /api；BlogController 在 /blog 下声明 /list，所以最后拼成 /api/blog/list。`n- **答：** @EnableScheduling 开启带 @Scheduled 的定时任务。


---

[目录](../README.md) | [第 2 章：前端页面和状态流](02-frontend.md) →