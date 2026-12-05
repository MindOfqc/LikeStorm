<template>
  <div class="site-width chat-page">
    <header class="chat-hero">
      <div class="chat-hero-copy">
        <span class="chat-eyebrow"><span class="chat-eyebrow-dot"></span> 社区交流</span>
        <h1>和社区成员，<span>聊聊新发现。</span></h1>
        <p>分享问题、经验和灵感，遇见更多有意思的想法。</p>
        <div class="chat-hero-meta">
          <span class="chat-connection" :class="`is-${connectionState}`" role="status">
            <span class="chat-status-dot"></span>{{ status }}
          </span>
          <span class="chat-session-count"><AppIcon name="chat" /> {{ messages.length }} 条近期消息</span>
        </div>
      </div>
      <div class="chat-hero-art" aria-hidden="true">
        <div class="chat-art-bubble chat-art-bubble-main">
          <span class="chat-art-icon"><AppIcon name="chat" /></span>
          <span class="chat-art-line chat-art-line-long"></span>
          <span class="chat-art-line chat-art-line-short"></span>
        </div>
        <div class="chat-art-bubble chat-art-bubble-reply">
          <span class="chat-art-line chat-art-line-reply"></span>
          <span class="chat-art-line chat-art-line-reply-short"></span>
        </div>
        <span class="chat-art-spark"><AppIcon name="zap" /></span>
      </div>
    </header>

    <section v-if="!user.isLoggedIn" class="chat-guest-panel">
      <span class="icon-tile tone-mint"><AppIcon name="chat" /></span>
      <div>
        <h2>加入社区对话</h2>
        <p>登录后即可发送消息，并实时看到其他成员的新消息。</p>
      </div>
      <RouterLink to="/login" class="action action-primary">登录后加入 <AppIcon name="arrow-right" /></RouterLink>
    </section>

    <div v-else class="chat-layout">
      <section class="chat-card" aria-labelledby="chat-room-title">
        <header class="chat-card-header">
          <div class="chat-room-mark"><AppIcon name="chat" /></div>
          <div class="chat-room-heading">
            <span>当前频道</span>
            <h2 id="chat-room-title">社区交流</h2>
          </div>
          <button v-if="!connected" type="button" class="chat-live-badge chat-reconnect-button" @click="retryConnection" aria-label="立即重连对话室">
            <span class="chat-status-dot"></span>重新连接
          </button>
          <span v-else class="chat-live-badge is-connected">
            <span class="chat-status-dot"></span>实时同步中
          </span>
        </header>

        <div class="chat-stream-note">
          <span><AppIcon name="compass" /> 欢迎分享问题、经验和新发现</span>
          <span>每条消息最多 1000 字</span>
        </div>

        <div ref="messageList" class="chat-messages" role="log" aria-live="polite" aria-relevant="additions text" aria-label="对话消息">
          <div v-if="!messages.length" class="chat-empty-state">
            <div class="chat-empty-illustration" aria-hidden="true">
              <span class="chat-empty-mark"><AppIcon name="chat" /></span>
              <span class="chat-empty-line"></span>
              <span class="chat-empty-line chat-empty-line-short"></span>
            </div>
            <h3>{{ connected ? '这里刚好安静' : '正在连接社区' }}</h3>
            <p>{{ connected ? '发出第一条消息，让新的讨论开始。' : '连上之后，新消息会自动出现在这里。' }}</p>
          </div>
          <p v-if="historyError" class="chat-history-error" role="status">{{ historyError }}</p>

          <article
            v-for="message in messages"
            :key="message.localId"
            class="chat-message"
            :class="{ 'is-own-message': isOwnMessage(message) }"
          >
            <span class="chat-message-avatar" :class="{ 'is-own-avatar': isOwnMessage(message), 'is-admin-avatar': message.role === 'ADMIN' }" aria-hidden="true">
              <img v-if="message.avatar" :src="message.avatar" alt="" />
              <template v-else>{{ initials(message.username) }}</template>
            </span>
            <div class="chat-message-content">
              <div class="chat-message-meta">
                <strong>{{ message.username }}</strong>
                <span v-if="message.role === 'ADMIN'" class="admin-badge">{{ message.username === '管理员' ? '管理员身份' : '管理员' }}</span>
                <time :datetime="message.receivedAt.toISOString()">{{ formatTime(message.receivedAt) }}</time>
              </div>
              <p>{{ message.content }}</p>
            </div>
          </article>
        </div>

        <form class="chat-composer" @submit.prevent="send">
          <span class="chat-composer-avatar" aria-hidden="true">
            <img v-if="user.currentUser?.avatar" :src="user.currentUser.avatar" alt="" />
            <template v-else>{{ initials(user.currentUser?.username) }}</template>
          </span>
          <div class="chat-input-wrap">
            <input
              v-model.trim="content"
              maxlength="1000"
              aria-label="输入消息"
              placeholder="说点什么，让讨论继续…"
              :disabled="!connected"
            />
            <span class="chat-character-count" :class="{ 'is-near-limit': content.length > 900 }">{{ content.length }}/1000</span>
          </div>
          <button class="action action-primary chat-send-button" :disabled="!connected || !content">
            <span>发送</span><AppIcon name="arrow-right" />
          </button>
        </form>
        <p class="chat-composer-hint"><AppIcon name="check" /> 保持友善，消息会实时同步给在线成员</p>
      </section>

      <aside class="chat-sidebar" aria-label="对话室信息">
        <section class="chat-room-info" aria-labelledby="chat-room-info-title">
          <div class="chat-sidebar-heading">
            <span class="chat-sidebar-icon tone-yellow"><AppIcon name="chat" /></span>
            <div><span>聊天室</span><h2 id="chat-room-info-title">频道信息</h2></div>
          </div>
          <p class="chat-room-info-copy">和社区成员实时交流，分享值得讨论的新发现。</p>
          <div class="chat-room-info-list">
            <div><span>连接状态</span><strong :class="{ 'is-online': connected }"><i></i>{{ connected ? '已连接' : connectionState === 'reconnecting' ? '正在重连' : '正在连接' }}</strong></div>
            <div><span>近期消息</span><strong>{{ messages.length }} 条</strong></div>
          </div>
        </section>

        <section class="chat-guidelines" aria-labelledby="chat-guidelines-title">
          <div class="chat-sidebar-heading">
            <span class="chat-sidebar-icon tone-mint"><AppIcon name="check" /></span>
            <div><span>交流指南</span><h2 id="chat-guidelines-title">聊得更顺畅</h2></div>
          </div>
          <ul>
            <li><span>01</span><p>描述清楚问题，方便大家接着讨论。</p></li>
            <li><span>02</span><p>尊重不同观点，一起把想法聊透。</p></li>
            <li><span>03</span><p>单条消息最多 1000 字。</p></li>
          </ul>
        </section>
      </aside>
    </div>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';
