<template>
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" class="app-icon">
    <path v-if="name === 'zap'" d="M13 2 4 14h7l-1 8 10-12h-7l1-8Z" />
    <g v-else-if="name === 'compass'"><circle cx="12" cy="12" r="9"/><path d="m16 8-2.5 5.5L8 16l2.5-5.5L16 8Z" /></g>
    <path v-else-if="name === 'flame'" d="M12 22c4 0 7-2.7 7-6.5 0-2.8-1.7-5-3-6.5-.2 2-1.2 3.2-2 3.5C14.3 8 12.5 5 10 2c0 3-1 5.6-3 8-1.6 1.9-2 3.5-2 5.5C5 19.3 8 22 12 22Z" />
    <g v-else-if="name === 'user'"><circle cx="12" cy="8" r="3.5"/><path d="M5 21v-2a5 5 0 0 1 5-5h4a5 5 0 0 1 5 5v2" /></g>
    <path v-else-if="name === 'thumb'" d="M7 20H4a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2h3m0 10h11a2 2 0 0 0 2-1.7l1-6a2 2 0 0 0-2-2.3h-5l1-4a3 3 0 0 0-3-3l-5 7m0 10V10" />
    <g v-else-if="name === 'book'"><path d="M12 6a5 5 0 0 0-4-2H3v15h5a5 5 0 0 1 4 2 5 5 0 0 1 4-2h5V4h-5a5 5 0 0 0-4 2Zm0 0v15" /></g>
    <path v-else-if="name === 'arrow-right'" d="M4 12h15m-6-6 6 6-6 6" />
    <path v-else-if="name === 'arrow-left'" d="M20 12H5m6 6-6-6 6-6" />
    <path v-else-if="name === 'arrow-up-right'" d="M6 18 18 6M8 6h10v10" />
    <path v-else-if="name === 'arrow-down'" d="M12 4v15m-6-6 6 6 6-6" />
    <g v-else-if="name === 'clock'"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2" /></g>
    <path v-else-if="name === 'alert'" d="M12 8v4m0 4h.01M10.3 4.8 3.2 17a2 2 0 0 0 1.7 3h14.2a2 2 0 0 0 1.7-3L13.7 4.8a2 2 0 0 0-3.4 0Z" />
    <path v-else-if="name === 'refresh'" d="M20 11a8 8 0 0 0-14-5L3 9m0-5v5h5m-4 4a8 8 0 0 0 14 5l3-3m0 5v-5h-5" />
    <path v-else-if="name === 'trend'" d="m3 17 6-6 4 4 7-8m-5 0h5v5" />
    <path v-else-if="name === 'check'" d="m5 12 4 4L19 6" />
  </svg>
</template>

<script setup>
defineProps({
  name: { type: String, required: true }
});
</script>
