<template>
  <section class="profile-page site-width">
    <header class="profile-heading">
      <span class="profile-kicker"><AppIcon name="user" /> 账号设置</span>
      <h1>个人资料</h1>
      <p>更新你的头像、昵称和签名，让社区成员更容易认出你。</p>
    </header>

    <div v-if="!userStore.currentUser" class="profile-card profile-guest">
      <span class="profile-guest-icon"><AppIcon name="user" /></span>
      <div>
        <h2>登录后编辑个人资料</h2>
        <p>登录后可以上传头像、修改昵称和个人签名。</p>
      </div>
      <RouterLink class="action action-primary" to="/login">前往登录 <AppIcon name="arrow-right" /></RouterLink>
    </div>

    <div v-else class="profile-grid">
      <section class="profile-card" aria-labelledby="profile-form-title">
        <div class="profile-identity">
          <div class="profile-avatar" aria-label="头像预览">
            <img v-if="avatar" :src="avatar" alt="个人头像预览" />
            <AppIcon v-else name="user" />
          </div>
          <div class="profile-identity-copy">
            <h2 id="profile-form-title">{{ username.trim() || userStore.currentUser.username }}</h2>
            <p>{{ userStore.currentUser.email }}</p>
            <p class="profile-bio-preview">{{ bio.trim() || '添加一句个性签名，让名片更完整。' }}</p>
            <div class="profile-avatar-actions">
              <button type="button" class="action action-neutral" :disabled="busy" @click="fileInput?.click()">
                上传头像
              </button>
              <button v-if="avatar" type="button" class="profile-text-button" :disabled="busy" @click="avatar = ''">
                恢复默认
              </button>
            </div>
            <p class="profile-hint">JPG、PNG 或 WebP，最大 6 MB；保存时自动裁成方形并压缩。</p>
          </div>
          <input
            ref="fileInput"
            class="profile-file-input"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            aria-label="选择头像图片"
            @change="onFileChange"
          />
        </div>

        <form class="profile-form" @submit.prevent="save">
          <label class="profile-field">
            <span>昵称</span>
            <input v-model="username" type="text" maxlength="30" autocomplete="nickname" placeholder="请输入昵称" />
            <small>1–30 个字符，会显示在导航和对话室中。</small>
          </label>

          <label class="profile-field">
            <span>个人签名</span>
            <textarea v-model="bio" maxlength="80" rows="4" placeholder="写一句话介绍自己吧"></textarea>
            <small class="profile-counter">{{ bio.length }}/80</small>
          </label>

          <p v-if="notice" class="profile-notice" :class="{ 'is-error': notice.kind === 'error' }" :role="notice.kind === 'error' ? 'alert' : 'status'">
            {{ notice.text }}
          </p>

          <div class="profile-form-actions">
            <button type="button" class="action action-neutral" :disabled="busy" @click="resetDraft">取消修改</button>
            <button type="submit" class="action action-primary" :disabled="busy">
              {{ busy ? '保存中…' : '保存资料' }}
            </button>
          </div>
        </form>
      </section>

      <aside class="profile-side">
        <section class="profile-card profile-account-card" aria-labelledby="account-info-title">
          <span class="profile-side-mark"><AppIcon name="check" /></span>
          <h2 id="account-info-title">账号信息</h2>
          <dl>
            <div><dt>登录邮箱</dt><dd>{{ userStore.currentUser.email }}</dd></div>
            <div><dt>账号类型</dt><dd>{{ userStore.currentUser.role === 'ADMIN' ? '管理员' : '普通用户' }}</dd></div>
          </dl>
          <p>邮箱用于登录，当前不能直接修改。头像和昵称会同步到页面导航与对话室，签名保存在个人资料中。</p>
        </section>

        <section class="profile-card profile-tip-card">
          <h2>头像小贴士</h2>
          <p>选择清晰的正方形照片效果最好。图片会在浏览器中裁切压缩后再保存。</p>
        </section>
      </aside>
    </div>
  </section>
</template>

<script setup>
import { ref, watch } from 'vue';
import AppIcon from '../components/AppIcon.vue';
import { useUserStore } from '../stores/user';

const MAX_IMAGE_SIZE = 6 * 1024 * 1024;
const MAX_AVATAR_DATA_URL_SIZE = 32 * 1024;
const userStore = useUserStore();
const fileInput = ref(null);
const username = ref('');
const bio = ref('');
const avatar = ref('');
const busy = ref(false);
const notice = ref(null);

