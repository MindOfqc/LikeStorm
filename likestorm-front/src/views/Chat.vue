<template>
  <div class="site-width feature-page">
    <div class="feature-heading"><h1>对话室</h1><p>与其他用户交流，分享使用中的问题。</p></div>
    <div v-if="!user.isLoggedIn" class="state-panel">
      <p>登录后加入对话。</p><RouterLink to="/login" class="action action-primary">登录</RouterLink>
    </div>
    <section v-else class="feature-panel">
      <p class="connection-status" role="status">{{ status }}</p>
      <div class="messages" aria-live="polite">
        <article v-for="(message, index) in messages" :key="index" class="message">
          <strong>{{ message.username }}</strong><span v-if="message.role === 'ADMIN'" class="admin-badge">管理员</span>
          <p>{{ message.content }}</p>
        </article>
        <p v-if="!messages.length">还没有新消息，来打个招呼吧。</p>
      </div>
      <form class="chat-form" @submit.prevent="send">
        <input v-model.trim="content" maxlength="1000" aria-label="输入消息" placeholder="输入消息或反馈问题" />
        <button class="action action-primary" :disabled="!connected || !content">发送</button>
      </form>
    </section>
  </div>
</template>
<script setup>
import { ref, watch, onBeforeUnmount } from 'vue';
import { useUserStore } from '../stores/user';
const user = useUserStore(), messages = ref([]), content = ref(''), status = ref('正在连接…'), connected = ref(false);
let socket;
function connect() {
  socket = new WebSocket(`${location.protocol === 'https:' ? 'wss:' : 'ws:'}//${location.host}/api/ws/chat`);
  socket.onopen = () => { connected.value = true; status.value = '已连接'; };
  socket.onclose = () => { connected.value = false; status.value = '连接已断开，请刷新页面重试'; };
  socket.onmessage = event => { try { messages.value.push(JSON.parse(event.data)); } catch {} };
}
function send() { if (connected.value && content.value) { socket.send(content.value); content.value = ''; } }
watch(() => user.isLoggedIn, value => { if (value && !socket) connect(); if (!value && socket) { socket.close(); socket = null; } }, { immediate: true });
onBeforeUnmount(() => socket?.close());
</script>
