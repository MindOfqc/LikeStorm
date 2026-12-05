<template>
  <div class="login-badge">
    <template v-if="userStore.isLoggedIn">
      <RouterLink to="/profile" class="login-profile-link" title="编辑个人资料" aria-label="编辑个人资料">
        <span class="login-avatar" :class="{ 'admin-avatar': userStore.currentUser?.role === 'ADMIN' }">
          <img v-if="userStore.currentUser?.avatar" :src="userStore.currentUser.avatar" alt="" />
          <AppIcon v-else name="user" />
        </span>
        <span class="login-name" :title="username">{{ username }}</span>
      </RouterLink>
      <span v-if="userStore.currentUser?.role === 'ADMIN'" class="admin-badge">{{ username === '管理员' ? '管理员身份' : '管理员' }}</span>
      <button type="button" class="text-button" @click="logout">退出</button>
    </template>
    <RouterLink v-else :to="loginRoute" class="action action-neutral account-action">
      <AppIcon name="user" /> 登录
    </RouterLink>
  </div>
</template>

<script setup>
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import AppIcon from '../AppIcon.vue';
import { useUserStore } from '../../stores/user';

const userStore = useUserStore();
const route = useRoute();
const router = useRouter();
const username = computed(() => userStore.getUsername || `用户${userStore.getUserId}`);
const loginRoute = computed(() => route.name === 'BlogDetail'
  ? { name: 'Login', query: { blog: route.params.id } }
  : { name: 'Login' }
);

async function logout() {
  try {
    await userStore.clearUser();
    router.push('/');
  } catch {
    window.alert('退出失败，请检查连接后重试');
  }
}
</script>
