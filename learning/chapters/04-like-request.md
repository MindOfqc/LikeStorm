# 第 4 章：一次点赞请求

## 本章目标

从按钮点击追踪到 Redis Lua，理解当前默认实现怎样避免重复操作、怎样更新页面，以及接口成功的准确含义。

```mermaid
sequenceDiagram
    participant U as 用户
    participant V as ThumbButton
    participant T as ThumbStore
    participant C as ThumbController
    participant S as ThumbServiceMQImpl
    participant R as Redis
    participant P as Pulsar
    U->>V: 点击点赞
    V->>T: doThumb(blogId)
    T->>C: POST /api/thumb/do
    C->>S: 注入名为 thumbService 的实现
    S->>R: 执行 THUMB_SCRIPT_MQ
    R-->>S: 返回 1 或 -1
    S->>P: 异步发送 INCR 事件
    S-->>T: 返回 true
    T->>V: 更新本地 hasThumb 和 count
```

## 1. 为什么 Lua 能防止重复点赞

`ThumbServiceMQImpl.doThumb` 先从 Session 取得 userId，再组成用户点赞 Redis Hash 和 blogId。Lua 脚本在一次 Redis 执行里完成检查与写入：

1. `HEXISTS` 已有 blogId 时返回 `-1`，服务抛出“用户已点赞”。
2. 没有时用 `HSET` 保存 blogId，返回 `1`。
3. Java 把 `1` 和 `-1` 映射成 `LuaStatusEnum.SUCCESS` 与 `FAIL`。

如果把检查和写入拆成两条 Redis 命令，并发请求可能同时读到“未点赞”；Lua 把这两个动作合成一次原子操作。

默认 MQ 脚本的核心代码可以概括为：

```lua
if redis.call("HEXISTS", userThumbKey, blogId) == 1 then
    return -1
end
redis.call("HSET", userThumbKey, blogId, 1)
return 1
```

`ThumbConstant.USER_THUMB_KEY_PREFIX` 的值是 `thumb:`，因此用户 42 的 Redis 键形如 `thumb:42`，Hash 字段是 blogId，字段值表示已点赞。
取消点赞走 `UNTHUMB_SCRIPT_MQ`：不存在时返回失败；存在时 `HDEL` 删除标记。因而重复点赞和重复取消都不会默默改变数据库计数。

## 2. 服务选择为什么重要

`ThumbController` 用 `@Resource` 注入名为 `thumbService` 的字段。`ThumbServiceMQImpl` 的注解正是 `@Service("thumbService")`，因此当前控制器的点赞和博客详情点赞状态查询都会走它。另两个实现 Bean 名称不同，不会被这个字段选中。

控制器路径为 `/thumb/do` 和 `/thumb/undo`；结合 Spring MVC 的 `/api` Servlet 路径，实际 URL 是 `/api/thumb/do` 和 `/api/thumb/undo`。

## 3. 请求成功后前后端分别做什么

服务构造 `ThumbEvent`，内容包括 userId、blogId、`INCR` 或 `DECR`、事件时间，然后调用 `PulsarTemplate.sendAsync("thumb-topic", event)`。方法不等待消费者完成 MySQL 写入，就返回成功。

前端收到业务成功响应后才把 blogId 放入或移出 `thumbedBlogs`，并同步列表和详情缓存里的 `hasThumb` 与 `thumbCount`。页面更新是本地状态更新；它不是数据库已经提交的证明。

发送事件是异步的，所以生产者稍后失败时，浏览器不会收到这次接口调用的同步失败。服务端失败回调会还原 Redis，但前端没有单独的服务端推送回滚通知；刷新或重新查询后才会读到新的后端状态。

## 4. 取消点赞和请求互斥

同一个 Pinia Thumb Store 用 `isLoading` 防止页面重复发出并发点赞请求；按钮也会禁用。这个开关只约束当前浏览器实例。真正跨浏览器、跨服务实例的重复状态判断仍由 Redis Lua 完成。

## 5. 把一次点赞代码连起来读

Controller 中的字段名与 Service Bean 名称是关键连接点：

```java
@Resource
private ThumbService thumbService;

@Service("thumbService")
public class ThumbServiceMQImpl implements ThumbService { ... }
```

字段声明类型是接口 ThumbService，Spring 需要找到对应实现；@Resource 默认先按字段名 thumbService 找 Bean，当前恰好是 MQ 实现。读到多个实现类时，不要只看它们都实现了同一个接口，要回到注入点确认实际使用谁。

