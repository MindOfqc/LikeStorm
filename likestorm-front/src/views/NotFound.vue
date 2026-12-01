<template>
  <div class="site-width not-found-page">
    <section class="state-panel">
      <span class="icon-tile tone-yellow"><AppIcon name="compass" /></span>
      <h1>页面未找到</h1>
      <p>你访问的页面可能已移动或删除。</p>
      <RouterLink to="/" class="action action-primary"><AppIcon name="arrow-left" /> 返回发现</RouterLink>
    </section>
  </div>
</template>

<script setup>
import AppIcon from '../components/AppIcon.vue';
</script>
