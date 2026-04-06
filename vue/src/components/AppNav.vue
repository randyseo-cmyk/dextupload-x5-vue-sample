<template>
  <nav>
    <span class="logo">📂 게시판</span>
    <a :class="{ active: page === 'home' }"    @click="$emit('navigate', 'home')">🏠 홈</a>
    <a :class="{ active: page === 'notice' }"  @click="$emit('navigate', 'notice')">📢 공지사항</a>
    <a :class="{ active: page === 'general' }" @click="$emit('navigate', 'general')">📝 일반게시판</a>
  </nav>
</template>

<script setup>
defineProps({ page: String })
defineEmits(['navigate'])
</script>
