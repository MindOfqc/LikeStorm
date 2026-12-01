# 第 6 章：重试、对账和运行指标

## 本章目标

把发送失败、消费失败和数据状态不一致分开看，理解项目的恢复方式和仍未覆盖的情况。

## 1. 三类故障的处理

| 故障点 | 代码处理 |
| --- | --- |
| Redis Lua 检查或写入失败 | 服务不会继续发布事件，接口返回失败。 |
| Pulsar 生产者异步发送失败 | 点赞回调删除 Redis 标记；取消点赞回调把标记加回，并记录错误日志。 |
| Consumer 处理失败或确认超时 | NACK 和 ACK 超时策略安排重投，重试超过上限后进入死信主题。 |

重投策略定义在 `ThumbConsumerConfig`：NACK 初始 1 秒、最大 60 秒、倍数 2；ACK 超时初始 5 秒、最大 300 秒、倍数 3；死信最大重试 3 次，主题为 `thumb-dlq-topic`。

`consumerDlq` 目前只记录收到的死信消息 ID 和人工处理日志，没有看到把消息自动重新处理或存进专门故障表的代码。阅读时不要把“接收死信主题”误认为已经完成自动修复。

## 2. 每日点赞对账

`ThumbReconcileJob` 是当前带 `@Component` 的有效对账任务，每天凌晨 2 点运行：

1. 使用 Redis `SCAN` 找出用户点赞键，而不是一次性 `KEYS *`。
2. 对每个用户读取 Redis 中的 blogId 集合。
3. 查询 MySQL 中该用户的 Thumb 记录。
4. 计算 Redis 有、MySQL 没有的 blogId。
5. 为差异发送 `INCR` 补偿事件到 `thumb-topic`。

它修复的是“Redis 已记点赞而 MySQL 缺记录”的单向差异。代码没有对 MySQL 多出来但 Redis 不存在的记录发送 `DECR`，也没有展示点赞数与 Thumb 行数的全表校准。

```mermaid
flowchart LR
    R[(Redis 用户点赞集合)] --> J[每日 ThumbReconcileJob]
    M[(MySQL Thumb 记录)] --> J
    J -->|Redis 有而 MySQL 无| P[发送 INCR 补偿事件]
    P --> C[ThumbConsumer]
    C --> M
```

## 3. 事务和幂等性边界

消费者的数据库事务可以保证一批 MySQL 修改整体提交或回滚，但它不等于 Redis、Pulsar、MySQL 三者之间的 exactly-once 事务。代码有按用户/文章合并批内事件和数据库唯一索引 `(userId, blogId)`，但没有单独的事件去重表或已处理消息 ID 表。

因此这套实现展示了原子状态修改、异步写入、重投和对账的基本组合，不应把它描述成完全消除所有重复投递或所有不一致的生产级方案。

## 4. 可观察性

`ThumbController` 创建 `thumb.success.count` 和 `thumb.failure.count` Micrometer 计数器；当前 `/thumb/do` 方法会增加它们，`/thumb/undo` 方法没有增加这两个计数。`application.yml` 开放 Actuator 的 health 和 Prometheus 端点，并配置 HTTP 请求分位数。访问 Prometheus 指标还需要运行服务并确保 Actuator 配置正常。

日志可帮助定位生产者失败、Consumer 批次和对账耗时。`logs/` 目录不等于所有业务状态的可靠审计存储。

## 5. 当前对账与旧方案

### 时间片方案已停用

`SyncThumb2DBJob` 和它的补偿类保留了 Redis 时间片数据落库逻辑，但当前源码中的 `@Component` 被注释，因此它们不是当前 Spring 调度链路。当前有效的点赞缺失补偿入口是 `ThumbReconcileJob`。

### 当前每日对账任务怎样找差异

对账入口的核心片段如下：