import AppIcon from '../components/AppIcon.vue';
import { useUserStore } from '../stores/user';
import { chatApi } from '../api/services';

const user = useUserStore();
const messages = ref([]);
const content = ref('');
const status = ref('登录后加入社区');
const connectionState = ref('waiting');
const connected = ref(false);
const historyReady = ref(false);
const historyError = ref('');
const messageList = ref(null);
let socket = null;
let reconnectTimer = null;
let reconnectAttempt = 0;
let nextMessageId = 0;
let leavingRoom = false;
let historyRequest = null;
let historyRequestId = 0;

function initials(name) {
  return String(name || '友').trim().slice(0, 1) || '友';
}

function formatTime(date) {
  return new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false }).format(date);
}

function isOwnMessage(message) {
  return Boolean(user.currentUser?.username) && message.username === user.currentUser.username;
}

function chatDraftKey(userId = user.currentUser?.id) {
  return userId == null ? null : `likestorm.chat.draft.${userId}`;
}

function restoreDraft(userId) {
  const key = chatDraftKey(userId);
  if (!key) return;
  try {
    content.value = sessionStorage.getItem(key) || '';
  } catch {
    content.value = '';
  }
}

function saveDraft(value) {
  const key = chatDraftKey();
  if (!key) return;
  try {
    if (value) sessionStorage.setItem(key, value);
    else sessionStorage.removeItem(key);
  } catch {
    // Keep typing available if browser storage is unavailable.
  }
}

