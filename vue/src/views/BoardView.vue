<template>
  <div class="wrap">
    <div class="page-title">
      <span>{{ icon }}</span>
      {{ pageTitle }}
      <span v-if="mode==='EXTS'" class="badge-exts">대용량 EXTS</span>
    </div>

    <div class="toolbar">
      <span class="total-count">총 {{ posts.length }}건</span>
      <button class="btn btn-primary" @click="openWrite(null)">+ 글쓰기</button>
    </div>

    <PostTable
      :posts="posts"
      :loading="loading"
      @view="openDetail"
      @edit="openWrite"
      @delete="handleDelete"
    />

    <!-- 작성/수정 모달 -->
    <WriteModal
      v-if="showWrite"
      :post="editPost"
      :type="type"
      :mode="mode"
      @close="showWrite = false"
      @saved="onSaved"
    />

    <!-- 상세 모달 -->
    <DetailModal
      v-if="showDetail && detailPost"
      :post="detailPost"
      :type="type"
      :title="pageTitle + ' 상세'"
      @close="showDetail = false"
      @edit="onDetailEdit"
      @delete="handleDelete"
    />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import PostTable   from '../components/PostTable.vue'
import WriteModal  from '../components/WriteModal.vue'
import DetailModal from '../components/DetailModal.vue'
import { useApi }  from '../composables/useApi.js'

const props = defineProps({
  type: { type: String, required: true },   // 'notice' | 'general'
})

const mode      = props.type === 'notice' ? 'ORAF' : 'EXTS'
const icon      = props.type === 'notice' ? '📢' : '📝'
const pageTitle = props.type === 'notice' ? '공지사항' : '일반게시판'

const { fetchList, deletePost } = useApi()

const posts      = ref([])
const loading    = ref(false)
const showWrite  = ref(false)
const showDetail = ref(false)
const editPost   = ref(null)
const detailPost = ref(null)

async function loadList() {
  loading.value = true
  try { posts.value = await fetchList(props.type) }
  catch (e) { alert('목록 로드 실패: ' + e.message) }
  finally { loading.value = false }
}

function openWrite(post) {
  editPost.value  = post
  showDetail.value = false
  showWrite.value = true
}

async function openDetail(post) {
  // 최신 데이터 로드
  try {
    const r = await fetch(`/api/posts/${post.id}`)
    detailPost.value = await r.json()
  } catch {
    detailPost.value = post
  }
  showDetail.value = true
}

function onDetailEdit(post) {
  showDetail.value = false
  openWrite(post)
}

async function handleDelete(id) {
  if (!confirm('삭제하시겠습니까?')) return
  try {
    await deletePost(id)
    showDetail.value = false
    await loadList()
  } catch (e) { alert('삭제 실패: ' + e.message) }
}

async function onSaved() {
  showWrite.value = false
  await loadList()
}

onMounted(loadList)
</script>
