<template>
  <div v-if="loading" class="state-panel loading-panel" role="status">
    <span class="spinner" aria-hidden="true"></span>
    <span>{{ message }}</span>
  </div>
</template>

<script setup>
defineProps({
  loading: { type: Boolean, default: false },
  message: { type: String, default: '加载中…' }
});
</script>
