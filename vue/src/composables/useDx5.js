/**
 * DEXTUpload X5 composable
 *
 * 하나의 컴포넌트로 기존 파일(가상파일) + 신규 파일을 통합 관리한다.
 * - 기존 파일: onDX5Created에서 addVirtualFile({ vindex, downUrl, lock:false })
 * - 신규 파일: 사용자가 드래그앤드롭으로 추가
 * - 저장 시  : getResponses() → 신규 fileId, getRemovedFiles() → 삭제된 vindex
 */
import { ref } from 'vue'

export function useDx5(options) {
  const {
    writeId,
    uploadUrl,
    mode = 'ORAF',
    blockSize = 10 * 1024 * 1024,
    onUploaded,   // (newKeys: string[], deletedVindexes: string[]) 호출
    onProgress,
    onStopped,
  } = options

  const uploadStatus = ref('')
  const progPct      = ref(0)
  const progVisible  = ref(false)

  // onDX5Created 전에 등록할 기존 파일 대기열
  let _pendingVfiles = null

  // ── 전역 콜백 등록 ────────────────────────────────────────────
  function _registerCallbacks() {
    window.onDX5Error = (id, code, msg) => {
      if (code === 'ESVG-00038') return
      alert(`[X5 오류] ${code}\n${msg}`)
    }

    window.onDX5Created = (id) => {
      if (id !== writeId) return
      const dx = window.dx5.get(id)

      // 업로드 URL / 모드 설정
      dx.setUploadURL(window.dx5.canonicalize(uploadUrl))
      if (mode === 'EXTS') {
        dx.setUploadMode('EXTS')
        dx.setUploadBlockSize(blockSize)
      }

      // 기존 파일 가상 파일로 등록 (수정 시)
      // - lock: false → 사용자가 X에 클릭해 삭제 가능
      // - downUrl → 다운로드 가능
      if (_pendingVfiles) {
        const vlist = _pendingVfiles
        _pendingVfiles = null
        dx.setLimitMultiDownloadSize(300 * 1024 * 1024)
        vlist.forEach(f => {
          dx.addVirtualFile({
            vindex  : f.fileId,
            name    : f.originalName,
            size    : parseInt(f.size) || 0,
            downUrl : window.dx5.canonicalize(`/api/board/files/${encodeURIComponent(f.fileId)}`),
            lock    : false,  // 삭제 가능 (수정 모드에서 기존 파일 제거 허용)
          })
        })
      }
    }

    window.onDX5UploadCompleted = (id) => {
      if (id !== writeId) return
      progVisible.value = false

      const dx = window.dx5.get(id)
      const responses = dx.getResponses()
      const newKeys = []

      if (mode === 'ORAF') {
        const lines = (responses[0] || '').split('\n')
        lines.forEach(line => {
          const p = line.split(';')
          if (p[0] !== 'ERROR' && p.length >= 2) newKeys.push(p[0])
        })
      } else {
        responses.forEach(resp => {
          const p = (resp || '').split(';')
          if (p[0] !== 'ERROR' && p.length >= 2) newKeys.push(p[0])
        })
      }

      // 삭제된 가상 파일(기존 파일 중 사용자가 X 클릭한 것)의 fileId 수집
      const removedArr = dx.getRemovedFiles() || []
      const deletedVindexes = removedArr.map(v => v.vindex)

      uploadStatus.value = `✅ ${newKeys.length}개 업로드 완료`
      onUploaded?.(newKeys, deletedVindexes)
    }

    window.onDX5UploadStopped = (id) => {
      if (id !== writeId) return
      progVisible.value = false
      uploadStatus.value = '⚠️ 업로드가 중단되었습니다.'
      onStopped?.()
    }

    window.onDX5UploadProgress = (id, fileId, loaded, total) => {
      if (id !== writeId) return
      progVisible.value = true
      progPct.value = total > 0 ? Math.round(loaded / total * 100) : 0
      onProgress?.(progPct.value)
    }
  }

  // ── 컴포넌트 초기화 (기존 파일 포함) ─────────────────────────
  function initWrite(containerId, btnId, existingFiles = []) {
    _safeDestroy(writeId)
    const el = document.getElementById(containerId)
    if (el) el.innerHTML = ''

    uploadStatus.value = ''
    progPct.value = 0
    progVisible.value = false

    // 기존 파일이 있으면 대기열에 등록 → onDX5Created에서 addVirtualFile
    _pendingVfiles = existingFiles.length ? existingFiles : null

    window.dx5.create({ id: writeId, parentId: containerId, btnFile: btnId })
  }

  // ── 업로드 실행 ────────────────────────────────────────────────
  // 신규 파일이 없어도 기존 파일 삭제 처리를 위해 항상 true 반환 가능하게
  function startUpload() {
    const dx = window.dx5.get(writeId)
    if (!dx) return false
    if (dx.hasUploadableItems()) {
      dx.upload('AUTO')
      return true   // 업로드 시작 → onDX5UploadCompleted에서 onUploaded 호출
    }
    // 신규 파일 없음 → 삭제된 파일 정보만 수집해서 즉시 onUploaded 호출
    const removedArr = dx.getRemovedFiles() || []
    const deletedVindexes = removedArr.map(v => v.vindex)
    onUploaded?.([], deletedVindexes)
    return false
  }

  // ── 다운로드 ───────────────────────────────────────────────────
  function doDownload(flag, isMulti = false) {
    const dx = window.dx5.get(writeId)
    if (!dx) { alert('첨부파일 컴포넌트를 찾을 수 없습니다.'); return }
    dx.download(flag, isMulti)
  }

  // ── 정리 ───────────────────────────────────────────────────────
  function destroyAll() { _safeDestroy(writeId) }

  function _safeDestroy(id) {
    try { window.dx5.destroy(id) } catch (e) {}
  }

  _registerCallbacks()

  return { initWrite, startUpload, doDownload, destroyAll, uploadStatus, progPct, progVisible }
}
