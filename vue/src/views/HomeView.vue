<template>
  <div>
    <div class="hero">
      <h1>게시판 시스템</h1>
      <p>DEXTUpload X5 + JK 연동 · Vue 3 + Vite</p>
    </div>
    <div class="menu-cards">
      <div class="menu-card" @click="$emit('navigate', 'notice')">
        <div class="icon">📢</div>
        <h2>공지사항</h2>
        <p>관리자 공지 · 파일 첨부<br>ORAF 일반 업로드</p>
        <span class="badge-exts" style="background:#eff6ff;color:#1d4ed8;border-color:#bfdbfe;">ORAF</span>
      </div>
      <div class="menu-card" @click="$emit('navigate', 'general')">
        <div class="icon">📝</div>
        <h2>일반게시판</h2>
        <p>자유 게시 · 대용량 첨부<br>EXTS 청크 업로드</p>
        <span class="badge-exts">EXTS · 2GB+</span>
      </div>
    </div>
  </div>
</template>

<script setup>
defineEmits(['navigate'])
</script>