async function loadHistory() {
  if (!user.isLoggedIn || historyReady.value) return;
  if (historyRequest) return historyRequest;
  const requestId = ++historyRequestId;
  historyRequest = (async () => {
    try {
      const { data } = await chatApi.getHistory();
      if (requestId !== historyRequestId || !user.isLoggedIn) return;
      if (data?.code !== 0 || !Array.isArray(data.data)) throw new Error(data?.message || '历史消息加载失败');
      messages.value = data.data.map(message => ({
        ...message,
        localId: ++nextMessageId,
        receivedAt: new Date(message.createdAt),
      }));
      await nextTick();
      if (messageList.value) messageList.value.scrollTop = messageList.value.scrollHeight;
    } catch {
      if (requestId === historyRequestId) historyError.value = '历史消息暂时无法加载，后续新消息仍会实时显示。';
    } finally {
      if (requestId === historyRequestId) {
        historyReady.value = true;
        historyRequest = null;
      }
    }
  })();
  return historyRequest;
}

function clearReconnect() {
  if (reconnectTimer) window.clearTimeout(reconnectTimer);
  reconnectTimer = null;
}

function scheduleReconnect() {
  if (leavingRoom || !user.isLoggedIn || reconnectTimer) return;
  const delay = Math.min(1000 * 2 ** reconnectAttempt, 15000);
  reconnectAttempt += 1;
  connectionState.value = 'reconnecting';
  status.value = `连接中断，${Math.ceil(delay / 1000)} 秒后重试`;
  reconnectTimer = window.setTimeout(() => {
    reconnectTimer = null;
    connect();
  }, delay);
}

function connect() {
  if (!user.isLoggedIn || !historyReady.value || leavingRoom) return;
  if (socket && (socket.readyState === WebSocket.CONNECTING || socket.readyState === WebSocket.OPEN)) return;
  clearReconnect();
  connectionState.value = 'connecting';
  status.value = '正在连接社区';

  try {
    const nextSocket = new WebSocket(`${location.protocol === 'https:' ? 'wss:' : 'ws:'}//${location.host}/api/ws/chat`);
    socket = nextSocket;
    nextSocket.onopen = () => {
      if (socket !== nextSocket) return;
      connected.value = true;
      connectionState.value = 'connected';
      status.value = '连接正常';
      reconnectAttempt = 0;
    };
    nextSocket.onmessage = async event => {
      if (socket !== nextSocket) return;
      try {
        const incoming = JSON.parse(event.data);
        if (typeof incoming?.username !== 'string' || typeof incoming?.content !== 'string') return;
        const list = messageList.value;
        const shouldFollow = !list || list.scrollHeight - list.scrollTop - list.clientHeight < 90;
        messages.value.push({ ...incoming, localId: ++nextMessageId, receivedAt: new Date() });
        await nextTick();
        if (shouldFollow && messageList.value) messageList.value.scrollTop = messageList.value.scrollHeight;
      } catch {
        // Ignore malformed payloads and keep the live connection available.
      }
    };
    nextSocket.onerror = () => {
      if (socket === nextSocket) {
        connectionState.value = 'reconnecting';
        status.value = '连接遇到问题，正在恢复';
      }
    };
    nextSocket.onclose = () => {
      if (socket !== nextSocket) return;
      socket = null;
      connected.value = false;
      scheduleReconnect();
    };
  } catch {
    connected.value = false;
    status.value = '暂时无法连接，正在恢复';
    scheduleReconnect();
  }
}

function retryConnection() {
  clearReconnect();
  const currentSocket = socket;
  socket = null;
  connected.value = false;
  currentSocket?.close();
  connect();
}

function send() {
  const message = content.value.trim();
  if (!connected.value || !message || !socket || socket.readyState !== WebSocket.OPEN) return;
  try {
    socket.send(message);
    content.value = '';
  } catch {
    connected.value = false;
    connectionState.value = 'reconnecting';
    status.value = '消息暂未发送，正在恢复连接';
  }
}

watch(() => user.currentUser?.id, userId => {
  if (userId != null) restoreDraft(userId);
}, { immediate: true });
watch(content, saveDraft);

watch(() => user.isLoggedIn, loggedIn => {
  if (loggedIn) {
    leavingRoom = false;
    void loadHistory().then(connect);
    return;
  }

  leavingRoom = true;
  historyRequestId += 1;
  historyRequest = null;
  historyReady.value = false;
  historyError.value = '';
  messages.value = [];
  clearReconnect();
  const currentSocket = socket;
  socket = null;
  connected.value = false;
  connectionState.value = 'waiting';
  status.value = '登录后加入社区';
  currentSocket?.close();
}, { immediate: true });

onBeforeUnmount(() => {
  leavingRoom = true;
  clearReconnect();
  const currentSocket = socket;
  socket = null;
  currentSocket?.close();
});
</script>
