<template>
  <div class="site-width home-page">
    <section class="hero-panel" aria-labelledby="hero-title">
      <div class="hero-copy">
        <h1 id="hero-title">发现好内容，<br /><span>给灵感点个赞。</span></h1>
        <p>浏览社区博客，给喜欢的文章点赞。</p>
        <RouterLink :to="{ name: 'Home', hash: '#stories' }" class="action action-primary hero-action">
          浏览文章 <AppIcon name="arrow-down" />
        </RouterLink>
      </div>
      <img class="hero-art" :src="likeSticker" alt="" width="920" height="690" fetchpriority="high" />
    </section>

    <dl class="metrics-panel" aria-label="社区概览">
      <div v-for="metric in metrics" :key="metric.label" class="metric">
        <span class="icon-tile" :class="metric.tone"><AppIcon :name="metric.icon" /></span>
        <div class="metric-copy">
          <dt>{{ metric.label }}</dt>
          <dd>{{ metric.value }}</dd>
        </div>
      </div>
    </dl>

    <div class="discovery-grid">
      <section id="stories" aria-labelledby="stories-title" class="feed-section" tabindex="-1">
        <div class="feed-heading">
          <div class="section-title">
            <span class="icon-tile tone-mint"><AppIcon name="book" /></span>
            <h2 id="stories-title">文章广场</h2>
          </div>
          <div class="sort-control" role="group" aria-label="文章排序">
            <button type="button" :aria-pressed="sort === 'newest'" @click="sort = 'newest'">最新发布</button>
            <button type="button" :aria-pressed="sort === 'popular'" @click="sort = 'popular'">最多点赞</button>
          </div>
        </div>

        <ApiLoader v-if="loading" loading message="正在加载文章…" />
        <div v-else-if="blogStore.listFailed" class="state-panel" role="status">
          <span class="icon-tile tone-peach"><AppIcon name="alert" /></span>
          <h3>文章加载失败</h3>
          <p>请检查连接后重试。</p>
          <button type="button" class="action action-neutral" @click="blogStore.fetchBlogs(true)">
            <AppIcon name="refresh" /> 重新加载
          </button>
        </div>
        <div v-else-if="!blogs.length" class="state-panel">
          <span class="icon-tile tone-mint"><AppIcon name="book" /></span>
          <h3>暂无文章</h3>
          <button type="button" class="action action-neutral" @click="blogStore.fetchBlogs(true)">
            <AppIcon name="refresh" /> 刷新文章
          </button>
        </div>
        <div v-else class="story-grid">
          <BlogCard v-for="blog in sortedBlogs" :key="blog.id" :blog="blog" />
        </div>
      </section>

      <aside id="ranking" class="ranking-panel" aria-labelledby="ranking-title" tabindex="-1">
        <div class="ranking-header">
          <span class="icon-tile tone-yellow"><AppIcon name="flame" /></span>
          <div>
            <h2 id="ranking-title">热门排行</h2>
            <p>按文章点赞数排名</p>
          </div>
          <AppIcon name="trend" class="ranking-trend" />
        </div>
        <p v-if="loading" class="ranking-empty">正在加载排行…</p>
        <p v-else-if="blogStore.listFailed" class="ranking-empty">暂时无法获取排行</p>
        <ol v-else-if="rankedBlogs.length" class="ranking-list">
          <li v-for="(blog, index) in rankedBlogs" :key="blog.id">
            <RouterLink :to="{ name: 'BlogDetail', params: { id: blog.id } }" class="ranking-row">
              <span class="rank-number" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</span>
              <span class="rank-title">{{ blog.title }}</span>
              <span class="rank-count" :aria-label="`${blog.thumbCount} 个赞`">
                <AppIcon name="thumb" /> {{ formatNumber(blog.thumbCount) }}
              </span>
            </RouterLink>
          </li>
        </ol>
        <p v-else class="ranking-empty">收到点赞的文章会出现在这里。</p>
      </aside>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import AppIcon from '../components/AppIcon.vue';
import BlogCard from '../components/BlogCard.vue';
import ApiLoader from '../components/common/ApiLoader.vue';
import likeSticker from '../assets/like-sticker.webp';
import { useBlogStore } from '../stores/blog';
import { useUserStore } from '../stores/user';
import { formatNumber } from '../utils';

const blogStore = useBlogStore();
const userStore = useUserStore();
const sort = ref('newest');
const starting = ref(!blogStore.isLoaded);
const loading = computed(() => starting.value || blogStore.loading);
const blogs = computed(() => blogStore.blogs);
const newestBlogs = computed(() => [...blogs.value].sort((a, b) =>
  (new Date(b.createTime).getTime() || 0) - (new Date(a.createTime).getTime() || 0)
));
const popularBlogs = computed(() => [...newestBlogs.value].sort((a, b) =>
  (b.thumbCount ?? 0) - (a.thumbCount ?? 0)
));
const sortedBlogs = computed(() => sort.value === 'popular' ? popularBlogs.value : newestBlogs.value);
const rankedBlogs = computed(() => popularBlogs.value.filter(blog => blog.thumbCount > 0).slice(0, 5));
const metrics = computed(() => {
  const loaded = blogStore.isLoaded;
  return [
    { label: '文章总数', icon: 'book', tone: 'tone-peach', value: loaded ? formatNumber(blogs.value.length) : '—' },
    { label: '累计点赞', icon: 'thumb', tone: 'tone-yellow', value: loaded ? formatNumber(blogs.value.reduce((sum, blog) => sum + (blog.thumbCount ?? 0), 0)) : '—' },
    { label: '我点赞的文章', icon: 'check', tone: 'tone-mint', value: loaded && userStore.isLoggedIn ? formatNumber(blogs.value.filter(blog => blog.hasThumb).length) : '—' }
  ];
});

onMounted(async () => {
  if (!userStore.isLoggedIn) await userStore.restoreLogin();
  await blogStore.fetchBlogs();
  starting.value = false;
});
</script>
