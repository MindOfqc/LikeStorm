<template>
  <header class="site-header">
    <div class="site-width header-inner">
      <RouterLink to="/" class="brand" aria-label="LikeStorm 首页">
        <span class="brand-mark"><AppIcon name="zap" /></span>
        <span>Like<span class="brand-accent">Storm</span></span>
      </RouterLink>

      <nav class="site-nav" aria-label="主导航">
        <RouterLink
          to="/"
          :class="{ 'nav-active': route.name === 'Home' && route.hash !== '#ranking' }"
          :aria-current="route.name === 'Home' && route.hash !== '#ranking' ? 'page' : undefined"
        >
          <AppIcon name="compass" /> 发现
        </RouterLink>
        <RouterLink
          :to="{ name: 'Home', hash: '#ranking' }"
          :class="{ 'nav-active': route.hash === '#ranking' }"
          :aria-current="route.hash === '#ranking' ? 'location' : undefined"
        >
          <AppIcon name="flame" /> 热门排行
        </RouterLink>
        <RouterLink to="/chat" :class="{ 'nav-active': route.name === 'Chat' }"><AppIcon name="chat" /> 对话室</RouterLink>
        <RouterLink v-if="userStore.currentUser?.role === 'ADMIN'" to="/admin" :class="{ 'nav-active': route.name === 'Admin' }"><AppIcon name="dashboard" /> 管理面板</RouterLink>
      </nav>

      <LoginBadge />
    </div>
  </header>

  <main class="site-main">
    <RouterView />
  </main>

  <footer class="site-footer">
    <div class="site-width footer-inner">
      <span><strong>LikeStorm</strong> <span class="footer-divider">/</span> 博客发现与点赞</span>
      <a href="https://github.com/MindOfqc/LikeStorm" target="_blank" rel="noopener noreferrer" aria-label="GitHub 项目，在新标签页打开">
        GitHub <AppIcon name="arrow-up-right" />
      </a>
    </div>
  </footer>
</template>

<script setup>
import { useRoute } from 'vue-router';
import AppIcon from './components/AppIcon.vue';
import LoginBadge from './components/common/LoginBadge.vue';
import { onMounted } from 'vue';
import { useUserStore } from './stores/user';

const route = useRoute();
const userStore = useUserStore();
onMounted(() => userStore.restoreLogin());
</script>