watch(() => userStore.currentUser, user => {
  if (!user) return;
  username.value = user.username || '';
  bio.value = user.bio || '';
  avatar.value = user.avatar || '';
}, { immediate: true });

function readFile(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(new Error('图片读取失败，请换一张试试'));
    reader.readAsDataURL(file);
  });
}

function loadImage(source) {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error('图片格式无法识别'));
    image.src = source;
  });
}

async function compressAvatar(file) {
  const source = await readFile(file);
  const image = await loadImage(source);
  if (image.naturalWidth > 12000 || image.naturalHeight > 12000) throw new Error('图片尺寸过大，请换一张较小的图片');

  const size = 128;
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const context = canvas.getContext('2d');
  if (!context) throw new Error('图片处理失败，请重试');
  context.fillStyle = '#fffdf7';
  context.fillRect(0, 0, size, size);
  const scale = Math.max(size / image.naturalWidth, size / image.naturalHeight);
  const width = image.naturalWidth * scale;
  const height = image.naturalHeight * scale;
  context.drawImage(image, (size - width) / 2, (size - height) / 2, width, height);
  const result = canvas.toDataURL('image/jpeg', 0.84);
  if (result.length > MAX_AVATAR_DATA_URL_SIZE) throw new Error('压缩后的头像仍然过大，请换一张图片');
  return result;
}

async function onFileChange(event) {
  const input = event.target;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    notice.value = { kind: 'error', text: '请选择 JPG、PNG 或 WebP 图片' };
    return;
  }
  if (file.size > MAX_IMAGE_SIZE) {
    notice.value = { kind: 'error', text: '图片不能超过 6 MB' };
    return;
  }

  try {
    avatar.value = await compressAvatar(file);
    notice.value = { kind: 'success', text: '头像已更新预览，保存资料后生效' };
  } catch (error) {
    notice.value = { kind: 'error', text: error instanceof Error ? error.message : '图片处理失败' };
  }
}

function resetDraft() {
  const user = userStore.currentUser;
  if (!user) return;
  username.value = user.username || '';
  bio.value = user.bio || '';
  avatar.value = user.avatar || '';
  notice.value = null;
}

async function save() {
  const nextUsername = username.value.trim();
  const nextBio = bio.value.trim();
  if (!nextUsername || nextUsername.length > 30) {
    notice.value = { kind: 'error', text: '昵称需为 1–30 个字符' };
    return;
  }
  const currentUser = userStore.currentUser;
  const keepingExistingAdminName = currentUser?.role === 'ADMIN'
    && currentUser.username?.trim() === '管理员'
    && nextUsername === currentUser.username.trim();
  if (nextUsername.normalize('NFKC') === '管理员' && !keepingExistingAdminName) {
    notice.value = { kind: 'error', text: '昵称“管理员”是系统保留名称，请换一个昵称' };
    return;
  }
  if (nextBio.length > 80) {
    notice.value = { kind: 'error', text: '个人签名最多 80 个字符' };
    return;
  }
  if (busy.value) return;

  busy.value = true;
  notice.value = null;
  try {
    await userStore.updateProfile({ username: nextUsername, bio: nextBio, avatar: avatar.value });
    notice.value = { kind: 'success', text: '个人资料已保存' };
  } catch (error) {
    notice.value = { kind: 'error', text: error instanceof Error ? error.message : '保存失败，请稍后重试' };
  } finally {
    busy.value = false;
  }
}
</script>

