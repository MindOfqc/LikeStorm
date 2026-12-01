<template>
  <svg viewBox="0 0 24 24" fill="none" stroke="#292721" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" class="app-icon">
    <g v-if="name === 'zap'">
      <path d="M13.2 2.3 4.6 13.8l6.3-.3-.7 8.2 9.2-12-6.2.2Z" fill="#ffe098" />
      <path d="m9 12.1 3.2-4.4" stroke="#fffdf7" stroke-width="1.1" />
    </g>
    <g v-else-if="name === 'compass'">
      <path d="M12 3.1c5-.2 8.9 3.9 8.7 9-.2 4.9-4.1 8.8-9.1 8.6-4.8-.2-8.5-4.1-8.3-9.1.2-4.8 3.8-8.4 8.7-8.5Z" fill="#d8eddf" />
      <path d="m16 7.7-2.3 5.9-5.8 2.7 2.4-6Z" fill="#ff785a" />
      <path d="m10.3 10.4 3.4 3.2-5.8 2.7Z" fill="#ffe098" stroke-width="1.1" />
    </g>
    <g v-else-if="name === 'flame'">
      <path d="M12.3 2.8c.4 2.7 3.3 3.7 4.5 6.2 1.4 2.8.9 6-1 8-2 2.2-5.1 2.5-7.6 1.2-2.2-1.2-3.2-3.4-3-5.8.2-2 1.3-3.6 2.8-4.9.1 1.3.8 2.2 1.9 2.5-.4-2.7.6-5.2 2.4-7.2Z" fill="#ff785a" />
      <path d="M11.9 11.4c1.5 1.3 2.4 2.7 2 4.3-.3 1.5-1.5 2.3-2.8 2.1-1.5-.2-2.2-1.5-1.8-2.8.3-1.1 1.5-2.1 2.6-3.6Z" fill="#ffe098" stroke-width="1.2" />
      <path d="m19.3 3.3.5 1.2 1.2.5-1.2.5-.5 1.2-.5-1.2-1.2-.5 1.2-.5Z" fill="#ffe098" stroke-width=".8" />
    </g>
    <g v-else-if="name === 'user'">
      <path d="M12.2 3.1a3.5 3.5 0 1 1-.2 7 3.5 3.5 0 0 1 .2-7Z" fill="#ffe098" />
      <path d="M5.2 20.4v-1.6c0-3.2 2.1-5.1 5.2-5.2l3.4.1c3 .1 5 2.1 5 5.1v1.6Z" fill="#aedcca" />
      <path d="M8 17.1c.6-.6 1.1-.9 1.9-1" stroke="#fffdf7" stroke-width="1.2" />
    </g>
    <g v-else-if="name === 'thumb'">
      <path class="thumb-fill" d="M7.1 19.8H4.5c-1 0-1.8-.8-1.8-1.8v-5.7c0-1 .8-1.8 1.8-1.8h2.6l4.8-6.8c.5-.8 1.2-1.1 1.9-.9 1.1.4 1.5 1.6 1.2 2.8l-.8 3.5h4.4c1.3 0 2 1 1.8 2.2l-1 6.5c-.2 1.1-1 1.9-2 1.9Z" fill="#ffe0d1" />
      <path d="M7.1 10.5v9.3" />
      <path d="M4.7 14.3v2.8" stroke="#ff785a" stroke-width="1.2" />
    </g>
    <g v-else-if="name === 'book'">
      <path d="M11.9 6.2c-1-1.5-2.7-2.2-4.5-2.1L3 4.4v14.5l4.5-.2c1.8-.1 3.3.6 4.4 2Z" fill="#aedcca" />
      <path d="M11.9 6.2c1-1.5 2.8-2.2 4.6-2.1l4.5.3v14.5l-4.5-.2c-1.9-.1-3.5.6-4.6 2Z" fill="#ffe098" />
      <path d="M5.7 7.2h2.5m7.4 0H18" stroke="#fffdf7" stroke-width="1.1" />
    </g>
    <g v-else-if="name === 'chat'">
      <path d="M4 5.2c.1-1.3 1.2-2.2 2.6-2.2l10.5.2c1.6 0 2.7 1 2.7 2.4v7c0 1.5-1.1 2.5-2.7 2.5h-6.5l-4 3.2.5-3.2h-.6C5 15.1 4 14.1 4 12.6Z" fill="#aedcca" />
      <path d="M7.4 7.5h8.8M7.4 10.7h5.6" stroke="#292721" stroke-width="1.5" />
      <path d="m18 16.7 1 1 1.3.1-.9.9.2 1.3-1.2-.6-1.1.6.2-1.3-.9-.9 1.2-.1Z" fill="#ffe098" stroke-width=".9" />
    </g>
    <g v-else-if="name === 'dashboard'">
      <path d="M4.3 5.1 19 4.8c1.1 0 1.8.7 1.8 1.7l-.2 11.2c0 1-.7 1.8-1.8 1.8L4.4 19.3c-1 0-1.7-.7-1.7-1.7l.1-10.7c0-1 .5-1.7 1.5-1.8Z" fill="#fffdf7" />
      <path d="M5.4 15.8v-3.2h2.5v3.2Z" fill="#aedcca" stroke-width="1.2" />
      <path d="M10.4 15.8V9.9h2.5v5.9Z" fill="#ff785a" stroke-width="1.2" />
      <path d="M15.4 15.8V7.5h2.5v8.3Z" fill="#ffe098" stroke-width="1.2" />
    </g>
    <g v-else-if="name === 'clock'">
      <path d="M12 3.2c5-.2 8.7 3.7 8.6 8.6-.1 5-3.8 8.9-8.8 8.8-4.9-.1-8.5-3.9-8.4-8.9.1-4.8 3.8-8.5 8.6-8.5Z" fill="#fff0cb" />
      <path d="m12 7.1-.1 5 3.3 2.1" />
      <circle cx="12" cy="12" r=".9" fill="#ff785a" stroke="none" />
    </g>
    <g v-else-if="name === 'alert'">
      <path d="m10.3 4.7-7 12.1c-.8 1.4.1 3 1.7 3l14.1.1c1.6 0 2.5-1.6 1.7-3L13.7 4.7c-.8-1.3-2.6-1.3-3.4 0Z" fill="#ffe098" />
      <path d="M12 8.4v4.4m0 3.1v.2" stroke="#b43d29" stroke-width="2" />
    </g>
    <g v-else-if="name === 'refresh'">
      <path d="M19.8 10.6a7.7 7.7 0 0 0-13.4-4L3.6 9.4m.1-4.7-.1 4.7 4.8-.1" stroke="#aedcca" stroke-width="3.7" />
      <path d="M4.2 13.4a7.7 7.7 0 0 0 13.4 4l2.8-2.8m-.1 4.7.1-4.7-4.8.1" stroke="#ffbe76" stroke-width="3.7" />
      <path d="M19.8 10.6a7.7 7.7 0 0 0-13.4-4L3.6 9.4m.1-4.7-.1 4.7 4.8-.1M4.2 13.4a7.7 7.7 0 0 0 13.4 4l2.8-2.8m-.1 4.7.1-4.7-4.8.1" stroke-width="1.4" />
    </g>
    <g v-else-if="name === 'trend'">
      <path d="m3.4 17.1 5.4-5.7 4 3.6 7.1-8" stroke="#ffbe76" stroke-width="4" />
      <path d="m3.4 17.1 5.4-5.7 4 3.6 7.1-8m-4.6.1 4.6-.1-.1 4.7" stroke-width="1.5" />
    </g>
    <g v-else-if="name === 'check'">
      <path d="M12 3.2c5-.1 8.5 3.7 8.4 8.6-.1 4.7-3.9 8.4-8.6 8.3-4.7-.1-8.3-3.7-8.2-8.4.1-4.8 3.7-8.4 8.4-8.5Z" fill="#aedcca" />
      <path d="m7.7 11.7 2.7 2.8 5.9-5.9" stroke-width="2" />
    </g>
    <g v-else>
      <path v-if="name === 'arrow-right'" d="M4 12h15m-6-6 6 6-6 6" stroke="#ffbe76" stroke-width="3.8" />
      <path v-else-if="name === 'arrow-left'" d="M20 12H5m6 6-6-6 6-6" stroke="#aedcca" stroke-width="3.8" />
      <path v-else-if="name === 'arrow-up-right'" d="M6 18 18 6M8 6h10v10" stroke="#ffe098" stroke-width="3.8" />
      <path v-else-if="name === 'arrow-down'" d="M12 4v15m-6-6 6 6 6-6" stroke="#ffe098" stroke-width="3.8" />
      <path v-if="name === 'arrow-right'" d="M4 12h15m-6-6 6 6-6 6" />
      <path v-else-if="name === 'arrow-left'" d="M20 12H5m6 6-6-6 6-6" />
      <path v-else-if="name === 'arrow-up-right'" d="M6 18 18 6M8 6h10v10" />
      <path v-else-if="name === 'arrow-down'" d="M12 4v15m-6-6 6 6 6-6" />
    </g>
  </svg>
</template>

<script setup>
defineProps({
  name: { type: String, required: true }
});
</script>
