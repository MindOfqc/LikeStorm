# 第 7 章：点赞方案和缓存取舍

## 本章目标

看懂三个点赞服务为什么共存，确认 Controller 实际调用哪一个，并理解本地缓存和热点统计只在哪条实现中工作。

## 1. 先从注入点确定当前实现

`ThumbService` 是接口，`ThumbController` 字段叫 `thumbService` 且用 `@Resource` 注入。`@Resource` 默认按字段名寻找 Bean；`ThumbServiceMQImpl` 声明 `@Service("thumbService")`，所以点赞 HTTP 接口当前走 MQ 实现。

| 实现类 | Bean 名 | 状态更新 | MySQL 写入 | 当前 ThumbController 是否选择 |
| --- | --- | --- | --- | --- |
| `ThumbServiceMQImpl` | `thumbService` | Redis Lua 写用户 Hash | Pulsar Consumer 异步批量写入 | 是 |
| `ThumbServiceRedisImpl` | `thumbServiceRedis` | Redis Lua 写用户 Hash 和 10 秒时间片增量 | 旧同步任务负责批量落库；该任务当前未注册 | 否 |
| `ThumbServiceImpl` | `thumbServiceLocalCache` | DB 操作后同步 Redis 和已有本地缓存 | `TransactionTemplate` 内直接写入 | 否 |

不要只根据类名判断运行状态。要同时看 `@Service` 名称、注入点、任务上的 `@Component` 和当前配置。

## 2. 直接事务写库实现

`ThumbServiceImpl` 用当前用户 ID 建立 JVM 内的 `synchronized` 锁，再用 `TransactionTemplate` 执行业务：检查是否已点赞、博客计数加一、插入 Thumb 行；取消点赞时读取缓存状态、博客计数减一、删除 Thumb 行。

在 `TransactionTemplate` 的事务回调里，数据库更新和 Thumb 写入成功后，代码立即更新 Redis Hash，并调用 `CacheManager.putIfPresent` 刷新已经存在的本地缓存键。Redis 不受 MySQL 事务回滚控制；如果数据库事务之后回滚，缓存与数据库可能短暂分叉。此方案让请求同步等待数据库；锁只保护当前 JVM 中相同用户的线程，不是跨多实例的分布式锁。

## 3. Redis 时间片实现

`ThumbServiceRedisImpl` 使用 `RedisLuaScriptConstant.THUMB_SCRIPT` 和 `UNTHUMB_SCRIPT`。脚本既检查用户是否已点赞，也更新临时 Hash。临时字段用 `userId:blogId` 表示，值是净增量：点赞 `+1`，取消点赞 `-1`。

它将每个临时键按 10 秒时间片命名。`SyncThumb2DBJob` 读取一个时间片，把净增量转换成 Thumb 插入/删除，再用 BlogMapper 批量修改计数。这一同步类和补偿类当前都把 `@Component` 注释掉，所以不是当前 Spring 应用正在执行的任务。

## 4. 默认 Redis + Pulsar 实现

`ThumbServiceMQImpl` 用单个用户 Hash 维护点赞状态；Lua 只负责状态校验和更改，成功后发送 INCR/DECR 事件。它不在请求里更新博客计数或 `thumb` 表，写库任务交给 Pulsar Consumer。

Redis 状态可快速用于重复检查和页面点赞标记；MySQL 仍是业务记录的持久化位置。发送失败回调会恢复 Redis 状态；若事件已经发到队列但后续数据库消费失败，则由重投和每日对账处理。

## 5. Caffeine 与 HeavyKeeper

`CacheManager` 创建 Caffeine 本地缓存，最多 1000 个复合键，写入 5 分钟后过期。缓存未命中时读取 Redis，并通过 `HeavyKeeper` 估算某个键是否足够热门；超过阈值后才加入本地缓存。`HeavyKeeper` 用有限的计数桶和衰减策略近似维护 Top-K，而不是保存所有 key 的精确访问次数。

`ThumbServiceImpl` 会调用 CacheManager。默认 MQ 实现不经 CacheManager 读取点赞状态，因此这套 Caffeine/HeavyKeeper 不是默认点赞请求的处理步骤。不过 CacheManager 是 Spring 组件，它自身的热点衰减定时方法仍然存在。

## 6. 方案对照

| 维度 | 事务直接写库 | Redis 时间片 | Redis + Pulsar |
| --- | --- | --- | --- |
| 请求是否等数据库 | 是 | 否 | 否 |
| 并发状态检查 | JVM 用户锁和数据库唯一索引 | Redis Lua | Redis Lua |
| 数据库写法 | 单次事务更新 | 定时批处理 | 队列批消费 |
| 关键取舍 | 逻辑直接，但请求依赖 DB 延迟 | 聚合增量，但依赖时间片同步 | 降低请求内 DB 工作，但增加消息最终一致性问题 |

项目没有在这些代码旁提供统一压力测试结果，不能只凭实现类名判断哪种吞吐更高。比较性能需要统一数据规模、服务配置、消息积压、故障注入和统计口径。

