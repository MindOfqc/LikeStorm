<template>
  <div class="site-width article-page">
    <RouterLink to="/" class="back-link"><AppIcon name="arrow-left" /> 返回发现</RouterLink>

    <ApiLoader v-if="loading && !blog" loading message="正在加载文章…" />
    <div v-else-if="!blog" class="state-panel" role="status">
      <span class="icon-tile tone-peach"><AppIcon :name="failed ? 'alert' : 'book'" /></span>
      <h1>{{ failed ? '文章加载失败' : '文章未找到' }}</h1>
      <p>{{ failed ? '请检查连接后重试。' : '这篇文章可能已被删除。' }}</p>
      <button v-if="failed" type="button" class="action action-neutral" @click="retry += 1">
        <AppIcon name="refresh" /> 重新加载
      </button>
      <RouterLink v-else to="/" class="action action-primary">浏览其他文章 <AppIcon name="arrow-right" /></RouterLink>
    </div>

    <article v-else class="article-panel">
      <header class="article-header">
        <h1>{{ blog.title }}</h1>
        <div class="article-meta">
          <time v-if="blog.createTime" :datetime="blog.createTime">
            <AppIcon name="clock" /> {{ formatDate(blog.createTime) }}
          </time>
          <ThumbButton
            :key="blog.id"
            :blog-id="blog.id"
            :count="blog.thumbCount"
            :has-thumb="userStore.isLoggedIn && Boolean(blog.hasThumb)"
            show-label
          />
        </div>
      </header>
      <img
        v-if="blog.coverImg && blog.coverImg !== failedCover"
        class="article-cover"
        :src="blog.coverImg"
        alt=""
        referrerpolicy="no-referrer"
        @error="failedCover = blog.coverImg"
      />
      <div v-if="blog.content" class="article-body"><p>{{ blog.content }}</p></div>
      <div v-if="!userStore.isLoggedIn" class="article-guest">
        <span><AppIcon name="thumb" /> 登录后为文章点赞</span>
        <RouterLink :to="{ name: 'Login', query: { blog: blog.id } }" class="action action-neutral">
          登录 <AppIcon name="arrow-right" />
        </RouterLink>
      </div>
    </article>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import AppIcon from '../components/AppIcon.vue';
import ThumbButton from '../components/ThumbButton.vue';
import ApiLoader from '../components/common/ApiLoader.vue';
import { useBlogStore } from '../stores/blog';
import { useUserStore } from '../stores/user';
import { formatDate } from '../utils';

const props = defineProps({
  id: { type: String, required: true }
});

const blogStore = useBlogStore();
const userStore = useUserStore();
const loading = ref(true);
const failed = ref(false);
const failedCover = ref('');
const retry = ref(0);
const blog = computed(() => blogStore.getBlogById(props.id));
const sessionReady = userStore.isLoggedIn ? Promise.resolve() : userStore.restoreLogin();

watch([() => props.id, retry], async ([id], _previous, onCleanup) => {
  let current = true;
  onCleanup(() => { current = false; });
  loading.value = true;
  failed.value = false;
  failedCover.value = '';

  try {
    await sessionReady;
    if (current) await blogStore.fetchBlogDetail(id);
  } catch {
    if (current) failed.value = true;
  } finally {
    if (current) loading.value = false;
  }
}, { immediate: true });
</script>
