<template>
  <div class="modal-bg" @click.self="$emit('close')">
    <div class="modal">
      <div class="modal-header">
        <h3>{{ post?.id ? '게시글 수정' : '게시글 작성' }}</h3>
        <button class="modal-close" @click="$emit('close')">✕</button>
      </div>
      <div class="modal-body">

        <div class="form-row">
          <div class="form-group" style="flex:3">
            <label>제목 *</label>
            <input class="form-control" v-model="form.title" placeholder="제목을 입력하세요" />
          </div>
          <div class="form-group" style="flex:1">
            <label>작성자</label>
            <input class="form-control" v-model="form.author" />
          </div>
        </div>

        <div class="form-group">
          <label>내용 *</label>
          <textarea class="form-control" v-model="form.content" placeholder="내용을 입력하세요"></textarea>
        </div>

        <!-- 파일 첨부 — 기존 파일(가상파일) + 신규 파일을 하나의 X5 컴포넌트로 관리 -->
        <div class="form-group">
          <label>
            첨부파일
            <span v-if="mode==='EXTS'" class="badge-exts" style="margin-left:6px;">EXTS 대용량</span>
            <span style="font-weight:400;color:#94a3b8;font-size:0.78rem;margin-left:6px;">
              {{ mode === 'EXTS' ? '10MB 청크 분할 · 2GB 초과 가능' : '최대 20MB/파일' }}
              {{ post?.id ? ' · 기존 파일 X 클릭으로 삭제 가능' : '' }}
            </span>
          </label>

          <!-- X5 컴포넌트 마운트 영역 -->
          <div :id="containerId" :class="mode === 'EXTS' ? 'dx5-wrap-exts' : 'dx5-wrap'"></div>

          <div style="margin-top:8px;display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
            <button class="btn btn-gray btn-sm" :id="addBtnId">파일 추가</button>
            <!-- 다운로드 버튼 (수정 시 기존 파일이 있을 때) -->
            <template v-if="post?.files?.length">
              <button class="btn btn-gray btn-sm" @click="doDownload('CHECKED', false)">선택 다운로드</button>
              <button class="btn btn-gray btn-sm" @click="doDownload('CHECKED', true)">선택 일괄</button>
              <button class="btn btn-primary btn-sm" @click="doDownload('AUTO', true)">전체 다운로드</button>
            </template>
            <span class="upload-status">{{ uploadStatus }}</span>
          </div>

          <div class="prog-row" v-if="progVisible">
            <progress :value="progPct" max="100"></progress>
            <span style="font-size:0.78rem;white-space:nowrap;">{{ progPct }}%</span>
          </div>
        </div>

        <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:4px;">
          <button class="btn btn-gray" @click="$emit('close')">취소</button>
          <button class="btn btn-primary" :disabled="submitting" @click="submit">
            {{ submitting ? '저장 중...' : '저장' }}
          </button>
        </div>

      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, onUnmounted, nextTick } from 'vue'
import { useDx5 } from '../composables/useDx5.js'

const props = defineProps({
  post: Object,    // null = 작성, Object = 수정
  type: String,    // 'notice' | 'general'
  mode: { type: String, default: 'ORAF' },
})
const emit = defineEmits(['close', 'saved'])

// 컴포넌트별 고유 ID
const prefix      = props.type === 'notice' ? 'notice' : 'general'
const writeId     = `dx5-${prefix}-write`
const containerId = `dx5-${prefix}-write-container`
const addBtnId    = `btn-${prefix}-add`

const submitting    = ref(false)
const newFileKeys   = ref([])    // 이번에 업로드된 신규 fileId
const deletedKeys   = ref([])    // X 클릭으로 삭제된 기존 fileId (vindex)

const form = reactive({
  title  : props.post?.title   ?? '',
  author : props.post?.author  ?? (props.type === 'notice' ? '관리자' : '사용자'),
  content: props.post?.content ?? '',
})

// ── useDx5 초기화
const { initWrite, startUpload, doDownload, destroyAll, uploadStatus, progPct, progVisible } =
  useDx5({
    writeId,
    uploadUrl : props.mode === 'EXTS' ? '/api/board/upload-x5-ext' : '/api/board/upload-x5',
    mode      : props.mode,
    onUploaded: (newKeys, removedVindexes) => {
      // 신규 업로드된 fileId + 삭제된 기존 파일 vindex(=fileId) 수집 후 저장
      newFileKeys.value   = newKeys
      deletedKeys.value   = removedVindexes
      _doSave()
    },
    onStopped: () => { submitting.value = false },
  })

onMounted(async () => {
  await nextTick()
  // 기존 파일(수정 시)을 함께 전달 → onDX5Created에서 가상파일로 등록
  initWrite(containerId, addBtnId, props.post?.files ?? [])
})

onUnmounted(() => {
  destroyAll()
})

// ── 저장 버튼
function submit() {
  if (!form.title.trim() || !form.content.trim()) {
    alert('제목과 내용을 입력하세요.')
    return
  }
  submitting.value = true
  newFileKeys.value = []
  deletedKeys.value = []

  // startUpload():
  //   신규 파일 있음 → upload('AUTO') → onUploaded → _doSave
  //   신규 파일 없음 → getRemovedFiles() 수집 후 즉시 onUploaded → _doSave
  startUpload()
}

async function _doSave() {
  const body = {
    title          : form.title.trim(),
    content        : form.content.trim(),
    author         : form.author.trim() || (props.type === 'notice' ? '관리자' : '사용자'),
    fileKeys       : newFileKeys.value.join(';'),
    deleteFileKeys : deletedKeys.value.join(';'),
  }
  try {
    const isEdit = !!props.post?.id
    const url    = isEdit ? `/api/posts/${props.post.id}?type=${props.type}` : `/api/posts?type=${props.type}`
    const r = await fetch(url, {
      method : isEdit ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body   : JSON.stringify(body),
    })
    if (!r.ok) throw new Error(r.status)
    emit('saved')
  } catch (e) {
    alert('저장 실패: ' + e.message)
  } finally {
    submitting.value = false
  }
}
</script>