```mermaid
flowchart LR
    C[ThumbController] -->|thumbService 注入| M[ThumbServiceMQImpl 当前默认]
    M --> R[Redis Lua 状态变更]
    M --> P[Pulsar 异步事件]
    A[ThumbServiceImpl 对照实现] --> DB[MySQL 同步事务]
    B[ThumbServiceRedisImpl 对照实现] --> T[Redis 时间片]
```

图中只有 Controller 注入到的 MQ 实现属于当前默认点赞请求路径。另两条实现是仓库中保留的方案代码；如果要切换方案，必须调整依赖注入和对应的数据同步机制，不能只改页面按钮。

### 从 Bean 名称确认默认实现

这三个实现都实现 ThumbService，但名称不同。以下摘录只保留依赖注入和类声明：

```java
@Resource
private ThumbService thumbService;

@Service("thumbService")
public class ThumbServiceMQImpl extends ServiceImpl<ThumbMapper, Thumb>
        implements ThumbService { ... }

@Service("thumbServiceLocalCache")
public class ThumbServiceImpl extends ServiceImpl<ThumbMapper, Thumb>
        implements ThumbService { ... }

@Service("thumbServiceRedis")
public class ThumbServiceRedisImpl extends ServiceImpl<ThumbMapper, Thumb>
        implements ThumbService { ... }
```

摘录里的 ... 表示省略了类体中的字段和方法，并不是可直接编译的完整类。这里重点看三个 @Service 名称如何与 Controller 的字段名对应。

Controller 字段名是 `thumbService`，和 MQ 实现的 Bean 名完全相同，所以默认 HTTP 点赞走 MQ 实现。直接事务实现使用 `thumbServiceLocalCache`，时间片实现使用 `thumbServiceRedis`；它们虽然会被 Spring 扫描成 Bean，但这个注入点没有选择它们。

直接事务实现的典型边界是「本地按用户加锁 → TransactionTemplate 开启数据库事务 → 更新 blog.thumbCount 和 thumb 行 → 成功后刷新 Redis/本地缓存」。时间片实现则同时把状态改在用户 Hash 和十秒临时 Hash；默认 MQ 实现只改用户 Hash 并发事件。判断是否切换实现时，要一起检查注入名、事务边界和对应的后台同步任务。

## 7. 如何判断“当前在跑哪套方案”

按下面顺序追踪，比从目录里猜实现更可靠：

1. 打开 ThumbController，看它注入的是 ThumbService 接口还是某个实现类。
2. 查看字段名和 @Resource / @Qualifier 的 Bean 选择规则。
3. 找到匹配的 @Service 名称。
4. 查看该实现调用哪些 Redis 脚本、数据库方法、消息模板和缓存管理器。
5. 再检查定时任务类是否带有 @Component，确认它会不会进入 Spring 容器。

在本项目里，Controller 的 thumbService 字段匹配 ThumbServiceMQImpl 的 Bean 名称；它使用 Redis + Pulsar。时间片实现和直接事务实现保留在项目中供比较，但它们不是这个注入点选中的 HTTP 默认实现。旧同步任务的 @Component 注释状态也会影响它是否运行。

CacheManager 是 Spring 组件，不代表每种点赞实现都会用它。只有沿着调用图看到某个 Service 调用 cacheManager.get 或 putIfPresent，才能说那条请求经过本地缓存。

## 推荐练习

1. 从 `ThumbController` 的字段开始，画出依赖注入选择过程。
2. 对照三个实现，分别写出 Redis 变化、MySQL 变化和接口返回的先后顺序。
3. 思考数据库提交成功但消息确认失败时，默认 Consumer 当前能否做到严格幂等。

## 重点源码

- [src/main/java/com/qc/likestorm/service/impl/ThumbServiceImpl.java](../../src/main/java/com/qc/likestorm/service/impl/ThumbServiceImpl.java)
- [src/main/java/com/qc/likestorm/service/impl/ThumbServiceRedisImpl.java](../../src/main/java/com/qc/likestorm/service/impl/ThumbServiceRedisImpl.java)
- [src/main/java/com/qc/likestorm/service/impl/ThumbServiceMQImpl.java](../../src/main/java/com/qc/likestorm/service/impl/ThumbServiceMQImpl.java)
- [src/main/java/com/qc/likestorm/manager/cache/CacheManager.java](../../src/main/java/com/qc/likestorm/manager/cache/CacheManager.java)
- [src/main/java/com/qc/likestorm/manager/cache/HeavyKeeper.java](../../src/main/java/com/qc/likestorm/manager/cache/HeavyKeeper.java)
- [src/main/java/com/qc/likestorm/job/SyncThumb2DBJob.java](../../src/main/java/com/qc/likestorm/job/SyncThumb2DBJob.java)



## 练习参考

- **参考思路：** 看 ThumbController 的 thumbService 字段，再匹配 @Service 名称；当前匹配 MQ 实现。`n- **参考思路：** 只有调用 CacheManager 的直接事务实现经过本地缓存；MQ 默认路径不经 Caffeine。


---

[← 第 6 章：重试、对账和运行指标](06-reliability.md) | [目录](../README.md) | [第 8 章：对话室和管理面板](08-chat-admin.md) →
