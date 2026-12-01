-- Run against the configured LikeStorm database after sql/create_table.sql.
-- Safe to re-run: demo users, posts, and likes are inserted only once.
START TRANSACTION;

INSERT INTO `user` (`username`, `role`)
SELECT demo_user.`username`, 'USER'
FROM (
    SELECT 'likestorm-demo-author' AS `username`
    UNION ALL SELECT 'likestorm-demo-reader-01'
    UNION ALL SELECT 'likestorm-demo-reader-02'
    UNION ALL SELECT 'likestorm-demo-reader-03'
    UNION ALL SELECT 'likestorm-demo-reader-04'
    UNION ALL SELECT 'likestorm-demo-reader-05'
) AS demo_user
WHERE NOT EXISTS (
    SELECT 1 FROM `user` existing_user WHERE existing_user.`username` = demo_user.`username`
);

SET @demo_author_id := (SELECT `id` FROM `user` WHERE `username` = 'likestorm-demo-author' ORDER BY `id` LIMIT 1);

INSERT INTO `blog` (`userId`, `title`, `coverImg`, `content`, `thumbCount`, `createTime`)
SELECT @demo_author_id, demo_post.`title`, NULL, demo_post.`content`, 0,
       DATE_SUB(CURRENT_TIMESTAMP, INTERVAL demo_post.`age_days` DAY)
FROM (
    SELECT 5 AS `age_days`,
           '从一个点赞开始：高并发互动的完整链路' AS `title`,
           '一次点赞看起来只是一个按钮状态变化，背后却要同时处理重复请求、缓存写入和数据库持久化。LikeStorm 先用 Redis Lua 将用户与文章的状态原子地写入缓存，再异步发送事件，让页面快速得到反馈。\n\n本文从一次请求出发，梳理接口、缓存、消息和数据库之间的职责，帮助理解点赞系统为什么不能只靠一次普通的数据库更新。' AS `content`
    UNION ALL SELECT 4,
           'Redis Lua：把检查与写入合成一个原子操作',
           '如果先查询用户是否点过赞，再单独写入，两个并发请求可能同时读到未点赞，最后产生重复结果。Lua 脚本在 Redis 内一次完成检查和状态更新，避免这段关键逻辑被并发请求拆开。\n\n原子操作解决的是缓存侧的竞争问题。实际服务还要处理消息发送失败、重试和持久化延迟，才能让交互既快又可靠。'
    UNION ALL SELECT 3,
           '为什么点赞事件适合批量写入数据库？',
           '高峰期每次点赞都立即写数据库，会让大量短事务争抢连接和磁盘。消息队列把请求与持久化解耦，消费者可以把一批事件合并处理，减少数据库的写入压力。\n\n批量消费也带来新的要求：重复消息需要安全处理，计数更新要能回滚，消费失败还要能够重试。把这些边界想清楚，异步链路才不会只快在表面。'
    UNION ALL SELECT 2,
           '缓存和数据库不一致时，怎样做状态对账？',
           '缓存适合快速读取，数据库负责长期保存。进程重启、网络抖动或消息失败都可能让两边短暂不一致，因此系统需要能发现差异并补偿的机制。\n\n对账任务比较缓存状态与数据库记录，只对确实缺失的操作发送补偿事件。对账不是替代正常消费，而是为异常情况增加一道恢复路径。'
    UNION ALL SELECT 1,
           '从空列表到内容广场：博客首页展示了什么？',
           '首页文章卡片展示标题、摘要、发布时间和点赞数，点击后进入文章详情。列表与详情都从同一份博客数据生成，排序由发布时间或点赞数决定。\n\n演示数据能帮助快速体验页面流程；正式内容仍可通过业务接口创建。文章卡片没有封面时会显示项目内置的占位样式，不依赖第三方图片服务。'
) AS demo_post
WHERE NOT EXISTS (
    SELECT 1 FROM `blog` existing_post
    WHERE existing_post.`userId` = @demo_author_id AND existing_post.`title` = demo_post.`title`
);

SET @demo_blog_1 := (SELECT `id` FROM `blog` WHERE `userId` = @demo_author_id AND `title` = '从一个点赞开始：高并发互动的完整链路' ORDER BY `id` LIMIT 1);
SET @demo_blog_2 := (SELECT `id` FROM `blog` WHERE `userId` = @demo_author_id AND `title` = 'Redis Lua：把检查与写入合成一个原子操作' ORDER BY `id` LIMIT 1);
SET @demo_blog_3 := (SELECT `id` FROM `blog` WHERE `userId` = @demo_author_id AND `title` = '为什么点赞事件适合批量写入数据库？' ORDER BY `id` LIMIT 1);
SET @demo_blog_4 := (SELECT `id` FROM `blog` WHERE `userId` = @demo_author_id AND `title` = '缓存和数据库不一致时，怎样做状态对账？' ORDER BY `id` LIMIT 1);
SET @demo_blog_5 := (SELECT `id` FROM `blog` WHERE `userId` = @demo_author_id AND `title` = '从空列表到内容广场：博客首页展示了什么？' ORDER BY `id` LIMIT 1);

SET @reader_1 := (SELECT `id` FROM `user` WHERE `username` = 'likestorm-demo-reader-01' ORDER BY `id` LIMIT 1);
SET @reader_2 := (SELECT `id` FROM `user` WHERE `username` = 'likestorm-demo-reader-02' ORDER BY `id` LIMIT 1);
SET @reader_3 := (SELECT `id` FROM `user` WHERE `username` = 'likestorm-demo-reader-03' ORDER BY `id` LIMIT 1);
SET @reader_4 := (SELECT `id` FROM `user` WHERE `username` = 'likestorm-demo-reader-04' ORDER BY `id` LIMIT 1);
SET @reader_5 := (SELECT `id` FROM `user` WHERE `username` = 'likestorm-demo-reader-05' ORDER BY `id` LIMIT 1);

INSERT IGNORE INTO `thumb` (`userId`, `blogId`) VALUES
    (@reader_1, @demo_blog_1), (@reader_2, @demo_blog_1), (@reader_3, @demo_blog_1), (@reader_4, @demo_blog_1), (@reader_5, @demo_blog_1),
    (@reader_1, @demo_blog_2), (@reader_2, @demo_blog_2), (@reader_3, @demo_blog_2), (@reader_4, @demo_blog_2),
    (@reader_1, @demo_blog_3), (@reader_2, @demo_blog_3), (@reader_3, @demo_blog_3),
    (@reader_1, @demo_blog_4), (@reader_2, @demo_blog_4),
    (@reader_1, @demo_blog_5);

UPDATE `blog` AS target_blog
SET target_blog.`thumbCount` = (
    SELECT COUNT(*) FROM `thumb` WHERE `thumb`.`blogId` = target_blog.`id`
)
WHERE target_blog.`id` IN (@demo_blog_1, @demo_blog_2, @demo_blog_3, @demo_blog_4, @demo_blog_5);

COMMIT;
