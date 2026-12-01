# 第 5 章：Pulsar 异步入库

## 本章目标

理解点赞事件的字段、消费者如何把事件合并成数据库增量，以及 MySQL 事务覆盖的范围。

## 1. ThumbEvent 是什么

`ThumbEvent` 是服务和消费者之间传递的数据对象，包含 `userId`、`blogId`、`type`、`eventTime`。`type` 只有 `INCR` 点赞和 `DECR` 取消点赞两类。

生产者把事件发送到 `thumb-topic`。消费者配置 JSON Schema、Shared 订阅和批量接收，订阅名为 `thumb-subscription`。

## 2. 批次如何收敛

`ThumbConsumer.processBatch` 先过滤空消息，再按 `(userId, blogId)` 分组。每组按 `eventTime` 升序排序：

- 本批有偶数个变化时，将其视为点赞/取消相互抵消，不改数据库。
- 本批有奇数个变化时，使用时间最新的一条决定最后状态。
- 最后动作是 `INCR` 时，为对应 blog 增加 1 并准备一条 Thumb 记录。
- 最后动作是 `DECR` 时，为 blog 减少 1 并准备删除对应 Thumb 记录。

这种合并依赖点赞状态转换是交替的：只有未点赞才能点赞，只有已点赞才能取消。它只合并当前收到的这一批消息，不是跨所有历史消息的全局去重。

```mermaid
flowchart LR
    P[Pulsar 批消息] --> G[按用户与博客分组]
    G --> T[按 eventTime 排序]
    T --> N{本批变化次数}
    N -->|偶数| X[相互抵消]
    N -->|奇数| L[采用最后操作]
    L --> I[INCR: 计数加一并插入 thumb]
    L --> D[DECR: 计数减一并删除 thumb]
    I --> DB[(MySQL)]
    D --> DB
```

## 3. MySQL 批量更新细节

`processBatch` 标注 `@Transactional(rollbackFor = Exception.class)`，所以这批 MySQL 删除、计数更新和插入在同一数据库事务里成功或回滚。

`BlogMapper.xml` 的 `batchUpdateThumbCount` 用 SQL `CASE id WHEN ... THEN ... END` 按 blogId 应用各自增量，避免逐篇发送 UPDATE。点赞记录通过 `saveBatch(thumbs, 500)` 每 500 条一批插入；取消记录按 userId/blogId 条件批量删除。

事务只管理 MySQL 这侧的写入。Redis、Pulsar 和 MySQL 之间没有由这段代码建立一个共同的分布式事务。

## 4. 消费批次大小

`ThumbConsumerConfig` 声明了最多 1000 条、最多等待 10 秒的批量策略，但当前不能直接断言主监听器已使用它。`ThumbConsumer` 上的 `consumerCustomizer = "thumbConsumerConfig"` 被注释；同一个类还有普通点赞和死信两个 `@PulsarListener`。Spring Pulsar 说明，只有应用中恰好只有一个监听器和一个自定义器时才会自动应用，多监听器时应在对应注解显式指定。见[消费者自定义说明](https://docs.spring.io/spring-pulsar/reference/reference/pulsar/message-consumption.html)。

所以，源码明确展示了批量处理方法和一个批量配置类，但没有明确证明当前 `thumb-topic` 一定按 1000 条或 10 秒收批。要让配置意图清楚，应把 customizer 绑定到点赞监听器，并在运行配置或日志中确认。批量处理仍会让 MySQL 点赞数晚于 Redis 状态更新。

## 5. 分组、合并、落库三步

可以把 `processBatch` 拆成三段理解：

| 阶段 | 输入 | 输出 |
| --- | --- | --- |
| 分组 | 一批 ThumbEvent | 每个 userId + blogId 一组 |
| 收敛 | 每组按 eventTime 排序 | 0 或 1 个最终动作 |
| 持久化 | 最终动作集合 | 删除旧点赞、更新博客计数、插入新点赞 |

为什么按用户和文章一起分组？博客计数只按文章汇总，但点赞记录属于某个用户。若仅按 blogId 合并，就无法知道该插入或删除哪条 thumb 记录。

假设同一用户在一批里先 INCR、后 DECR，数量为 2，最终没有变化，直接忽略。若顺序是 INCR、DECR、INCR，数量为 3，最终状态是已点赞，只保留最新动作。这个算法依赖 Redis 端拒绝非法重复转换；批内奇偶合并不等于任意消息的永久去重。

代码中决定“抵消还是采用最后事件”的片段是：

```java
list.sort(Comparator.comparing(ThumbEvent::getEventTime));
if (list.size() % 2 == 0) {
    return null;
}
return list.get(list.size() - 1);
```

返回 null 表示这一组在本批内抵消。奇数个事件才保留最后一条，随后由它的 EventType 决定加还是减。源码注释称“并行处理消息”，但这里调用的是普通 stream()，不是 parallelStream()；不能据注释认为分组转换正在并行运行。

BlogMapper.xml 中批量增量的形状是 thumbCount = thumbCount + CASE id WHEN 博客ID THEN 增量 ... END，并通过 WHERE id IN (...) 只更新本批涉及的文章。这样数据库收到一条按博客分组的 UPDATE，而不是每条事件单独执行一次 UPDATE。
数据库阶段按固定顺序处理：先批量删除 DECR 对应的 Thumb 行，再用 BlogMapper 的 CASE SQL 更新每篇文章计数，最后用 `saveBatch(thumbs, 500)` 分批插入 INCR 对应的行。`@Transactional` 让这几项 MySQL 操作一起提交或回滚。

## 重点源码

- [src/main/java/com/qc/likestorm/listener/thumb/msg/ThumbEvent.java](../../src/main/java/com/qc/likestorm/listener/thumb/msg/ThumbEvent.java)
- [src/main/java/com/qc/likestorm/listener/thumb/ThumbConsumer.java](../../src/main/java/com/qc/likestorm/listener/thumb/ThumbConsumer.java)
- [src/main/java/com/qc/likestorm/config/ThumbConsumerConfig.java](../../src/main/java/com/qc/likestorm/config/ThumbConsumerConfig.java)
- [src/main/java/com/qc/likestorm/mapper/BlogMapper.java](../../src/main/java/com/qc/likestorm/mapper/BlogMapper.java)
- [src/main/resources/mapper/BlogMapper.xml](../../src/main/resources/mapper/BlogMapper.xml)
- [src/main/java/com/qc/likestorm/model/entity/Thumb.java](../../src/main/java/com/qc/likestorm/model/entity/Thumb.java)

## 自查

- 为什么消费者先按用户和博客分组，而不是只按 blogId 合并？
- 数据库事务成功后，如果消息确认环节再次投递，代码里哪些机制能防重，哪些机制还不够？


## 自查参考

- **答：** blogId 确定要改哪篇文章，userId + blogId 才能确定要插入或删除哪一条点赞关系。`n- **答：** 唯一索引能挡住重复点赞关系，但重复事件仍可能重复改计数；当前没有已处理消息 ID 表提供永久去重。


---

[← 第 4 章：一次点赞请求](04-like-request.md) | [目录](../README.md) | [第 6 章：重试、对账和运行指标](06-reliability.md) →