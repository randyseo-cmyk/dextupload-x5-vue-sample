<template>
  <div class="card">
    <table class="post-table">
      <thead>
        <tr>
          <th class="col-num">번호</th>
          <th>제목</th>
          <th class="col-attach">📎</th>
          <th class="col-author">작성자</th>
          <th class="col-date">날짜</th>
          <th style="width:88px"></th>
        </tr>
      </thead>
      <tbody>
        <tr v-if="loading">
          <td colspan="6" class="loading">불러오는 중...</td>
        </tr>
        <tr v-else-if="!posts.length">
          <td colspan="6" class="empty">등록된 게시글이 없습니다.</td>
        </tr>
        <tr v-for="(post, i) in posts" :key="post.id" v-else>
          <td class="col-num">{{ posts.length - i }}</td>
          <td class="col-title">
            <a @click="$emit('view', post)">{{ post.title }}</a>
          </td>
          <td class="col-attach">{{ post.files?.length ? '📎' : '' }}</td>
          <td class="col-author">{{ post.author }}</td>
          <td class="col-date">{{ fmtDate(post.createdAt) }}</td>
          <td>
            <div style="display:flex;gap:4px;">
              <button class="btn btn-gray btn-sm" @click="$emit('edit', post)">수정</button>
              <button class="btn btn-danger btn-sm" @click="$emit('delete', post.id)">삭제</button>
            </div>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup>
defineProps({ posts: Array, loading: Boolean })
defineEmits(['view', 'edit', 'delete'])

function fmtDate(s) {
  if (!s) return ''
  try { return new Date(s).toLocaleDateString('ko-KR', { year: '2-digit', month: '2-digit', day: '2-digit' }) }
  catch { return s }
}
</script>