```java
@Scheduled(cron = "0 0 2 * * ?")
public void run() {
    Set<Long> userIds = new HashSet<>();
    String pattern = ThumbConstant.USER_THUMB_KEY_PREFIX + "*";
    try (Cursor<String> cursor = redisTemplate.scan(
            ScanOptions.scanOptions().match(pattern).count(1000).build())) {
        while (cursor.hasNext()) {
            String key = cursor.next();
            Long userId = Long.valueOf(
                    key.replace(ThumbConstant.USER_THUMB_KEY_PREFIX, ""));
            userIds.add(userId);
        }
    }
    userIds.forEach(userId -> {
        Set<Long> redisBlogIds = redisTemplate.opsForHash()
                .keys(ThumbConstant.USER_THUMB_KEY_PREFIX + userId).stream()
                .map(obj -> Long.valueOf(obj.toString()))
                .collect(Collectors.toSet());
        Set<Long> mysqlBlogIds = Optional.ofNullable(thumbService.lambdaQuery()
                        .eq(Thumb::getUserId, userId).list())
                .orElse(new ArrayList<>()).stream()
                .map(Thumb::getBlogId)
                .collect(Collectors.toSet());
        Set<Long> diffBlogIds = Sets.difference(redisBlogIds, mysqlBlogIds);
        sendCompensationEvents(userId, diffBlogIds);
    });
}
```

SCAN 用游标逐步找 key，避免一次性执行可能阻塞 Redis 的 KEYS *。count(1000) 是扫描提示值，不是“最多只检查 1000 个用户”。Redis 一侧从 Hash 读取 field，MySQL 一侧按 userId 查询 Thumb 行；两边都转成 Set<Long> 后，Sets.difference(A, B) 只取 A 中有、B 中没有的元素。参数顺序因此决定它只修复 Redis 有而 MySQL 无的点赞。补偿仍是发消息，不是在这段方法里直接插入 MySQL。

## 6. 故障恢复按状态看

把三种数据位置放在一起，容易看清每种补偿能做什么：

| 看到的状态 | 可能原因 | 当前恢复动作 |
| --- | --- | --- |
| Redis 没有标记，MySQL 也没有行 | 用户还未点赞 | 不需要修复 |
| Redis 有标记，MySQL 缺少点赞行 | 消息发送或消费中断 | 每日任务发 INCR 补偿事件 |
| Redis 没有标记，MySQL 仍有点赞行 | 取消事件未处理或状态不一致 | 当前对账任务没有发 DECR 修复 |
| 消息进入 DLQ | 重试超过上限 | 当前死信监听器只记录日志，需人工查看 |

对账任务不是全量重建：它只扫描 Redis 中现存的 thumb:* 用户键，并计算 Redis 集合减去 MySQL 集合。它不会扫描所有 MySQL 用户记录来找“数据库多出来”的点赞，也不会直接把博客计数重算成 thumb 行数。

补偿通过同一个 Pulsar Topic 异步发送。任务完成日志只说明扫描与发送流程结束，不代表所有补偿已被 Consumer 写入数据库。要确认修复完成，还需检查主题积压、消费者日志和 MySQL 实际记录。

## 重点源码

- [src/main/java/com/qc/likestorm/job/ThumbReconcileJob.java](../../src/main/java/com/qc/likestorm/job/ThumbReconcileJob.java)
- [src/main/java/com/qc/likestorm/config/ThumbConsumerConfig.java](../../src/main/java/com/qc/likestorm/config/ThumbConsumerConfig.java)
- [src/main/java/com/qc/likestorm/listener/thumb/ThumbConsumer.java](../../src/main/java/com/qc/likestorm/listener/thumb/ThumbConsumer.java)
- [src/main/java/com/qc/likestorm/service/impl/ThumbServiceMQImpl.java](../../src/main/java/com/qc/likestorm/service/impl/ThumbServiceMQImpl.java)
- [src/main/java/com/qc/likestorm/controller/ThumbController.java](../../src/main/java/com/qc/likestorm/controller/ThumbController.java)

## 自查

- 每日对账能发现哪一类差异？
- 数据库事务是否能回滚 Redis 已经执行过的 Lua？



## 自查参考

- **答：** 当前任务修复 Redis 有、MySQL 无的点赞；它不修复 MySQL 多出来的记录。`n- **答：** 不能。数据库事务只回滚 MySQL 写入，Redis Lua 和 Pulsar 不属于同一个本地事务。


---

[← 第 5 章：Pulsar 异步入库](05-persistence.md) | [目录](../README.md) | [第 7 章：点赞方案和缓存取舍](07-design-options.md) →
