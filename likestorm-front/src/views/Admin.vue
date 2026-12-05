<template>
  <div class="site-width feature-page admin-page">
    <div class="admin-heading">
      <div class="feature-heading">
        <h1>管理面板</h1>
        <p>查看登录趋势、IP 归属地和站内活动。</p>
      </div>
      <div class="admin-heading-actions">
        <span v-if="updatedAt" class="admin-updated">更新于 {{ formatTime(updatedAt.toISOString()) }}</span>
        <button class="action action-neutral" type="button" :disabled="loading" @click="load">
          {{ loading ? '更新中…' : '刷新数据' }}
        </button>
      </div>
    </div>

    <div v-if="error && !data" class="state-panel" role="alert">
      <h2>管理数据暂时不可用</h2>
      <p>{{ error }}</p>
      <button class="action action-neutral" type="button" :disabled="loading" @click="load">重新加载</button>
    </div>
    <div v-else-if="loading && !data" class="state-panel" role="status">正在汇总管理数据…</div>

    <template v-else-if="data">
      <p v-if="error" class="admin-inline-error" role="status">刷新失败，当前显示的是上次加载的数据：{{ error }}</p>

      <section class="admin-stat-grid" aria-label="管理数据概览">
        <article v-for="metric in metrics" :key="metric.label" class="admin-stat-card">
          <span class="admin-stat-mark" aria-hidden="true">{{ metric.mark }}</span>
          <div class="admin-stat-copy">
            <span class="admin-stat-value">{{ formatCount(metric.value) }}</span>
            <span class="admin-stat-label">{{ metric.label }}</span>
            <span class="admin-stat-note">{{ metric.note }}</span>
          </div>
        </article>
      </section>

      <div class="admin-chart-grid">
        <section class="feature-panel admin-chart-panel" aria-labelledby="trend-title">
          <div class="admin-panel-heading">
            <div>
              <h2 id="trend-title">近 14 天活动趋势</h2>
              <p>按日期汇总登录与对话消息</p>
            </div>
            <div class="admin-legend" aria-label="图例">
              <span v-for="series in chart?.series ?? []" :key="series.key">
                <i :style="{ backgroundColor: series.color }" aria-hidden="true"></i>
                {{ series.label }}
              </span>
            </div>
          </div>

          <p v-if="chart" class="admin-scroll-hint">左右滑动查看完整趋势</p>
          <div v-if="chart" class="admin-chart-scroll" role="region" aria-label="登录与对话趋势，可横向滚动" tabindex="0">
            <svg
              class="admin-trend-chart"
              viewBox="0 0 720 236"
              role="img"
              aria-label="近 14 天登录与对话消息趋势折线图"
            >
              <g v-for="tick in chart.ticks" :key="tick.value">
                <line x1="42" x2="708" :y1="tick.y" :y2="tick.y" stroke="#ddd3c4" stroke-dasharray="4 5" />
                <text x="34" :y="tick.y + 4" text-anchor="end" font-size="10" fill="#6b5d50">{{ tick.value }}</text>
              </g>

              <g v-for="series in chart.series" :key="series.key">
                <path
                  :d="series.path"
                  fill="none"
                  :stroke="series.color"
                  stroke-width="3"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
                <circle
                  v-for="point in series.points"
                  :key="`${series.key}-${point.day}`"
                  :cx="point.x"
                  :cy="point.y"
                  r="3.2"
                  :fill="series.color"
                  stroke="#fffdf7"
                  stroke-width="1.5"
                >
                  <title>{{ point.day }} · {{ series.label }} {{ point.value }} 次</title>
                </circle>
              </g>

              <text
                v-for="tick in chart.days"
                v-show="tick.show"
                :key="tick.day"
                :x="tick.x"
                y="228"
                text-anchor="middle"
                font-size="9"
                fill="#6b5d50"
              >{{ tick.label }}</text>
            </svg>
          </div>
          <p v-if="!chartHasActivity" class="admin-chart-note">近 14 天还没有登录或对话记录。</p>
        </section>

        <section class="feature-panel admin-chart-panel" aria-labelledby="location-title">
          <div class="admin-panel-heading">
            <div>
              <h2 id="location-title">IP 归属地分布</h2>
              <p>按登录记录中的地点统计</p>
            </div>
            <span class="admin-chart-kicker">LOCATIONS</span>
          </div>

          <div v-if="locationBars.length" class="admin-location-list">
            <div v-for="item in locationBars" :key="item.location" class="admin-location-row">
              <div class="admin-location-label">
                <span :title="item.location">{{ item.location }}</span>
                <strong>{{ formatCount(item.count) }}</strong>
              </div>
              <div class="admin-location-track" aria-hidden="true">
                <span :style="{ width: `${item.ratio}%` }"></span>
              </div>
            </div>
          </div>
          <p v-else class="admin-chart-empty">还没有登录地点记录。</p>

          <p class="admin-chart-note">
            公网 IP 显示国家、地区或城市；本机和内网地址按网络类型标记，无法定位到街道。
          </p>
        </section>
      </div>

      <section class="feature-panel admin-events-panel" aria-labelledby="events-title">
        <div class="admin-panel-heading">
          <div>
            <h2 id="events-title">最近登录记录</h2>
            <p>每条记录同时显示来源 IP 与对应归属地</p>
          </div>
          <span class="admin-chart-kicker">{{ formatCount(data.events?.length ?? 0) }} 条记录</span>
        </div>

        <p class="admin-scroll-hint">左右滑动查看完整登录记录</p>
        <div class="table-scroll" role="region" aria-label="最近登录记录，可横向滚动" tabindex="0">
          <table class="admin-events-table">
            <thead>
              <tr>
                <th>用户</th>
                <th>邮箱</th>
                <th>来源 IP</th>
                <th>IP 对应地址</th>
                <th>登录时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in data.events" :key="`${row.ip}-${row.createdAt}-${index}`">
                <td>{{ row.username || '—' }}</td>
                <td>{{ row.email || '—' }}</td>
                <td><code class="admin-ip">{{ row.ip || '—' }}</code></td>
                <td>
                  <span class="admin-location-value" :class="{ 'is-local': isLocalLocation(row) }">
                    {{ locationLabel(row) }}
                  </span>
                  <small class="admin-location-detail">{{ locationDetail(row) }}</small>
                </td>
                <td>{{ formatTime(row.createdAt) }}</td>
              </tr>
              <tr v-if="!data.events?.length">
                <td colspan="5" class="admin-table-empty">暂无登录记录</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import { get } from '../api/request';