<style scoped>
.profile-page { padding-block: 38px 68px; }
.profile-heading { margin: 0 0 22px; }
.profile-kicker { display: inline-flex; align-items: center; gap: 7px; margin-bottom: 8px; color: var(--coral-text); font-size: 12px; font-weight: 850; letter-spacing: .08em; text-transform: uppercase; }
.profile-kicker .app-icon { width: 16px; height: 16px; }
.profile-heading h1 { margin: 0; font-size: clamp(29px, 4vw, 40px); letter-spacing: -.045em; }
.profile-heading p { margin: 8px 0 0; color: var(--muted); font-size: 14px; font-weight: 600; }
.profile-grid { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(230px, .65fr); align-items: start; gap: 18px; }
.profile-card { min-width: 0; padding: clamp(18px, 3vw, 27px); border: var(--edge); border-radius: 20px; background: var(--surface); box-shadow: var(--shadow); }
.profile-identity { display: flex; align-items: center; gap: 17px; padding-bottom: 22px; border-bottom: 1px dashed var(--rule); }
.profile-avatar { display: grid; flex: none; width: 92px; height: 92px; place-items: center; overflow: hidden; border: var(--edge); border-radius: 24px; background: var(--mint); box-shadow: 3px 3px 0 var(--ink); }
.profile-avatar img { width: 100%; height: 100%; object-fit: cover; }
.profile-avatar .app-icon { width: 43px; height: 43px; }
.profile-identity-copy { min-width: 0; }
.profile-identity-copy h2 { overflow: hidden; margin: 0; text-overflow: ellipsis; white-space: nowrap; font-size: 18px; }
.profile-identity-copy > p { margin: 4px 0 0; overflow-wrap: anywhere; color: var(--muted); font-size: 12px; font-weight: 650; }
.profile-identity-copy .profile-bio-preview { max-width: 460px; margin-top: 5px; color: var(--ink); font-size: 12px; }
.profile-avatar-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin-top: 11px; }
.profile-avatar-actions .action { min-height: 36px; padding: 6px 11px; font-size: 12px; }
.profile-text-button { min-height: 36px; padding: 4px 2px; color: var(--muted); font-size: 12px; font-weight: 750; }
.profile-text-button:hover { color: var(--coral-text); text-decoration: underline; }
.profile-file-input { display: none; }
.profile-hint { margin-top: 7px !important; font-size: 11px !important; }
.profile-form { display: grid; gap: 18px; padding-top: 22px; }
.profile-field { display: grid; gap: 7px; color: var(--ink); font-size: 13px; font-weight: 800; }
.profile-field input, .profile-field textarea { width: 100%; border: var(--edge); border-radius: 10px; background: var(--paper); padding: 11px 13px; color: var(--ink); font: inherit; font-size: 14px; font-weight: 650; outline: none; }
.profile-field input { min-height: 46px; }
.profile-field textarea { resize: vertical; min-height: 96px; line-height: 1.6; }
.profile-field input:focus, .profile-field textarea:focus { box-shadow: 2px 2px 0 var(--ink); }
.profile-field small { color: var(--muted); font-size: 11px; font-weight: 600; }
.profile-counter { text-align: right; font-variant-numeric: tabular-nums; }
.profile-notice { margin: 0; border: 1px solid #78a98b; border-radius: 9px; background: #e5f3e8; padding: 9px 11px; color: #24583a; font-size: 12px; font-weight: 750; }
.profile-notice.is-error { border-color: #df806b; background: #fff0eb; color: #a23a28; }
.profile-form-actions { display: flex; justify-content: flex-end; gap: 10px; padding-top: 2px; }
.profile-form-actions .action { min-height: 42px; }
.profile-side { display: grid; gap: 18px; }
.profile-account-card h2, .profile-tip-card h2 { margin: 10px 0 14px; font-size: 16px; }
.profile-side-mark, .profile-guest-icon { display: grid; width: 38px; height: 38px; place-items: center; border: var(--edge); border-radius: 12px; background: var(--yellow); box-shadow: 2px 2px 0 var(--ink); }
.profile-side-mark .app-icon, .profile-guest-icon .app-icon { width: 22px; height: 22px; }
.profile-account-card dl { display: grid; gap: 12px; margin: 0; }
.profile-account-card dl div { display: grid; gap: 4px; }
.profile-account-card dt { color: var(--muted); font-size: 11px; font-weight: 750; }
.profile-account-card dd { margin: 0; overflow-wrap: anywhere; font-size: 13px; font-weight: 800; }
.profile-account-card > p, .profile-tip-card p { margin: 16px 0 0; color: var(--muted); font-size: 12px; font-weight: 600; line-height: 1.7; }
.profile-tip-card { background: var(--peach); }
.profile-tip-card h2 { margin-top: 0; }
.profile-guest { display: flex; align-items: center; gap: 15px; }
.profile-guest > div { flex: 1; min-width: 0; }
.profile-guest h2 { margin: 0; font-size: 17px; }
.profile-guest p { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.profile-guest .action { flex: none; }
@media (max-width: 760px) {
  .profile-grid { grid-template-columns: 1fr; }
  .profile-side { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 540px) {
  .profile-page { padding-block: 28px 48px; }
  .profile-identity { align-items: flex-start; }
  .profile-avatar { width: 76px; height: 76px; border-radius: 20px; }
  .profile-identity-copy h2 { font-size: 16px; }
  .profile-side { grid-template-columns: 1fr; }
  .profile-form-actions { justify-content: stretch; }
  .profile-form-actions .action { flex: 1; }
  .profile-guest { align-items: flex-start; flex-wrap: wrap; }
  .profile-guest .action { margin-left: 53px; }
}
</style>
