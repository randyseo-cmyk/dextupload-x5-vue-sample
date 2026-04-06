# DEXTUpload X5 + JK — Vue 3 소스 가이드

> 프로젝트: `~/board-vue` (Vue 3 + Vite)  
> Spring Boot 서버: `~/spring-app` (:8080)  
> 최종 수정: 2026-03-29

---

## 목차

1. [프로젝트 구조](#1-프로젝트-구조)
2. [설정 파일](#2-설정-파일)
3. [useDx5 composable](#3-usedx5-composable)
4. [useApi composable](#4-useapi-composable)
5. [WriteModal — 파일 통합 관리](#5-writemodal--파일-통합-관리)
6. [DetailModal — 상세보기 파일 뷰](#6-detailmodal--상세보기-파일-뷰)
7. [BoardView — 게시판 공통 뷰](#7-boardview--게시판-공통-뷰)
8. [자주 하는 실수](#8-자주-하는-실수)
9. [확장 가이드](#9-확장-가이드)

---

## 1. 프로젝트 구조

```
board-vue/
├── index.html                  ← X5 JS 로드 (글로벌 스크립트)
├── vite.config.js              ← 프록시 설정 (/api, /dx5 → :8080)
├── package.json
└── src/
    ├── main.js                 ← 앱 진입점
    ├── App.vue                 ← 최상위 컴포넌트, 페이지 전환
    ├── style.css               ← 전역 스타일
    ├── composables/
    │   ├── useDx5.js           ← ★ X5 통합 관리 (핵심)
    │   └── useApi.js           ← REST API fetch
    ├── components/
    │   ├── AppNav.vue          ← 상단 네비게이션
    │   ├── PostTable.vue       ← 게시글 목록 테이블
    │   ├── WriteModal.vue      ← ★ 작성/수정 모달
    │   └── DetailModal.vue     ← ★ 상세보기 모달
    └── views/
        ├── HomeView.vue        ← 메인 홈 카드
        └── BoardView.vue       ← 게시판 공통 뷰
```

---

## 2. 설정 파일

### index.html — X5 로드 방식

```html
<!-- ⚠️ type="module" 없이 글로벌 스크립트로 로드 -->
<!-- X5는 window.dx5 전역 객체를 사용하므로 Vue 번들과 분리해야 한다 -->
<script src="/dx5/dextuploadx5-configuration.js"></script>
<script src="/dx5/dextuploadx5.js"></script>
```

### vite.config.js — 프록시 + 403 방지

```js
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        // X5 인증키가 :8080 기준 발급 → Origin 헤더를 교체해 403 방지
        headers: { origin: 'http://localhost:8080' }
      },
      '/dx5': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        headers: { origin: 'http://localhost:8080' }
      }
    }
  }
})
```

---

## 3. useDx5 composable

`src/composables/useDx5.js` — 전체 X5 라이프사이클을 담당하는 핵심 모듈.

### 주요 원칙

1. **전역 콜백은 composable에서 통합 관리** — `window.onDX5Created` 등을 컴포넌트에서 직접 쓰지 않는다
2. **기존 파일(수정 모드)은 `_pendingVfiles` 대기열 패턴** — `onDX5Created` 시점에 `addVirtualFile` 실행
3. **신규 파일 없어도 `getRemovedFiles()` 수집** — 삭제만 한 경우에도 저장 가능

### 초기화 파라미터

```js
const { initWrite, startUpload, doDownload, destroyAll, uploadStatus, progPct, progVisible } =
  useDx5({
    writeId    : 'dx5-notice-write',   // X5 컴포넌트 고유 ID
    uploadUrl  : '/api/board/upload-x5',
    mode       : 'ORAF',               // 'ORAF' | 'EXTS'
    blockSize  : 10 * 1024 * 1024,     // EXTS 청크 크기 (기본 10MB)
    onUploaded : (newKeys, deletedVindexes) => { /* 저장 처리 */ },
    onStopped  : () => { /* 업로드 중단 처리 */ },
  })
```

### onUploaded 콜백 파라미터

| 파라미터 | 타입 | 설명 |
|----------|------|------|
| `newKeys` | `string[]` | 이번에 업로드된 신규 fileId 배열 |
| `deletedVindexes` | `string[]` | X 클릭으로 삭제된 기존 파일의 fileId(=vindex) 배열 |

### initWrite — 컴포넌트 초기화

```js
// 작성 모드
initWrite('dx5-notice-write-container', 'btn-notice-add')

// 수정 모드 — 기존 파일 전달
initWrite('dx5-notice-write-container', 'btn-notice-add', post.files)
// → onDX5Created에서 각 파일이 addVirtualFile({ lock: false })로 등록됨
```

### startUpload — 저장 시 호출

```js
// 신규 파일 있음: dx.upload('AUTO') → onDX5UploadCompleted → onUploaded(newKeys, deletedVindexes)
// 신규 파일 없음: getRemovedFiles() 수집 → 즉시 onUploaded([], deletedVindexes)
startUpload()
```

### 가상 파일 속성 비교

| 속성 | 수정 모달 | 상세보기 |
|------|-----------|---------|
| `lock` | `false` (X 클릭 삭제 가능) | `true` (읽기 전용) |
| `downUrl` | 다운로드 URL | 다운로드 URL |

---

## 4. useApi composable

`src/composables/useApi.js` — 게시글 CRUD API.

```js
const { fetchList, fetchPost, createPost, updatePost, deletePost } = useApi()

// 목록 조회
const posts = await fetchList('notice')  // type: 'notice' | 'general'

// 작성
await createPost('notice', {
  title, content, author,
  fileKeys: '1;2;3'           // 업로드된 fileId를 ;로 구분
})

// 수정
await updatePost(id, {
  title, content, author,
  fileKeys: '4;5',            // 신규 추가 파일
  deleteFileKeys: '1;2'       // 삭제된 기존 파일 ID
})

// 삭제
await deletePost(id)
```

---

## 5. WriteModal — 파일 통합 관리

`src/components/WriteModal.vue` — 작성/수정 모달.  
X5 샘플 07 기반으로 **하나의 컴포넌트에서 기존+신규 파일 통합 관리**.

### Props

| prop | 타입 | 설명 |
|------|------|------|
| `post` | `Object\|null` | null = 작성, Object = 수정 |
| `type` | `String` | `'notice'` \| `'general'` |
| `mode` | `String` | `'ORAF'` \| `'EXTS'` (기본: ORAF) |

### Emits

| 이벤트 | 설명 |
|--------|------|
| `close` | 모달 닫기 |
| `saved` | 저장 완료 (목록 새로고침 트리거) |

### 라이프사이클

```js
onMounted(async () => {
  await nextTick()  // DOM 렌더링 완료 대기
  initWrite(containerId, addBtnId, props.post?.files ?? [])
  // ↑ 기존 파일 전달 → onDX5Created에서 가상파일 등록
})

onUnmounted(() => {
  destroyAll()  // ⚠️ 반드시 정리
})
```

### 저장 흐름

```
submit()
  ├─ 유효성 검사 (제목/내용)
  └─ startUpload()
       ├─ 신규 파일 있음 → upload('AUTO')
       │    └─ onDX5UploadCompleted
       │         └─ onUploaded(newKeys, deletedVindexes)
       │              └─ _doSave()
       └─ 신규 파일 없음 → onUploaded([], deletedVindexes)
            └─ _doSave()

_doSave()
  POST/PUT /api/posts?type=...
  body: { title, content, author, fileKeys, deleteFileKeys }
```

### 컴포넌트 ID 규칙

```
// type='notice' 기준
writeId     = 'dx5-notice-write'
containerId = 'dx5-notice-write-container'
addBtnId    = 'btn-notice-add'

// type='general' 기준
writeId     = 'dx5-general-write'
containerId = 'dx5-general-write-container'
addBtnId    = 'btn-general-add'
```

---

## 6. DetailModal — 상세보기 파일 뷰

`src/components/DetailModal.vue` — 읽기 전용 파일 뷰 + 다운로드.

### Props

| prop | 타입 | 설명 |
|------|------|------|
| `post` | `Object` | 게시글 데이터 |
| `type` | `String` | `'notice'` \| `'general'` |
| `title` | `String` | 모달 헤더 제목 |

### 가상 파일 등록 패턴

```js
// onDX5Created를 래핑해서 id 분기 처리 후 원복
const origCreated = window.onDX5Created
window.onDX5Created = (id) => {
  origCreated?.(id)                  // 기존 핸들러 유지
  if (id === dx5Id) {
    files.forEach(f => dx.addVirtualFile({ ...f, lock: true }))
    window.onDX5Created = origCreated  // 등록 후 즉시 원복
  }
}
window.dx5.create({ id: dx5Id, parentId: containerId })
```

### 다운로드 버튼

```vue
<button @click="doDownload('CHECKED', false)">선택 다운로드</button>
<button @click="doDownload('CHECKED', true)">선택 일괄 다운로드</button>
<button @click="doDownload('AUTO', true)">전체 다운로드</button>
```

---

## 7. BoardView — 게시판 공통 뷰

`src/views/BoardView.vue` — `type` prop 하나로 공지사항/일반게시판 분기.

```vue
<!-- App.vue에서 사용 -->
<BoardView type="notice"  />   <!-- mode: ORAF 자동 설정 -->
<BoardView type="general" />   <!-- mode: EXTS 자동 설정 -->
```

```js
// BoardView.vue 내부
const mode = props.type === 'notice' ? 'ORAF' : 'EXTS'

// WriteModal에 mode 전달
<WriteModal :post="editPost" :type="type" :mode="mode" />
```

---

## 8. 자주 하는 실수

### ❌ `onMounted`에서 `nextTick` 없이 `dx5.create()` 호출

```js
// ❌ DOM이 아직 렌더링되지 않아 containerId를 못 찾음
onMounted(() => {
  initWrite(containerId, addBtnId)
})

// ✅
onMounted(async () => {
  await nextTick()
  initWrite(containerId, addBtnId)
})
```

### ❌ `onUnmounted`에서 `destroyAll()` 미호출

```js
// ❌ 이전 컴포넌트의 전역 콜백이 남아 다음 컴포넌트에 영향
// ✅
onUnmounted(() => destroyAll())
```

### ❌ Vite 프록시에서 `origin` 헤더 미설정

```
증상: [X5 오류] ESVG-00019, 403
원인: X5 인증키가 :8080 기준, Vite가 :5173 Origin 헤더 전달
해결: vite.config.js proxy에 headers: { origin: 'http://localhost:8080' }
```

### ❌ `DetailModal`에서 `onDX5Created` 미복원

```js
// ❌ WriteModal과 DetailModal이 동시에 열릴 때 콜백 충돌
window.onDX5Created = (id) => { /* DetailModal 전용 처리 */ }

// ✅ 등록 후 반드시 원복
const orig = window.onDX5Created
window.onDX5Created = (id) => {
  orig?.(id)
  if (id === dx5Id) {
    // 처리...
    window.onDX5Created = orig  // 즉시 원복
  }
}
```

---

## 9. 확장 가이드

### 새 게시판 타입 추가

```js
// App.vue
<BoardView v-if="page === 'gallery'" type="gallery" />

// BoardView.vue에 mode 분기 추가
const mode = { notice: 'ORAF', general: 'EXTS', gallery: 'ORAF' }[props.type] ?? 'ORAF'
```

### Vue Router 도입

```bash
npm install vue-router
```

```js
// router/index.js
import { createRouter, createWebHistory } from 'vue-router'
const routes = [
  { path: '/',        component: HomeView },
  { path: '/notice',  component: () => import('../views/BoardView.vue'), props: { type: 'notice', mode: 'ORAF' } },
  { path: '/general', component: () => import('../views/BoardView.vue'), props: { type: 'general', mode: 'EXTS' } },
]
```

### Pinia 상태 관리 도입

```bash
npm install pinia
```

```js
// stores/board.js
import { defineStore } from 'pinia'
export const useBoardStore = defineStore('board', {
  state: () => ({ posts: [], loading: false }),
  actions: {
    async fetchPosts(type) {
      this.loading = true
      this.posts = await fetch(`/api/posts?type=${type}`).then(r => r.json())
      this.loading = false
    }
  }
})
```

---

*문서 끝*