const CHART_WIDTH = 720;
const CHART_HEIGHT = 236;
const CHART_TOP = 18;
const CHART_BOTTOM = 28;
const CHART_LEFT = 42;
const CHART_RIGHT = 12;

const data = ref(null);
const error = ref('');
const loading = ref(false);
const updatedAt = ref(null);

const metrics = computed(() => {
  if (!data.value) return [];
  return [
    { label: '用户数', value: data.value.users, note: '累计注册用户', mark: 'USER' },
    { label: '累计登录', value: data.value.logins, note: '全部登录记录', mark: 'LOG' },
    { label: '今日登录', value: data.value.today, note: '按服务器日期统计', mark: 'DAY' },
    { label: '独立 IP', value: data.value.uniqueIps, note: '出现过的来源地址', mark: 'IP' },
    { label: '对话消息', value: data.value.messages, note: '已保存的消息', mark: 'CHAT' }
  ];
});

const chart = computed(() => {
  if (!data.value) return null;
  const loginTrend = data.value.loginTrend ?? [];
  const chatCounts = new Map((data.value.chatTrend ?? []).map((item) => [item.day, toNumber(item.count)]));
  const days = loginTrend.map((item, index) => ({
    day: item.day,
    label: item.day?.slice(5) ?? '',
    index
  }));
  const rawSeries = [
    { key: 'login', label: '登录', color: '#ff785a', values: loginTrend.map((item) => toNumber(item.count)) },
    { key: 'chat', label: '对话消息', color: '#4f8d78', values: days.map((item) => chatCounts.get(item.day) ?? 0) }
  ];
  const max = Math.max(0, ...rawSeries.flatMap((series) => series.values));
  const top = Math.max(3, Math.ceil(max / 3) * 3);
  const innerWidth = CHART_WIDTH - CHART_LEFT - CHART_RIGHT;
  const innerHeight = CHART_HEIGHT - CHART_TOP - CHART_BOTTOM;
  const x = (index) => CHART_LEFT + (days.length <= 1 ? 0 : (index / (days.length - 1)) * innerWidth);
  const y = (value) => CHART_HEIGHT - CHART_BOTTOM - (value / top) * innerHeight;

  return {
    ticks: [0, 1, 2, 3].map((index) => {
      const value = Math.round(top * (3 - index) / 3);
      return { value, y: y(value) };
    }),
    days: days.map((item, index) => ({ ...item, x: x(index), show: index % 2 === 0 || index === days.length - 1 })),
    series: rawSeries.map((series) => {
      const points = series.values.map((value, index) => ({ day: days[index]?.day, value, x: x(index), y: y(value) }));
      return {
        ...series,
        points,
        path: points.map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')
      };
    })
  };
});

