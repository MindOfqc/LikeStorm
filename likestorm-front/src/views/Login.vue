<template>
  <div class="site-width login-page">
    <RouterLink :to="destination" class="back-link"><AppIcon name="arrow-left" /> 返回</RouterLink>
    <section class="login-panel">
      <div class="login-illustration"><img :src="likeSticker" alt="" /></div>
      <div class="login-content">
        <h1>{{ mode === 'login' ? '登录 LikeStorm' : '注册账号' }}</h1>
        <p class="login-intro">{{ mode === 'login' ? '使用 QQ 邮箱和密码登录。' : '使用 QQ 邮箱注册，验证后即可登录。' }}</p>
        <p class="login-intro">登录时会记录 IP 和地点，公网 IP 的地点由 ipwho.is 查询。</p>
        <form class="login-form" @submit.prevent="submit">
          <label for="email">QQ 邮箱</label>
          <input id="email" v-model.trim="email" type="email" autocomplete="email" required placeholder="请输入 QQ 邮箱" />
          <template v-if="mode === 'register'">
            <label for="username">昵称</label>
            <input id="username" v-model.trim="username" maxlength="30" required />
          </template>
          <label for="password">密码</label>
          <input id="password" v-model="password" type="password" :autocomplete="mode === 'login' ? 'current-password' : 'new-password'" minlength="8" maxlength="72" required />
          <template v-if="mode === 'register'">
            <label for="code">邮箱验证码</label>
            <div class="email-code"><input id="code" v-model.trim="code" inputmode="numeric" maxlength="6" required /><button type="button" class="action action-neutral" :disabled="busy" @click="sendCode">发送验证码</button></div>
          </template>
          <p v-if="error" class="form-error" role="alert">{{ error }}</p>
          <p v-if="notice" role="status">{{ notice }}</p>
          <button type="submit" class="action action-primary login-submit" :disabled="busy">{{ busy ? '处理中…' : mode === 'login' ? '登录' : '注册' }}</button>
        </form>
        <button class="text-button" @click="switchMode">{{ mode === 'login' ? '没有账号？注册' : '已有账号？登录' }}</button>
      </div>
    </section>
    <div v-if="captchaOpen" class="captcha-overlay" @click.self="cancelCaptcha">
      <section ref="captchaDialog" class="captcha-dialog" role="dialog" aria-modal="true" aria-labelledby="captcha-title" tabindex="-1" @keydown="handleCaptchaDialogKeydown">
        <header class="captcha-heading">
          <span class="icon-tile tone-mint"><AppIcon name="check" /></span>
          <div><span class="captcha-eyebrow">SECURITY CHECK</span><h2 id="captcha-title">完成安全验证</h2></div>
        </header>
        <p class="captcha-instruction">拖动图片里的拼图块，让它与缺口重合；也可以用下方滑杆调整。</p>
        <div ref="captchaTrack" class="captcha-visual" :class="{ 'is-loading': captchaLoading, 'has-error': captchaFailed }">
          <img
            v-if="captchaImage"
            :src="captchaImage"
            alt="滑块验证背景图，图片中有一个拼图缺口"
            @load="onCaptchaImageLoad"
            @error="onCaptchaImageError"
          />
          <svg
            v-if="captchaImageReady"
            class="captcha-piece"
            :class="{ 'is-dragging': captchaDragging }"
            :style="{ left: position + '%' }"
            viewBox="0 0 24 34"
            aria-hidden="true"
            @pointerdown="startCaptchaDrag"
            @pointermove="moveCaptchaDrag"
            @pointerup="endCaptchaDrag"
            @pointercancel="endCaptchaDrag"
            @lostpointercapture="endCaptchaDrag"
          >
            <path d="M0 10 H7 C4 0 20 0 17 10 H22 Q24 10 24 12 V14 C14 12 14 24 24 22 V32 Q24 34 22 34 H0 Z" />
          </svg>
          <div v-if="!captchaImageReady" class="captcha-placeholder" role="status">
            <AppIcon :name="captchaFailed ? 'alert' : 'refresh'" :class="{ 'captcha-loading-icon': captchaLoading }" />
            <span>{{ captchaLoading ? '正在加载验证图片…' : captchaError || '验证图片暂不可用' }}</span>
          </div>
        </div>
        <label class="captcha-slider-label" for="captcha-slider"><span>滑杆微调</span><output>{{ position }}%</output></label>
        <input
          id="captcha-slider"
          v-model.number="position"
          class="captcha-slider"
          type="range"
          min="4"
          max="96"
          aria-label="滑块位置，可使用方向键微调"
          :style="{ '--captcha-progress': position + '%' }"
          :disabled="!captchaImageReady || captchaBusy"
        />
        <p v-if="captchaError && captchaImageReady" class="captcha-error" role="alert">{{ captchaError }}</p>
        <div class="captcha-actions">
          <button type="button" class="action action-neutral" :disabled="captchaBusy" @click="cancelCaptcha">取消</button>
          <button type="button" class="action action-neutral" :disabled="captchaLoading || captchaBusy" @click="refreshCaptcha">
            <AppIcon name="refresh" /> 换一张
          </button>
          <button type="button" class="action action-primary" :disabled="!captchaImageReady || captchaBusy" @click="verify">
            {{ captchaBusy ? '正在验证…' : '确认验证' }}
          </button>
        </div>
      </section>
    </div>
  </div>
