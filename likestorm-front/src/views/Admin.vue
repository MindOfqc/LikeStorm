<template>
  <div class="site-width feature-page">
    <div class="feature-heading"><h1>管理面板</h1><p>查看用户登录和对话情况。</p></div>
    <div v-if="error" class="state-panel" role="alert">{{ error }}</div>
    <template v-else-if="data">
      <dl class="metrics-panel"><div v-for="metric in metrics" :key="metric[0]" class="metric"><div class="metric-copy"><dt>{{ metric[0] }}</dt><dd>{{ metric[1] }}</dd></div></div></dl>
      <section class="feature-panel"><h2>最近登录记录</h2>
        <div class="table-scroll"><table><thead><tr><th>用户</th><th>邮箱</th><th>登录 IP</th><th>地点</th><th>时间</th></tr></thead>
          <tbody><tr v-for="(row, index) in data.events" :key="index"><td>{{ row.username }}</td><td>{{ row.email }}</td><td>{{ row.ip }}</td><td>{{ row.location }}</td><td>{{ row.createdAt }}</td></tr></tbody></table></div>
      </section>
    </template>
    <div v-else class="state-panel">正在加载…</div>
  </div>
</template>
<script setup>
import { computed, onMounted, ref } from 'vue';
import { get } from '../api/request';
const data = ref(null), error = ref('');
const metrics = computed(() => [['用户数', data.value.users], ['累计登录', data.value.logins], ['今日登录', data.value.today], ['对话消息', data.value.messages]]);
onMounted(async () => { try { const response = await get('/admin/overview'); if (response.data.code !== 0) throw new Error('仅管理员可查看'); data.value = response.data.data; } catch (e) { error.value = e.message || '加载失败'; } });
</script>
