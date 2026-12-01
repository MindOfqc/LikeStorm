# 第 2 章：前端页面和状态流

## 本章目标

沿着页面、组件、Store 和 API 文件追踪一次博客列表或点赞操作。

![LikeStorm 首页界面](../../readme-assets/home-full-2026-12-01.jpg)

> 截图中的“文章加载失败”是接口不可用时的兜底画面，不是正常列表样式；重试按钮会重新调用列表 Store。

## 1. 前端启动与路由

`src/main.js` 安装 Pinia 和 Vue Router。`src/router/index.js` 声明这些页面：

| 路径 | 页面 | 用途 |
| --- | --- | --- |
| `/` | `Home.vue` | 博客发现、最新排序和热门排行 |
| `/blog/:id` | `BlogDetail.vue` | 文章详情 |
| `/login` | `Login.vue` | 登录和注册 |
| `/chat` | `Chat.vue` | WebSocket 对话 |
| `/admin` | `Admin.vue` | 管理统计 |
| 其他路径 | `NotFound.vue` | 未知页面 |

路由守卫目前只设置浏览器标题。它没有阻止未登录用户打开 `/chat` 或 `/admin`；页面会显示登录提示或由后端接口拒绝请求。真正的权限检查必须由后端完成。

## 2. 页面怎样拿到博客

Home 页面挂载后先尝试恢复登录状态，然后调用 `blogStore.fetchBlogs()`。Store 通过 `blogApi.getList()` 请求后端；成功后把返回的 `BlogVO` 数组保存在 `blogs` 中，供文章卡片和热门排行共同使用。

```mermaid
flowchart LR
    H[Home.vue onMounted] --> U[restoreLogin]
    U --> B[blogStore.fetchBlogs]
    B --> A[blogApi.getList]
    A --> R[Axios request.js]
    R --> API[GET /api/blog/list]
    API --> B
    B --> C[BlogCard 列表和热门排行]
```

Home 在浏览器中复制并排序数组：最新按 `createTime` 排序，热门按 `thumbCount` 排序，再取前 5 篇且点赞数大于 0 的文章作为排行。因此排序不是 BlogController 的数据库查询参数，当前 `/blog/list` 会先返回完整列表。

## 3. 三个 Store 各自保存什么

| Store | 主要状态 | 关键动作 |
| --- | --- | --- |
| `stores/user.js` | `currentUser`、`isLoggedIn` | 登录、获取当前会话用户、退出 |
| `stores/blog.js` | 博客列表、详情缓存、加载和失败状态 | 获取列表/详情、同步本地点赞数量 |
| `stores/thumb.js` | 本地已点赞 ID 集合、点赞请求忙碌状态 | 点赞、取消点赞、设置点赞状态 |

`blogStore.fetchBlogs` 会避免重复并发请求；已有列表且未要求刷新时直接复用。详情先查 `blogDetails` 缓存，找不到才请求后端。失败状态由页面展示重试按钮。

## 4. Axios 请求封装

`api/request.js` 创建一个共享 Axios 实例：

- `baseURL` 为 `/api`，超时为 10 秒，并设置 `withCredentials: true`，让浏览器携带 Session Cookie。
- GET 参数和 POST 数据统一转成字符串，避免 Java `Long` ID 在 JavaScript 数字中失去精度。
- 遇到 HTTP 401 时清除前端登录状态并跳转 `/login`。
- `api/services.js` 只负责把业务动作映射到路径，例如 `GET /blog/list`、`POST /thumb/do`。

响应中的业务错误码与 HTTP 状态码不是一回事。请求拦截器只对 HTTP 401 做统一处理；例如业务返回 `code != 0` 时，页面或 Store 还要自己检查。

## 5. 点赞后的前端状态

`ThumbButton.vue` 将未登录按钮禁用，并在操作期间根据 `thumbStore.isLoading` 禁止重复点击。成功后，`thumbStore` 更新点赞 ID 集合，再调用 `blogStore.updateBlogThumbStatus`，同步列表和详情缓存的 `hasThumb`、`thumbCount`。这是一种请求成功后的本地更新，不是点击前的乐观更新。

## 6. 对照 Store 读一次真实方法

列表 Store 的关键逻辑如下：

```js
if (this.loading || (this.isLoaded && !refresh)) {
  return this.blogs;
}
this.loading = true;
this.listFailed = false;
try {
  const { data } = await blogApi.getList();
  if (data?.code !== 0) {
    this.listFailed = true;
    return this.blogs;
  }
  this.blogs = data.data || [];
  this.isLoaded = true;
  return this.blogs;
} catch (error) {
  this.listFailed = true;
  console.error('获取博客列表失败', error);
  return this.blogs;
} finally {
  this.loading = false;
}
```

这里有两个不同的保护：loading 阻止同一时刻重复请求；isLoaded 让已成功加载的数据可以复用。refresh = true 才允许主动刷新。业务 code 失败和网络异常都会设置 listFailed 并保留当前列表；finally 无论结果如何都会复位 loading，所以错误后重试不会一直卡在加载中。

详情页采用不同策略：先查 blogDetails 缓存，命中就返回；未命中才调用 /blog/get，并把结果按字符串 ID 存入缓存。代码把 ID 转成字符串比较，是因为前端数字无法精确表示所有 Java Long 值。

## 7. 请求封装为什么要统一

request.js 把容易散落在每个 API 中的网络设置集中起来：

```js
const request = axios.create({
  baseURL: '/api',
  timeout: 10000,
  withCredentials: true,
});
```

withCredentials 让浏览器把 Session Cookie 带给后端。baseURL 只加 /api，所以 blogApi.getList() 传入 /blog/list 后最终请求 /api/blog/list。services.js 不负责显示页面，也不做状态缓存；它只把方法名翻译成 HTTP 路径和参数。

统一请求层还把 ID 参数序列化为字符串。这一点对普通小整数看不出来，但对数据库生成的长 ID 很重要：若先把大整数读成 JavaScript Number，低位可能已经被舍入，再转字符串也无法恢复原值。

## 重点源码

- [likestorm-front/src/App.vue](../../likestorm-front/src/App.vue)：全局导航和启动时恢复登录。
- [likestorm-front/src/views/Home.vue](../../likestorm-front/src/views/Home.vue)：文章列表、排序、统计和排行。
- [likestorm-front/src/components/BlogCard.vue](../../likestorm-front/src/components/BlogCard.vue)：单篇卡片。
- [likestorm-front/src/components/ThumbButton.vue](../../likestorm-front/src/components/ThumbButton.vue)：点赞交互。
- [likestorm-front/src/stores/blog.js](../../likestorm-front/src/stores/blog.js)、`user.js`、`thumb.js`：共享状态。
- [likestorm-front/src/api/services.js](../../likestorm-front/src/api/services.js)、`request.js`：业务路径与网络层。

## 自查

- Home 的热门排行是在后端还是浏览器里排序？
- 点赞失败时，为什么前端不会先增加卡片的数量？


## 自查参考

- **答：** 首页在浏览器端按 createTime 和 thumbCount 排序；后端列表接口返回博客列表，不接收排序参数。`n- **答：** Store 等业务 code 为 0 且 data 为 true 后才更新状态，因此失败不会先改计数。


---

[← 第 1 章：项目地图与启动入口](01-project-map.md) | [目录](../README.md) | [第 3 章：用户、博客和数据模型](03-user-and-blog.md) →