const chartHasActivity = computed(() => chart.value?.series.some((series) => series.values.some((value) => value > 0)) ?? false);

const locationBars = computed(() => {
  const locations = (data.value?.locations ?? []).map((item) => ({
    location: item.location || '待定位',
    count: toNumber(item.count)
  }));
  const max = Math.max(1, ...locations.map((item) => item.count));
  return locations.map((item) => ({ ...item, ratio: Math.max(5, (item.count / max) * 100) }));
});

async function load() {
  loading.value = true;
  error.value = '';
  try {
    const response = await get('/admin/overview');
    if (response.data.code !== 0) throw new Error(response.data.message || '仅管理员可查看');
    data.value = response.data.data;
    updatedAt.value = new Date();
  } catch (cause) {
    error.value = cause.message || '加载失败，请检查连接后重试。';
  } finally {
    loading.value = false;
  }
}

function toNumber(value) {
  const number = Number(value);
  return Number.isFinite(number) ? number : 0;
}

function formatCount(value) {
  return new Intl.NumberFormat('zh-CN').format(toNumber(value));
}

function formatTime(value) {
  if (!value) return '—';
  const date = new Date(String(value).replace(' ', 'T'));
  if (Number.isNaN(date.getTime())) return String(value);
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false
  }).format(date);
}

function isLoopback(ip) {
  const value = String(ip ?? '').toLowerCase();
  return value === 'localhost' || value === '::1' || value === '0:0:0:0:0:0:0:1' || value.startsWith('127.');
}

function isPrivateAddress(ip) {
  const value = String(ip ?? '').toLowerCase();
  if (value.startsWith('10.') || value.startsWith('192.168.') || value.startsWith('169.254.') || value.startsWith('fc') || value.startsWith('fd') || value.startsWith('fe80:')) return true;
  const match = value.match(/^172\.(\d+)\./);
  return Boolean(match && Number(match[1]) >= 16 && Number(match[1]) <= 31);
}

function locationLabel(row) {
  const stored = String(row.location ?? '').trim();
  if (stored && stored !== '未知') return stored;
  if (isLoopback(row.ip)) return '本机';
  if (isPrivateAddress(row.ip)) return '内网';
  return '待定位';
}

function isLocalLocation(row) {
  return ['本机', '内网'].includes(locationLabel(row));
}

function locationDetail(row) {
  const location = locationLabel(row);
  if (location === '本机') return '本地访问地址';
  if (location === '内网') return '局域网地址';
  if (location === '待定位') return '公网 IP 归属地暂不可用';
  return '国家 / 地区 / 城市';
}

onMounted(load);
</script>

