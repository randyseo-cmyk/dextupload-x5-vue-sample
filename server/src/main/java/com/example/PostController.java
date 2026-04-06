package com.example;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/posts")
public class PostController {

    private static final Map<String, Post> postStore = new ConcurrentHashMap<>();
    private static final AtomicLong postIdSeq = new AtomicLong(1);

    // ─────────────────────────────────────────────────────────────
    // GET /api/posts?type=notice|general  ── 목록 (최신순)
    // ─────────────────────────────────────────────────────────────
    @GetMapping
    public List<Post> list(@RequestParam(required = false) String type) {
        return postStore.values().stream()
                .filter(p -> type == null || type.equals(p.getType()))
                .sorted(Comparator.comparingLong((Post p) -> Long.parseLong(p.getId())).reversed())
                .collect(Collectors.toList());
    }

    // ─────────────────────────────────────────────────────────────
    // POST /api/posts?type=notice|general  ── 생성
    // body: {title, content, author, fileKeys}
    // ─────────────────────────────────────────────────────────────
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Post create(@RequestParam(required = false) String type,
                       @RequestBody Map<String, Object> body) {
        String resolvedType = (type != null) ? type : (String) body.get("type");
        if (resolvedType == null) resolvedType = "general";

        Post post = new Post();
        post.setId(String.valueOf(postIdSeq.getAndIncrement()));
        post.setType(resolvedType);
        post.setTitle((String) body.getOrDefault("title", ""));
        post.setContent((String) body.getOrDefault("content", ""));
        post.setAuthor((String) body.getOrDefault("author", ""));
        post.setCreatedAt(Instant.now().toString());
        post.setFiles(resolveFileKeys((String) body.get("fileKeys")));

        postStore.put(post.getId(), post);
        return post;
    }

    // ─────────────────────────────────────────────────────────────
    // GET /api/posts/{id}  ── 단건 조회
    // ─────────────────────────────────────────────────────────────
    @GetMapping("/{id}")
    public Post get(@PathVariable String id) {
        return getPostOrThrow(id);
    }

    // ─────────────────────────────────────────────────────────────
    // PUT /api/posts/{id}  ── 수정
    // body: {title, content, author, fileKeys, deleteFileKeys}
    // ─────────────────────────────────────────────────────────────
    @PutMapping("/{id}")
    public Post update(@PathVariable String id,
                       @RequestBody Map<String, Object> body) {
        Post post = getPostOrThrow(id);

        if (body.containsKey("title"))   post.setTitle((String) body.get("title"));
        if (body.containsKey("content")) post.setContent((String) body.get("content"));
        if (body.containsKey("author"))  post.setAuthor((String) body.get("author"));

        // 삭제할 파일 키 처리
        String deleteFileKeys = (String) body.get("deleteFileKeys");
        if (deleteFileKeys != null && !deleteFileKeys.isBlank()) {
            Set<String> toDelete = Set.of(deleteFileKeys.split(";"));
            post.getFiles().removeIf(f -> toDelete.contains((String) f.get("fileId")));
        }

        // 추가할 파일 키 처리
        String fileKeys = (String) body.get("fileKeys");
        if (fileKeys != null && !fileKeys.isBlank()) {
            post.getFiles().addAll(resolveFileKeys(fileKeys));
        }

        return post;
    }

    // ─────────────────────────────────────────────────────────────
    // DELETE /api/posts/{id}  ── 삭제
    // ─────────────────────────────────────────────────────────────
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        if (postStore.remove(id) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글을 찾을 수 없습니다.");
        }
    }

    // ─────────────────────────────────────────────────────────────
    // 내부 헬퍼
    // ─────────────────────────────────────────────────────────────
    private Post getPostOrThrow(String id) {
        Post post = postStore.get(id);
        if (post == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글을 찾을 수 없습니다.");
        return post;
    }

    private List<Map<String, Object>> resolveFileKeys(String fileKeys) {
        List<Map<String, Object>> files = new ArrayList<>();
        if (fileKeys == null || fileKeys.isBlank()) return files;

        Map<String, Map<String, Object>> store = BoardController.getFileStore();
        for (String fk : fileKeys.split(";")) {
            String fileId = fk.trim();
            if (fileId.isEmpty()) continue;
            Map<String, Object> meta = store.get(fileId);
            if (meta != null) {
                Map<String, Object> entry = new HashMap<>();
                entry.put("fileId",       fileId);
                entry.put("originalName", meta.get("originalName"));
                entry.put("size",         meta.get("size"));
                files.add(entry);
            }
        }
        return files;
    }

    // ─────────────────────────────────────────────────────────────
    // Post 내부 클래스
    // ─────────────────────────────────────────────────────────────
    public static class Post {
        private String id;
        private String type;
        private String title;
        private String content;
        private String author;
        private String createdAt;
        private List<Map<String, Object>> files = new ArrayList<>();

        public String getId()                          { return id; }
        public void   setId(String id)                 { this.id = id; }
        public String getType()                        { return type; }
        public void   setType(String type)             { this.type = type; }
        public String getTitle()                       { return title; }
        public void   setTitle(String title)           { this.title = title; }
        public String getContent()                     { return content; }
        public void   setContent(String content)       { this.content = content; }
        public String getAuthor()                      { return author; }
        public void   setAuthor(String author)         { this.author = author; }
        public String getCreatedAt()                   { return createdAt; }
        public void   setCreatedAt(String createdAt)   { this.createdAt = createdAt; }
        public List<Map<String, Object>> getFiles()    { return files; }
        public void   setFiles(List<Map<String, Object>> files) { this.files = files; }
    }
}
