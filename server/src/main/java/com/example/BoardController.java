package com.example;

import com.example.config.DextUploadConfig;
import com.example.dx5.DEXTUploadX5Item;
import com.example.dx5.DEXTUploadX5List;
import dextuploadjk.engine.FileItem;
import dextuploadjk.engine.FileResponseContentDisposition;
import dextuploadjk.support.common.FileDownload;
import dextuploadjk.support.common.FileUpload;
import dextuploadjk.support.spring.JKFileDownloadView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 게시판 파일 업로드/다운로드 컨트롤러
 *
 * ┌─────────────────────────────────────────────────────────────────┐
 * │  엔드포인트                  │ 방식                │ 설명        │
 * ├─────────────────────────────────────────────────────────────────┤
 * │  POST /api/board/upload      │ JKMultipartResolver │ 일반 업로드  │
 * │  POST /api/board/upload-x5   │ X5 ORAF + 필터      │ X5 일반     │
 * │  POST /api/board/upload-x5-ext│ X5 EXTS + 필터     │ X5 대용량   │
 * │  GET  /api/board/files/{id}  │ JKFileDownloadView  │ 다운로드    │
 * │  GET  /api/board/files/{id}/info │ -               │ 메타 조회   │
 * └─────────────────────────────────────────────────────────────────┘
 */
@RestController
@RequestMapping("/api/board")
public class BoardController {

    private static final Map<String, Map<String, Object>> fileStore = new ConcurrentHashMap<>();
    private static final AtomicLong fileIdSeq = new AtomicLong(1);

    // ─────────────────────────────────────────────────────────────
    // POST /api/board/upload  ── 일반 파일 업로드 (JKMultipartResolver)
    // ─────────────────────────────────────────────────────────────
    @PostMapping("/upload")
    public Map<String, Object> upload(HttpServletRequest request) {
        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> uploaded = new ArrayList<>();

        try (FileUpload fu = new FileUpload(request, DextUploadConfig.createEnvironment())) {
            List<FileItem> items = fu.getFileItems();
            if (items.isEmpty()) {
                result.put("success", false);
                result.put("error", "전송된 파일이 없습니다.");
                return result;
            }
            for (FileItem item : items) {
                if (item.isEmpty()) continue;
                item.save();
                String fileId = newId();
                saveMeta(fileId, item, null, null);
                uploaded.add(Map.of("fileId", fileId, "originalName", item.getFilename(), "size", item.getFileSize()));
            }
            result.put("success", true);
            result.put("files", uploaded);
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
        }
        return result;
    }

    // ─────────────────────────────────────────────────────────────
    // POST /api/board/upload-x5  ── DEXTUpload X5 일반 업로드 (ORAF)
    //
    // JKSpringExtensionUploadFilter → Done 시에만 컨트롤러 도달
    // DEXTUploadX5ListArgumentResolver 로 파라미터 바인딩
    //
    // 응답: text/plain, 줄바꿈 구분, 한 줄 = 파일 1개
    //   성공: fileId;originalName;size
    //   실패: ERROR;오류메시지;0
    // ─────────────────────────────────────────────────────────────
    @PostMapping(value = "/upload-x5", produces = "text/plain;charset=UTF-8")
    public String uploadX5(DEXTUploadX5List list) {
        List<String> results = new ArrayList<>();

        for (DEXTUploadX5Item x5item : list) {
            try {
                FileItem fileItem = (FileItem) x5item.getFileData();
                if (fileItem.isEmpty()) continue;

                fileItem.save();

                String fileId = newId();
                saveMeta(fileId, fileItem, x5item.getControlId(), x5item.getUniqueId());
                results.add(fileId + ";" + fileItem.getFilename() + ";" + fileItem.getFileSize());
            } catch (Exception e) {
                results.add("ERROR;" + e.getMessage() + ";0");
            }
        }
        return results.isEmpty() ? "ERROR;전송된 파일 없음;0" : String.join("\n", results);
    }

    // ─────────────────────────────────────────────────────────────
    // POST /api/board/upload-x5-ext  ── DEXTUpload X5 대용량 업로드 (EXTS)
    //
    // X5가 파일을 청크 단위로 분할 전송 → JKSpringExtensionUploadFilter 조합
    // → 완성된 파일이 tempRepository에 준비되면 컨트롤러 호출 (파일 1개씩)
    //
    // 응답: text/plain  →  fileId (저장 후 식별자)
    // ─────────────────────────────────────────────────────────────
    @PostMapping(value = "/upload-x5-ext", produces = "text/plain;charset=UTF-8")
    public String uploadX5Extension(DEXTUploadX5Item x5item) {
        try {
            FileItem fileItem = (FileItem) x5item.getFileData();
            if (fileItem.isEmpty()) return "ERROR;파일 없음;0";

            // 같은 파티션이면 copy 대신 move로 처리되어 빠르다
            fileItem.save();

            String fileId = newId();
            saveMeta(fileId, fileItem, x5item.getControlId(), x5item.getUniqueId());
            return fileId + ";" + fileItem.getFilename() + ";" + fileItem.getFileSize();
        } catch (Exception e) {
            return "ERROR;" + e.getMessage() + ";0";
        }
    }

    // ─────────────────────────────────────────────────────────────
    // GET /api/board/files/{fileId}  ── 파일 다운로드
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/files/{fileId}")
    public ModelAndView download(@PathVariable String fileId) {
        Map<String, Object> meta = getMetaOrThrow(fileId);
        File file = new File((String) meta.get("savedPath"));
        if (!file.exists())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "파일이 존재하지 않습니다.");

        JKFileDownloadView view = new JKFileDownloadView(file);
        view.setCharsetName("UTF-8");
        view.setContentDisposition(FileResponseContentDisposition.Attachment);
        view.setAllowingWeakRange(true);
        return new ModelAndView(view);
    }

    // ─────────────────────────────────────────────────────────────
    // GET /api/board/files/{fileId}/info  ── 파일 메타 조회
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/files/{fileId}/info")
    public Map<String, Object> fileInfo(@PathVariable String fileId) {
        Map<String, Object> meta = getMetaOrThrow(fileId);
        return Map.of(
            "fileId",       fileId,
            "originalName", meta.get("originalName"),
            "size",         meta.get("size")
        );
    }

    // ─────────────────────────────────────────────────────────────
    // 내부 헬퍼
    // ─────────────────────────────────────────────────────────────
    public static Map<String, Map<String, Object>> getFileStore() {
        return fileStore;
    }

    private String newId() {
        return String.valueOf(fileIdSeq.getAndIncrement());
    }

    private void saveMeta(String fileId, FileItem item, String controlId, String uniqueId) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("fileId",        fileId);
        meta.put("originalName",  item.getFilename());
        meta.put("savedPath",     item.getLastSavedFilePath());
        meta.put("savedFilename", item.getLastSavedFilename());
        meta.put("size",          item.getFileSize());
        meta.put("contentType",   item.getContentType());
        if (controlId != null) meta.put("controlId", controlId);
        if (uniqueId  != null) meta.put("uniqueId",  uniqueId);
        fileStore.put(fileId, meta);
    }

    private Map<String, Object> getMetaOrThrow(String fileId) {
        Map<String, Object> meta = fileStore.get(fileId);
        if (meta == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "파일을 찾을 수 없습니다.");
        return meta;
    }
}
