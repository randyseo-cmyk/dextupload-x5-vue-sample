<template>
  <div class="modal-bg" @click.self="$emit('close')">
    <div class="modal">
      <div class="modal-header">
        <h3>{{ title }}</h3>
        <button class="modal-close" @click="$emit('close')">✕</button>
      </div>
      <div class="modal-body">

        <div class="detail-title">{{ post.title }}</div>
        <div class="detail-meta">
          <span>✍️ {{ post.author }}</span>
          <span>🕐 {{ fmtDate(post.createdAt) }}</span>
        </div>
        <div class="detail-content">{{ post.content }}</div>

        <!-- 첨부파일 X5 뷰 (읽기 전용 — lock:true) -->
        <template v-if="post.files?.length">
          <p class="section-label" style="margin-bottom:6px;">📎 첨부파일</p>
          <div :id="containerId" class="dx5-wrap-view"></div>
          <div style="margin-top:8px;display:flex;gap:6px;flex-wrap:wrap;">
            <button class="btn btn-gray btn-sm" @click="doDownload('CHECKED', false)">선택 다운로드</button>
            <button class="btn btn-gray btn-sm" @click="doDownload('CHECKED', true)">선택 일괄 다운로드</button>
            <button class="btn btn-primary btn-sm" @click="doDownload('AUTO', true)">전체 다운로드</button>
          </div>
        </template>

        <div style="display:flex;gap:8px;justify-content:flex-end;margin-top:16px;">
          <button class="btn btn-gray btn-sm" @click="$emit('edit', post)">수정</button>
          <button class="btn btn-danger btn-sm" @click="$emit('delete', post.id)">삭제</button>
        </div>

      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, nextTick } from 'vue'

const props = defineProps({
  post : { type: Object, required: true },
  type : String,
  title: { type: String, default: '상세보기' },
})
defineEmits(['close', 'edit', 'delete'])

const prefix      = props.type === 'notice' ? 'notice' : 'general'
const dx5Id       = `dx5-${prefix}-view-detail`
const containerId = `${prefix}-detail-container`

onMounted(async () => {
  if (!props.post.files?.length) return
  await nextTick()

  try { window.dx5.destroy(dx5Id) } catch (e) {}
  const el = document.getElementById(containerId)
  if (el) el.innerHTML = ''

  // 전역 콜백에서 가상 파일 등록 (onDX5Created 래핑)
  const files       = props.post.files
  const origCreated = window.onDX5Created

  window.onDX5Created = (id) => {
    origCreated?.(id)
    if (id === dx5Id) {
      const dx = window.dx5.get(id)
      dx.setLimitMultiDownloadSize(300 * 1024 * 1024)
      files.forEach(f => {
        dx.addVirtualFile({
          vindex  : f.fileId,
          name    : f.originalName,
          size    : parseInt(f.size) || 0,
          downUrl : window.dx5.canonicalize(`/api/board/files/${encodeURIComponent(f.fileId)}`),
          lock    : true,   // 상세보기: 삭제 불가 (읽기 전용)
        })
      })
      window.onDX5Created = origCreated  // 원래 콜백 복원
    }
  }

  window.dx5.create({ id: dx5Id, parentId: containerId })
})

onUnmounted(() => {
  try { window.dx5.destroy(dx5Id) } catch (e) {}
})

function doDownload(flag, isMulti) {
  const dx = window.dx5.get(dx5Id)
  if (!dx) { alert('첨부파일 컴포넌트를 찾을 수 없습니다.'); return }
  dx.download(flag, isMulti)
}

function fmtDate(s) {
  if (!s) return ''
  try { return new Date(s).toLocaleDateString('ko-KR', { year: '2-digit', month: '2-digit', day: '2-digit' }) }
  catch { return s }
}
</script>