登录用户已取得后，点赞方法中的核心代码如下：

```java
Long loginUserId = loginUser.getId();
Long blogId = doThumbRequest.getBlogId();
String userThumbKey = RedisKeyUtil.getUserThumbKey(loginUserId);
long result = redisTemplate.execute(
        RedisLuaScriptConstant.THUMB_SCRIPT_MQ,
        List.of(userThumbKey),
        blogId
);
if (LuaStatusEnum.FAIL.getValue() == result) {
    throw new RuntimeException("用户已点赞");
}
ThumbEvent thumbEvent = ThumbEvent.builder()
        .blogId(blogId).userId(loginUserId)
        .type(ThumbEvent.EventType.INCR)
        .eventTime(LocalDateTime.now()).build();
pulsarTemplate.sendAsync("thumb-topic", thumbEvent).exceptionally(ex -> {
    redisTemplate.opsForHash().delete(userThumbKey, blogId.toString(), true);
    log.error("点赞事件发送失败: userId={}, blogId={}", loginUserId, blogId, ex);
    return null;
});
return true;
```

第一步从 Session 中取得当前用户。result 是 Lua 返回的状态码；重复点赞时脚本返回失败，方法在发送事件前就抛出异常。只有 Redis 状态变更成功，才会创建 INCR 事件并启动异步发送。若发送失败，回调会删除刚才写入的 Redis 标记。

这段回调还有一个值得留意的细节：HashOperations.delete 的参数是可变数量的哈希字段（[Spring Data Redis API](https://docs.spring.io/spring-data/redis/docs/3.4.8/api/org/springframework/data/redis/core/HashOperations.html)）。因此当前传入的 blogId.toString() 和 true 都会被当成待删除字段；true 不是开关参数。点赞 Hash 平时只用 blogId 作字段，这个额外参数看起来是多余的，维护代码时应回到源码核对。

按顺序看每行的责任：Session 确定“谁在操作”；Redis Lua 确认“当前状态能否转换”；事件说明“数据库最终应发生什么”；Pulsar 把写库工作移出 HTTP 请求。

## 6. Redis 中的数据长什么样

点赞键由 RedisKeyUtil 和 ThumbConstant 组合，结构是一个用户一个 Hash：

| Redis 部分 | 示例 | 含义 |
| --- | --- | --- |
| key | thumb:42 | 用户 42 的点赞集合 |
| field | 9001 | 博客 ID |
| value | 1 / true | 用户已点赞 |

Lua 的原子性只覆盖 Redis 内的一次脚本执行。它不能让“Redis 写入 + Pulsar 发消息 + MySQL 提交”变成一个整体事务，所以后面还需要失败回滚、消费重试和对账。接口立即返回 true 的准确含义是：状态转换成功并启动了异步发送，不是 MySQL 已经完成写入。

## 重点源码

- [likestorm-front/src/components/ThumbButton.vue](../../likestorm-front/src/components/ThumbButton.vue)
- [likestorm-front/src/stores/thumb.js](../../likestorm-front/src/stores/thumb.js)
- [likestorm-front/src/api/services.js](../../likestorm-front/src/api/services.js)
- [src/main/java/com/qc/likestorm/controller/ThumbController.java](../../src/main/java/com/qc/likestorm/controller/ThumbController.java)
- [src/main/java/com/qc/likestorm/service/impl/ThumbServiceMQImpl.java](../../src/main/java/com/qc/likestorm/service/impl/ThumbServiceMQImpl.java)
- [src/main/java/com/qc/likestorm/constant/RedisLuaScriptConstant.java](../../src/main/java/com/qc/likestorm/constant/RedisLuaScriptConstant.java)
- [src/main/java/com/qc/likestorm/model/enums/LuaStatusEnum.java](../../src/main/java/com/qc/likestorm/model/enums/LuaStatusEnum.java)

## 自查

- 用户哈希中保存的是博客计数还是这个用户点过哪些博客？
- 为什么接口返回成功后还不能说点赞已写入 MySQL？





## 自查参考

- **答：** 用户 Hash 保存这个用户点过哪些 blogId；总点赞数保存在博客计数中。`n- **答：** 接口成功表示 Redis 状态更新成功且异步发送已启动，不代表消费者已将数据提交到 MySQL。


---

[← 第 3 章：用户、博客和数据模型](03-user-and-blog.md) | [目录](../README.md) | [第 5 章：Pulsar 异步入库](05-persistence.md) →
