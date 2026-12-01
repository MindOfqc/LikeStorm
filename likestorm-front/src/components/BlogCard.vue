<template>
  <article class="story-card">
    <RouterLink :to="{ name: 'BlogDetail', params: { id: blog.id } }" class="story-link">
      <div class="story-cover" :class="{ 'cover-fallback': !showCover }">
        <img
          v-if="showCover"
          :src="blog.coverImg"
          alt=""
          loading="lazy"
          decoding="async"
          referrerpolicy="no-referrer"
          @error="failedCover = blog.coverImg"
        />
        <span v-else class="cover-mark"><AppIcon name="book" /></span>
      </div>
      <div class="story-copy">
        <h3>{{ blog.title }}</h3>
        <p v-if="blog.content">{{ truncateString(blog.content, 110) }}</p>
      </div>
    </RouterLink>
    <div class="story-meta">
      <time v-if="blog.createTime" :datetime="blog.createTime">
        <AppIcon name="clock" /> {{ formatDate(blog.createTime, 'YYYY-MM-DD') }}
      </time>
      <ThumbButton :blog-id="blog.id" :count="blog.thumbCount" :has-thumb="userStore.isLoggedIn && Boolean(blog.hasThumb)" />
    </div>
  </article>
</template>

<script setup>
import { computed, ref } from 'vue';
import AppIcon from './AppIcon.vue';
import ThumbButton from './ThumbButton.vue';
import { useUserStore } from '../stores/user';
import { formatDate, truncateString } from '../utils';

const props = defineProps({
  blog: { type: Object, required: true }
});

const userStore = useUserStore();
const failedCover = ref('');
const showCover = computed(() => props.blog.coverImg && props.blog.coverImg !== failedCover.value);
</script>