<style scoped>
.admin-heading { display: flex; align-items: end; justify-content: space-between; gap: 18px; }
.admin-heading .feature-heading { margin-bottom: 20px; }
.admin-heading-actions { display: flex; align-items: center; gap: 12px; margin-bottom: 20px; }
.admin-updated { color: var(--muted); font-size: 12px; }
.admin-stat-grid { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 14px; }
.admin-stat-card { display: flex; align-items: center; gap: 12px; min-width: 0; padding: 15px; border: var(--edge); border-radius: 13px; background: var(--surface); box-shadow: 3px 3px 0 var(--ink); }
.admin-stat-mark { display: grid; width: 42px; height: 42px; flex: none; place-items: center; border: 1.5px solid var(--ink); border-radius: 12px; background: var(--peach); color: var(--ink); font-size: 10px; font-weight: 850; }
.admin-stat-card:nth-child(2) .admin-stat-mark, .admin-stat-card:nth-child(5) .admin-stat-mark { background: var(--mint); }
.admin-stat-card:nth-child(3) .admin-stat-mark { background: var(--yellow); }
.admin-stat-card:nth-child(4) .admin-stat-mark { background: #e4e1f5; }
.admin-stat-copy { display: grid; min-width: 0; gap: 3px; }
.admin-stat-value { overflow: hidden; font-size: 24px; font-weight: 850; line-height: 1.1; text-overflow: ellipsis; font-variant-numeric: tabular-nums; }
.admin-stat-label { color: var(--ink); font-size: 12px; font-weight: 800; }
.admin-stat-note { overflow: hidden; color: var(--muted); font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
.admin-chart-grid { display: grid; grid-template-columns: minmax(0, 1.65fr) minmax(280px, .9fr); gap: 22px; align-items: stretch; }
.admin-chart-panel { min-width: 0; }
.admin-panel-heading { display: flex; align-items: start; justify-content: space-between; gap: 16px; margin-bottom: 14px; }
.admin-panel-heading h2 { font-size: 20px; font-weight: 800; }
.admin-panel-heading p { margin-top: 4px; color: var(--muted); font-size: 12px; }
.admin-chart-kicker { flex: none; color: var(--muted); font-size: 11px; font-weight: 750; }
.admin-legend { display: flex; flex-wrap: wrap; justify-content: end; gap: 12px; color: var(--muted); font-size: 11px; font-weight: 750; }
.admin-legend span { display: inline-flex; align-items: center; gap: 6px; white-space: nowrap; }
.admin-legend i { width: 10px; height: 10px; border: 1px solid var(--ink); border-radius: 50%; }
.admin-chart-scroll { overflow-x: auto; }
.admin-scroll-hint { display: none; color: var(--muted); font-size: 11px; margin-bottom: 8px; }
.admin-trend-chart { display: block; width: 100%; min-width: 560px; height: auto; overflow: visible; }
.admin-chart-note, .admin-chart-empty { color: var(--muted); font-size: 11px; line-height: 1.6; }
.admin-chart-note { margin-top: 12px; }
.admin-chart-empty { padding: 28px 0; text-align: center; }
.admin-location-list { display: grid; gap: 14px; padding-top: 4px; }
.admin-location-row { display: grid; gap: 6px; }
.admin-location-label { display: flex; justify-content: space-between; gap: 10px; color: var(--ink); font-size: 12px; font-weight: 750; }
.admin-location-label span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.admin-location-label strong { flex: none; font-variant-numeric: tabular-nums; }
.admin-location-track { height: 12px; overflow: hidden; border: 1.5px solid var(--ink); border-radius: 99px; background: var(--paper); }
.admin-location-track span { display: block; height: 100%; border-radius: inherit; background: var(--coral); }
.admin-location-row:nth-child(even) .admin-location-track span { background: #4f8d78; }
.admin-events-panel { margin-top: 22px; }
.admin-events-panel .table-scroll { margin-top: 0; }
.admin-events-table th { font-size: 12px; }
.admin-events-table td { vertical-align: middle; font-size: 12px; }
.admin-ip { padding: 3px 6px; border-radius: 5px; background: var(--paper); color: var(--ink); font-family: ui-monospace, SFMono-Regular, Consolas, monospace; font-size: 11px; }
.admin-location-value { display: inline-block; padding: 4px 8px; border: 1px solid #4f8d78; border-radius: 999px; background: var(--mint); color: #234f3e; font-weight: 800; }
.admin-location-value.is-local { border-color: #9c7623; background: var(--yellow); color: #5d4510; }
.admin-location-detail { display: block; margin-top: 4px; color: var(--muted); font-size: 10px; }
.admin-table-empty { padding: 32px; color: var(--muted); text-align: center; }
.admin-inline-error { margin-bottom: 14px; color: var(--danger); font-size: 12px; }

@media (max-width: 980px) {
  .admin-stat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .admin-chart-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 620px) {
  .admin-scroll-hint { display: block; }
  .admin-heading { align-items: start; flex-direction: column; gap: 0; }
  .admin-heading-actions { justify-content: space-between; width: 100%; margin-top: -8px; }
  .admin-stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .admin-stat-card { gap: 8px; padding: 11px 9px; }
  .admin-stat-mark { width: 34px; height: 34px; font-size: 9px; }
  .admin-stat-value { font-size: 20px; }
  .feature-panel.admin-chart-panel, .feature-panel.admin-events-panel { padding: 16px; }
  .admin-panel-heading { flex-direction: column; gap: 8px; }
  .admin-legend { justify-content: start; }
}
</style>
