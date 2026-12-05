-- 创建库
create database if not exists thumb_db;

-- 切换库
use thumb_db;

-- 用户表
create table if not exists user
(
    id       bigint auto_increment
        primary key,
    username varchar(128) not null,
    email varchar(254) null unique,
    avatar text null,
    bio varchar(80) not null default '',
    passwordHash varchar(100) null,
    role varchar(16) not null default 'USER'
);

create table if not exists login_event (
    id bigint auto_increment primary key,
    userId bigint not null,
    ip varchar(45) not null,
    location varchar(128) not null default '未知',
    createdAt datetime not null default CURRENT_TIMESTAMP,
    index idx_login_event_created (createdAt),
    index idx_login_event_user (userId)
);

create table if not exists chat_message (
    id bigint auto_increment primary key,
    userId bigint not null,
    content varchar(1000) not null,
    createdAt datetime not null default CURRENT_TIMESTAMP,
    index idx_chat_created (createdAt)
);

-- 内容表
create table if not exists blog
(
    id         bigint auto_increment
        primary key,
    userId     bigint                             not null,
    title      varchar(512)                       null comment '标题',
    coverImg   varchar(1024)                      null comment '封面',
    content    text                               not null comment '内容',
    thumbCount int      default 0                 not null comment '点赞数',
    createTime datetime default CURRENT_TIMESTAMP not null comment '创建时间',
    updateTime datetime default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP comment '更新时间'
);
create index idx_userId
    on blog (userId);

-- 点赞记录表
create table if not exists thumb
(
    id         bigint auto_increment
        primary key,
    userId     bigint                             not null,
    blogId     bigint                             not null,
    createTime datetime default CURRENT_TIMESTAMP not null comment '创建时间'
);
create unique index idx_userId_blogId
    on thumb (userId, blogId);