</template>
<script setup>
import { computed, nextTick, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import AppIcon from '../components/AppIcon.vue';
import likeSticker from '../assets/like-sticker.webp';
import { userApi } from '../api/services';
import { useUserStore } from '../stores/user';
import { useBlogStore } from '../stores/blog';
const route = useRoute(), router = useRouter(), user = useUserStore(), blogs = useBlogStore();
const email = ref(''), password = ref(''), username = ref(''), code = ref(''), error = ref(''), notice = ref('');
const mode = ref('login'), busy = ref(false), verified = ref(false), captchaImage = ref(''), position = ref(0);
const captchaOpen = ref(false);
const captchaLoading = ref(false), captchaImageReady = ref(false), captchaFailed = ref(false), captchaBusy = ref(false), captchaError = ref('');
const captchaDialog = ref(null), captchaTrack = ref(null), captchaDragging = ref(false);
let pendingAction = null;
let captchaRequestId = 0;
let captchaReturnFocus = null;
let captchaPointerId = null;
let captchaDragOffsetX = 0;
const destination = computed(() => /^\d+$/.test(String(route.query.blog || '')) ? { name: 'BlogDetail', params: { id: route.query.blog } } : '/');
async function openCaptcha(action) {
  if (captchaOpen.value) return;
  pendingAction = action;
  captchaReturnFocus = document.activeElement;
  captchaOpen.value = true;
  await nextTick();
  captchaDialog.value?.focus();
  await refreshCaptcha();
}
function handleCaptchaDialogKeydown(event) {
  if (event.key === 'Escape') {
    event.preventDefault();
    event.stopPropagation();
    cancelCaptcha();
    return;
  }
  if (event.key !== 'Tab') return;
  const dialog = captchaDialog.value;
  const focusable = [...(dialog?.querySelectorAll('button:not(:disabled), input:not(:disabled)') || [])];
  if (!focusable.length) {
    event.preventDefault();
    dialog?.focus();
    return;
  }
  const first = focusable[0], last = focusable[focusable.length - 1];
  if (event.shiftKey && (document.activeElement === first || document.activeElement === dialog)) {
    event.preventDefault();
    last.focus();
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault();
    first.focus();
  }
}
function startCaptchaDrag(event) {
  if (!captchaImageReady.value || captchaBusy.value || event.button !== 0 || !captchaTrack.value) return;
  const track = captchaTrack.value;
  const bounds = track.getBoundingClientRect();
  const trackLeft = bounds.left + track.clientLeft;
  const trackWidth = track.clientWidth;
  if (!trackWidth) return;
  const pieceCenter = trackLeft + trackWidth * position.value / 100;
  captchaDragOffsetX = event.clientX - pieceCenter;
  captchaPointerId = event.pointerId;
  captchaDragging.value = true;
  event.currentTarget.setPointerCapture(event.pointerId);
  event.preventDefault();
}
function moveCaptchaDrag(event) {
  if (!captchaDragging.value || event.pointerId !== captchaPointerId || !captchaTrack.value) return;
  const track = captchaTrack.value;
  const bounds = track.getBoundingClientRect();
  const trackLeft = bounds.left + track.clientLeft;
  const trackWidth = track.clientWidth;
  if (!trackWidth) return;
  const center = event.clientX - captchaDragOffsetX;
  position.value = Math.round(Math.max(4, Math.min(96, (center - trackLeft) / trackWidth * 100)));
  event.preventDefault();
}
function endCaptchaDrag(event) {
  if (event.pointerId !== captchaPointerId) return;
  captchaDragging.value = false;
  captchaPointerId = null;
}
async function refreshCaptcha() {
  const requestId = ++captchaRequestId;
  verified.value = false;
  position.value = 4;
  captchaDragging.value = false;
  captchaPointerId = null;
  captchaImage.value = '';
  captchaImageReady.value = false;
  captchaFailed.value = false;
  captchaError.value = '';
  captchaLoading.value = true;
  try {
    const { data } = await userApi.captcha();
    if (requestId !== captchaRequestId) return;
    const image = data?.data?.image;
    if (data?.code !== 0 || typeof image !== 'string' || !image.startsWith('data:image/svg+xml;base64,')) {
      throw new Error(data?.message || '验证服务没有返回有效图片');
    }
    captchaImage.value = image;
  } catch (e) {
    if (requestId === captchaRequestId) {
      captchaFailed.value = true;
      captchaError.value = e?.isAxiosError
        ? '验证码服务暂时无法连接，请稍后重试。'
        : (e.message || '验证图片暂不可用，请重新加载。');
      captchaLoading.value = false;
    }
  } finally {
    if (requestId === captchaRequestId && !captchaImage.value) captchaLoading.value = false;
  }
}
function onCaptchaImageLoad(event) {
  if (event.target.src !== captchaImage.value) return;
  captchaImageReady.value = true;
  captchaFailed.value = false;
  captchaLoading.value = false;
}
function onCaptchaImageError(event) {
  if (event.target.src !== captchaImage.value) return;
  captchaImageReady.value = false;
  captchaFailed.value = true;
  captchaLoading.value = false;
  captchaImage.value = '';
  captchaError.value = '验证图片无法显示，请重新加载。';
}
function cancelCaptcha() {
  if (captchaBusy.value) return;
  const returnFocus = captchaReturnFocus;
  captchaReturnFocus = null;
  captchaOpen.value = false;
  pendingAction = null;
  captchaError.value = '';
  void nextTick(() => {
    if (returnFocus?.isConnected) returnFocus.focus();
  });
}
async function verify() {
  if (!captchaImageReady.value || captchaBusy.value) return;
  captchaBusy.value = true;
  captchaError.value = '';
  try {
    const { data } = await userApi.verifyCaptcha(position.value);
    if (data.code !== 0) {
      const message = data.message || '滑块位置不正确';
      await refreshCaptcha();
      if (!captchaFailed.value) captchaError.value = `${message}，请重新滑动。`;
      return;
    }
    verified.value = true;
    error.value = '';
    captchaError.value = '';
    captchaDragging.value = false;
    captchaOpen.value = false;
    const action = pendingAction;
    pendingAction = null;
    const returnFocus = captchaReturnFocus;
    captchaReturnFocus = null;
    if (action) await action();
    await nextTick();
    if (returnFocus?.isConnected) returnFocus.focus();
  } catch {
    captchaError.value = '验证请求失败，正在重新加载图片。';
    await refreshCaptcha();
  } finally {
    captchaBusy.value = false;
  }
}
async function sendCode() {
  if (!email.value) { error.value = '请输入 QQ 邮箱'; return; }
  if (!verified.value) { await openCaptcha(sendCode); return; }
  busy.value = true; error.value = '';
  try {
    const { data } = await userApi.sendCode(email.value);
    if (data.code !== 0) throw new Error(data.message);
    notice.value = '验证码已发送，请查收。';
  } catch (e) { error.value = e.message || '发送失败'; }
  finally { busy.value = false; await refreshCaptcha(); }
}
async function submit() {
  if (mode.value === 'register' && username.value.normalize('NFKC').trim() === '管理员') {
    error.value = '昵称“管理员”是系统保留名称，请换一个昵称';
    return;
  }
  busy.value = true; error.value = ''; notice.value = '';
  try {
    if (mode.value === 'register') {
      const { data } = await userApi.register({ email: email.value, username: username.value, password: password.value, code: code.value });
      if (data.code !== 0) throw new Error(data.message);
      mode.value = 'login'; notice.value = '注册成功，请登录。'; await refreshCaptcha();
    } else {
      if (!verified.value) { await openCaptcha(submit); return; }
      await user.login(email.value, password.value);
      blogs.$reset();
      await router.push(destination.value);
    }
  } catch (e) { error.value = e.message || '操作失败，请重试'; if (mode.value === 'login') await refreshCaptcha(); }
  finally { busy.value = false; }
}
function switchMode() { mode.value = mode.value === 'login' ? 'register' : 'login'; error.value = ''; notice.value = ''; refreshCaptcha(); }
</script>
