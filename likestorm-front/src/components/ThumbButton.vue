<template>
  <div class="reaction">
    <button
      type="button"
      class="thumb-button"
      :class="{ thumbed: hasThumb }"
      :disabled="!userStore.isLoggedIn || thumbStore.isLoading"
      :aria-pressed="hasThumb"
      :aria-label="`${userStore.isLoggedIn ? (hasThumb ? '取消点赞' : '点赞') : '登录后可点赞'}，${count ?? 0} 个赞`"
      :title="userStore.isLoggedIn ? (hasThumb ? '取消点赞' : '点赞') : '登录后可点赞'"
      @click="handleClick"
    >
      <AppIcon name="thumb" />
      <span v-if="showLabel">{{ hasThumb ? '已点赞' : '点赞' }}</span>
      <span class="thumb-count">{{ formatNumber(count ?? 0) }}</span>
    </button>
    <span v-if="failed" class="reaction-error" role="status">操作失败，请重试</span>
  </div>
</template>

<script setup>
import { ref } from 'vue';
import AppIcon from './AppIcon.vue';
import { useUserStore } from '../stores/user';
import { useThumbStore } from '../stores/thumb';
import { formatNumber } from '../utils';

const props = defineProps({
  blogId: { type: [Number, String], required: true },
  count: { type: Number, default: 0 },
  hasThumb: { type: Boolean, default: false },
  showLabel: { type: Boolean, default: false }
});

const userStore = useUserStore();
const thumbStore = useThumbStore();
const failed = ref(false);

async function handleClick() {
  if (!userStore.isLoggedIn || thumbStore.isLoading) return;

  failed.value = false;
  const success = props.hasThumb
    ? await thumbStore.undoThumb(props.blogId)
    : await thumbStore.doThumb(props.blogId);
  failed.value = !success;
}
</script>
