# DEXTUpload X5 + JK 연동 개발 가이드

> 대상 독자: 이 프로젝트를 처음 접하는 개발자  
> 프로젝트: `spring-app` (Spring Boot 3.5 + DEXTUpload JK 1.1.0 + X5 4.3.5.0)  
> 최종 수정: 2026-03-29

---

## 목차

1. [아키텍처 개요](#1-아키텍처-개요)
2. [프로젝트 구조](#2-프로젝트-구조)
3. [개발 환경 세팅](#3-개발-환경-세팅)
4. [핵심 개념 이해](#4-핵심-개념-이해)
5. [서버 측 구현 가이드](#5-서버-측-구현-가이드)
6. [클라이언트 측 구현 가이드](#6-클라이언트-측-구현-가이드)
7. [게시판 기능 구현](#7-게시판-기능-구현)
8. [자주 하는 실수 & 해결책](#8-자주-하는-실수--해결책)
9. [확장 가이드](#9-확장-가이드)

---

## 1. 아키텍처 개요

```
┌─────────────────────────────────────────────────────────────────┐
│  브라우저                                                         │
│  ┌─────────────────────────────────────────────────────────┐    │
│  │  DEXTUpload X5 (JavaScript UI 컴포넌트)                  │    │
│  │  - 드래그앤드롭 파일 선택                                  │    │
│  │  - ORAF: 일반 다중 업로드                                 │    │
│  │  - EXTS: 청크 분할 대용량 업로드                           │    │
│  │  - 가상 파일로 기존 파일 표시 + 다운로드                    │    │
│  └──────────────┬────────────────────────────────────────┘    │
└─────────────────│───────────────────────────────────────────────┘
                  │ HTTP (multipart/form-data)
                  ▼
┌─────────────────────────────────────────────────────────────────┐
│  Spring Boot 서버 (:8080)                                        │
│                                                                   │
│  ① JKSpringExtensionUploadFilter  ← ORAF/EXTS 요청 전처리        │
│     - Preparing/Attaching: 필터가 직접 응답 (컨트롤러 미도달)      │
│     - Done: chain.doFilter() → 컨트롤러 호출                     │
│                                                                   │
│  ② JKMultipartResolver            ← 일반 multipart 파싱          │
│                                                                   │
│  ③ BoardController                ← 파일 저장/다운로드 API        │
│  ④ PostController                 ← 게시글 CRUD API               │
│                                                                   │
│  DEXTUpload JK (dextuploadjk-1.1.0.jar)                         │
│  - FileUpload: multipart 파싱                                     │
│  - FileItem: 파일 저장(save), 메타 조회                            │
│  - JKFileDownloadView: 다운로드 응답                              │
└───────────────────────────────┬─────────────────────────────────┘
                                │
              ┌─────────────────┴──────────────┐
              │  files/                         │
              │  ├── temp/   (업로드 임시)        │
              │  └── store/  (최종 저장)          │
              └────────────────────────────────┘
```

### 업로드 방식 비교

| 구분 | ORAF | EXTS |
|------|------|------|
| 전송 방식 | 파일 전체를 한 번에 전송 | 파일을 10MB 청크로 분할 전송 |
| 컨트롤러 파라미터 | `DEXTUploadX5List` | `DEXTUploadX5Item` |
| 호출 횟수 | 1회 (전체 파일) | N회 (파일 1개당 1회) |
| 용도 | 일반 첨부파일 (공지사항) | 대용량 파일 (일반게시판) |
| 2GB 초과 가능 | ❌ | ✅ |

---

## 2. 프로젝트 구조

```
spring-app/
│
├── src/main/java/com/jake/springapp/
│   │
│   ├── SpringAppApplication.java       # 진입점
│   ├── BoardController.java            # 파일 업로드/다운로드 API
│   ├── PostController.java             # 게시글 CRUD API
│   ├── HelloController.java            # ping/health
│   │
│   ├── dx5/                            # X5 연동용 VO/Resolver (라이브러리 미포함)
│   │   ├── DEXTUploadX5Item.java           # 파일 1개 + 메타 VO
│   │   ├── DEXTUploadX5List.java           # ArrayList<DEXTUploadX5Item>
│   │   ├── DEXTUploadX5ListArgumentResolver.java  # ORAF용
│   │   └── DEXTUploadX5ItemArgumentResolver.java  # EXTS용
│   │
│   └── config/
│       ├── DextUploadConfig.java       # JK 설정, 필터, ArgumentResolver 등록
│       └── WebConfig.java              # CORS, 정적 파일 서빙
│
├── src/main/resources/
│   └── application.properties
│
├── files/                              # 빌드와 무관한 런타임 파일
│   ├── temp/                           # 업로드 임시 파일
│   ├── store/                          # 최종 저장 파일
│   └── web/                            # 정적 HTML 서빙 루트 (재빌드 불필요)
│       ├── index.html                  # 메인 홈
│       ├── notice/index.html           # 공지사항 페이지
│       ├── general/index.html          # 일반게시판 페이지
│       ├── board/index.html            # 업로드 테스트 페이지
│       └── dx5/                        # X5 JS 라이브러리 (ZIP에서 복사)
│           ├── dextuploadx5-configuration.js
│           ├── dextuploadx5.js
│           └── module/, assets/, res/
│
├── license/
│   └── dextuploadjk.config             # JK 서버 라이선스 파일
│
└── pom.xml
```

---

## 3. 개발 환경 세팅

### 3-1. 사전 요구사항

| 항목 | 버전 |
|------|------|
| Java | 21 이상 |
| Spring Boot | 3.5.0 |
| Maven | 3.6 이상 |

### 3-2. dextuploadjk 라이브러리 로컬 설치

Maven Central에 없으므로 수동으로 로컬 저장소에 등록해야 한다.

```bash
# 1) dextuploadjk 코어 등록
mvn install:install-file \
  -Dfile=dextuploadjk-1.1.0.jar \
  -DgroupId=dextsolution \
  -DartifactId=dextuploadjk \
  -Dversion=1.1.0 \
  -Dpackaging=jar

# 2) dextuploadjk-spring 등록
mvn install:install-file \
  -Dfile=dextuploadjk-spring-1.1.0.jar \
  -DgroupId=dextsolution \
  -DartifactId=dextuploadjk-spring \
  -Dversion=1.1.0 \
  -Dpackaging=jar
```

### 3-3. pom.xml 의존성

```xml
<dependency>
    <groupId>dextsolution</groupId>
    <artifactId>dextuploadjk</artifactId>
    <version>1.1.0</version>
</dependency>
<dependency>
    <groupId>dextsolution</groupId>
    <artifactId>dextuploadjk-spring</artifactId>
    <version>1.1.0</version>
</dependency>
<dependency>
    <groupId>commons-codec</groupId>
    <artifactId>commons-codec</artifactId>
</dependency>
```

### 3-4. X5 JS 라이브러리 배치

dextuploadx5 ZIP을 압축 해제하고 `dx5/` 폴더 전체를 `files/web/dx5/`에 복사한다.

```bash
unzip dextuploadx5-4.3.5.0.zip -d /tmp/x5
cp -r /tmp/x5/dx5/* /path/to/spring-app/files/web/dx5/
```

### 3-5. 필수 설정 — application.properties

```properties
# ⚠️ 반드시 false — JKMultipartResolver가 multipart를 처리한다
# Spring이 스트림을 먼저 소비하면 JK가 파일을 읽지 못한다
spring.servlet.multipart.enabled=false
```

### 3-6. 빌드 및 실행

```bash
cd spring-app
mvn clean package -DskipTests
nohup java -jar target/spring-app-0.0.1-SNAPSHOT.jar > /tmp/spring-app.log 2>&1 &

# 헬스체크
curl http://localhost:8080/actuator/health
```

---

## 4. 핵심 개념 이해

### 4-1. JKSpringExtensionUploadFilter 동작 원리

X5가 파일을 전송할 때는 **3단계**를 거친다.

```
클라이언트(X5)                   서버(필터)              컨트롤러
     │                               │                      │
     │── Preparing 요청 ────────────>│                      │
     │<── 준비 완료 응답 ─────────────│ (컨트롤러 미도달)      │
     │                               │                      │
     │── Attaching 요청(청크 전송) ──>│                      │
     │<── 진행 상태 응답 ─────────────│ (컨트롤러 미도달)      │
     │                               │                      │
     │── Done 요청 ──────────────────>│                      │
     │                               │── chain.doFilter ───>│
     │                               │                      │ 파일 저장
     │<────────────────── 최종 응답 ──────────────────────────│
```

따라서 **컨트롤러는 Done 단계에서만 호출**된다. 이 시점에 `tempRepository`에 완성된 파일이 존재하며, `FileItem.save()`로 `defaultRepository`로 이동(또는 복사)한다.

### 4-2. FileItem — 파일 저장의 핵심 인터페이스

`DEXTUploadX5Item.getFileData()`가 반환하는 `MultipartFile`은 내부적으로 `JKMultipartFile`이며, 이는 `FileItem` 인터페이스도 구현한다. 따라서 `(FileItem)` 캐스팅이 가능하다.

```java
// ✅ JKMultipartResolver 경로에서만 캐스팅 가능
FileItem fileItem = (FileItem) x5item.getFileData();

// 주요 메서드
fileItem.save();                    // defaultRepository에 저장
fileItem.save("/path/to/dir");      // 지정 경로에 저장
fileItem.getLastSavedFilePath();    // 저장된 전체 경로
fileItem.getLastSavedFilename();    // 저장된 파일명 (중복 시 suffix 추가)
fileItem.getFilename();             // 원본 파일명
fileItem.getFileSize();             // 파일 크기 (bytes)
fileItem.getContentType();          // MIME 타입
fileItem.isEmpty();                 // 파일 없음 여부
```

### 4-3. 정적 파일 서빙 구조

이 프로젝트는 `frontend-maven-plugin`이 빌드 시 `src/main/resources/static/`을 덮어쓴다. 그래서 HTML을 `static/`에 넣으면 빌드마다 사라진다.

**해결책**: `files/web/` 외부 경로를 `ResourceHandler`로 서빙 → HTML 수정 시 재빌드 불필요.

```java
// WebConfig.java
registry.addResourceHandler("/notice/**")
        .addResourceLocations("file:/path/to/files/web/notice/");
```

---

## 5. 서버 측 구현 가이드

### 5-1. DextUploadConfig.java — 전체 설정 허브

```java
@Configuration
public class DextUploadConfig implements WebMvcConfigurer {

    // ① 공통 Environment (경로, 허용 확장자, 용량 제한)
    public static Environment createEnvironment() {
        Environment env = new Environment();
        env.setTempRepository(TEMP_REPO);       // 임시 저장 경로
        env.setDefaultRepository(STORE_REPO);   // 최종 저장 경로
        env.setLicenseFilePath(LICENSE);         // 라이선스 파일 경로
        env.setAutoMakingDirectory(true);        // 디렉터리 자동 생성
        env.setMaxFileSize(1024L * 1024 * 20);   // 개별 파일 20MB
        env.setMaxTotalSize(1024L * 1024 * 200); // 총 200MB
        env.setWhiteExtensions("jpg,pdf,zip..."); // 허용 확장자 화이트리스트
        return env;
    }

    // ② 일반 업로드용 JKMultipartResolver
    //    → Spring의 기본 StandardServletMultipartResolver를 대체한다
    @Bean(name = "multipartResolver")
    public MultipartResolver multipartResolver(ServletContext context) {
        JKMultipartResolver rs = new JKMultipartResolver();
        rs.setEnvironment(createEnvironment());
        return rs;
    }

    // ③ ArgumentResolver 등록 (ORAF/EXTS 파라미터 바인딩)
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new DEXTUploadX5ItemArgumentResolver()); // EXTS: 파일 1개
        resolvers.add(new DEXTUploadX5ListArgumentResolver()); // ORAF: 파일 목록
    }

    // ④ X5 Extension 필터 (Preparing/Attaching/Done 처리)
    @Bean
    public FilterRegistrationBean<JKSpringExtensionUploadFilter> x5UploadFilter() {
        FilterRegistrationBean<JKSpringExtensionUploadFilter> fb = new FilterRegistrationBean<>();
        // 필터 환경 설정
        fb.addInitParameter("tempRepository", TEMP_REPO);
        fb.addInitParameter("defaultRepository", STORE_REPO);
        fb.addInitParameter("licenseFilePath", LICENSE);
        fb.addInitParameter("autoMakingDirectory", "true");
        fb.addInitParameter("enableCleaner", "true");       // 임시 파일 자동 정리
        fb.addInitParameter("whiteExtension", WHITE_EXT);
        fb.setFilter(new JKSpringExtensionUploadFilter());
        fb.setDispatcherTypes(DispatcherType.REQUEST);
        // 이 필터가 동작할 URL 패턴 (ORAF + EXTS 모두 등록)
        fb.addUrlPatterns("/api/board/upload-x5", "/api/board/upload-x5-ext");
        return fb;
    }
}
```

### 5-2. VO/Resolver 클래스 (dx5 패키지)

> 이 클래스들은 **라이브러리에 포함되지 않는다**. 공식 샘플을 참고해 직접 작성해야 한다.

**DEXTUploadX5Item.java** — 파일 1개의 데이터를 담는 VO

```java
public class DEXTUploadX5Item {
    private String controlId;   // X5 컴포넌트 ID (다중 컴포넌트 구분용)
    private String uniqueId;    // 파일 항목 고유 ID
    private String folder;      // 폴더 업로드 시 하위 폴더 경로
    private String metaData;    // 커스텀 메타데이터 문자열
    private String exifData;    // 이미지 EXIF 데이터 문자열
    private MultipartFile file; // 실제 파일 (JKMultipartFile → FileItem 캐스팅 가능)
    // getter/setter 생략
}
```

**DEXTUploadX5ListArgumentResolver.java** — ORAF 파라미터 바인딩

X5가 전송하는 `DEXTUploadX5_FileData`, `DEXTUploadX5_ControlId` 등의 form 파라미터를 `DEXTUploadX5List`로 조립한다.

```java
public class DEXTUploadX5ListArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == DEXTUploadX5List.class;
    }

    @Override
    public Object resolveArgument(...) throws Exception {
        AbstractMultipartHttpServletRequest req =
            webRequest.getNativeRequest(AbstractMultipartHttpServletRequest.class);

        DEXTUploadX5List list = new DEXTUploadX5List();
        if (req == null) return list;

        List<MultipartFile> files = req.getFiles("DEXTUploadX5_FileData");
        if (files == null || files.isEmpty()) return list;

        String[] controlIds = req.getParameterValues("DEXTUploadX5_ControlId");
        // ... 파일 수만큼 DEXTUploadX5Item 생성 후 list에 추가
        // ⚠️ 배열 null/범위 초과 안전 처리 필수 (safe() 헬퍼 사용)
        return list;
    }

    private String safe(String[] arr, int i) {
        if (arr == null || i >= arr.length) return "";
        return arr[i] != null ? arr[i] : "";
    }
}
```

**DEXTUploadX5ItemArgumentResolver.java** — EXTS 파라미터 바인딩 (파일 1개)

```java
// EXTS는 파일 1개씩 전송하므로 List가 아닌 단일 Item으로 받는다
public class DEXTUploadX5ItemArgumentResolver implements HandlerMethodArgumentResolver {
    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == DEXTUploadX5Item.class;
    }
    @Override
    public Object resolveArgument(...) throws Exception {
        AbstractMultipartHttpServletRequest req = ...;
        DEXTUploadX5Item item = new DEXTUploadX5Item();
        item.setControlId(req.getParameter("DEXTUploadX5_ControlId"));
        item.setFileData(req.getFile("DEXTUploadX5_FileData")); // 단일 파일
        return item;
    }
}
```

### 5-3. BoardController.java — 업로드/다운로드 API

**ORAF 업로드** (`POST /api/board/upload-x5`)

```java
@PostMapping(value = "/upload-x5", produces = "text/plain;charset=UTF-8")
public String uploadX5(DEXTUploadX5List list) {
    List<String> results = new ArrayList<>();

    for (DEXTUploadX5Item x5item : list) {
        // 1. FileItem으로 캐스팅 (JKMultipartFile이 FileItem을 구현)
        FileItem fileItem = (FileItem) x5item.getFileData();
        if (fileItem.isEmpty()) continue;

        // 2. defaultRepository(store/)에 저장
        fileItem.save();

        // 3. 메타 저장 후 응답에 fileId 추가
        String fileId = newId();
        saveMeta(fileId, fileItem, x5item.getControlId(), x5item.getUniqueId());
        results.add(fileId + ";" + fileItem.getFilename() + ";" + fileItem.getFileSize());
    }

    // 응답: "1;report.pdf;204800\n2;image.jpg;512000"
    return String.join("\n", results);
}
```

**EXTS 업로드** (`POST /api/board/upload-x5-ext`)

```java
@PostMapping(value = "/upload-x5-ext", produces = "text/plain;charset=UTF-8")
public String uploadX5Extension(DEXTUploadX5Item x5item) {
    // 필터가 모든 청크를 조립한 뒤 완성된 파일로 전달
    FileItem fileItem = (FileItem) x5item.getFileData();
    if (fileItem.isEmpty()) return "ERROR;파일 없음;0";

    fileItem.save(); // temp → store (같은 파티션이면 이동, 다른 파티션이면 복사)

    String fileId = newId();
    saveMeta(fileId, fileItem, x5item.getControlId(), x5item.getUniqueId());

    // 응답: "3;large-video.mp4;2147483648"
    return fileId + ";" + fileItem.getFilename() + ";" + fileItem.getFileSize();
}
```

**다운로드** (`GET /api/board/files/{fileId}`)

```java
@GetMapping("/files/{fileId}")
public ModelAndView download(@PathVariable String fileId) {
    Map<String, Object> meta = getMetaOrThrow(fileId);
    File file = new File((String) meta.get("savedPath"));

    JKFileDownloadView view = new JKFileDownloadView(file);
    view.setCharsetName("UTF-8");
    // Attachment: 다운로드 / Inline: 브라우저 미리보기
    view.setContentDisposition(FileResponseContentDisposition.Attachment);
    view.setAllowingWeakRange(true); // Range 헤더 지원 (이어받기)

    return new ModelAndView(view);
}
```

**파일 메타 저장 구조** (현재 인메모리, 실서비스는 DB 사용)

```java
// fileStore: ConcurrentHashMap<fileId, 메타Map>
private void saveMeta(String fileId, FileItem item, ...) {
    Map<String, Object> meta = new HashMap<>();
    meta.put("fileId",        fileId);
    meta.put("originalName",  item.getFilename());       // 원본 파일명
    meta.put("savedPath",     item.getLastSavedFilePath()); // 저장된 절대경로
    meta.put("savedFilename", item.getLastSavedFilename()); // 실제 저장 파일명 (중복 처리됨)
    meta.put("size",          item.getFileSize());
    meta.put("contentType",   item.getContentType());
    fileStore.put(fileId, meta);
}
```

### 5-4. PostController.java — 게시글 CRUD

파일 첨부 연동의 핵심: `fileKeys`로 전달된 fileId를 `BoardController.getFileStore()`에서 조회해 게시글에 연결한다.

```java
// POST /api/posts?type=notice|general
@PostMapping
@ResponseStatus(HttpStatus.CREATED)
public Post create(@RequestParam String type, @RequestBody Map<String, Object> body) {
    Post post = new Post();
    post.setTitle((String) body.get("title"));
    post.setContent((String) body.get("content"));
    post.setAuthor((String) body.get("author"));
    post.setCreatedAt(Instant.now().toString());

    // fileKeys: "1;2;3" 형식으로 전달된 fileId들을 파일 메타로 변환
    post.setFiles(resolveFileKeys((String) body.get("fileKeys")));

    postStore.put(post.getId(), post);
    return post;
}

private List<Map<String, Object>> resolveFileKeys(String fileKeys) {
    List<Map<String, Object>> files = new ArrayList<>();
    if (fileKeys == null || fileKeys.isBlank()) return files;

    Map<String, Map<String, Object>> store = BoardController.getFileStore();
    for (String fileId : fileKeys.split(";")) {
        Map<String, Object> meta = store.get(fileId.trim());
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
```

> **실서비스 전환 시**: `ConcurrentHashMap` 인메모리 저장소를 DB(JPA Repository 등)로 교체해야 한다. 서버 재시작 시 데이터가 초기화된다.

---

## 6. 클라이언트 측 구현 가이드

### 6-1. X5 라이브러리 설정

```js
// dextuploadx5-configuration.js — 라이브러리 로드 전에 반드시 먼저 로드
(function (win) {
    win.dextuploadx5Configuration = {
        authkey: "발급받은 인증키",
        productPath: location.origin + "/dx5/", // X5 JS 파일 경로 (절대 URL)
    };
})(window);
```

```html
<!-- 로드 순서 중요 -->
<script src="/dx5/dextuploadx5-configuration.js"></script>
<script src="/dx5/dextuploadx5.js"></script>
```

### 6-2. 컴포넌트 생성

```html
<!-- 마운트 컨테이너 -->
<div id="dx5-container" style="min-height:200px;"></div>
<button id="btn-add">파일 추가</button>
```

```js
dx5.create({
    id       : 'dx5-write',       // 컴포넌트 고유 ID (페이지 내 유일해야 함)
    parentId : 'dx5-container',   // 마운트할 div ID
    btnFile  : 'btn-add'          // 클릭 시 파일 선택창이 열리는 버튼 ID
});
```

### 6-3. ORAF 업로드 설정

```js
function onDX5Created(id) {
    if (id !== 'dx5-notice-write') return;
    dx5.get(id).setUploadURL(dx5.canonicalize('/api/board/upload-x5'));
    // dx5.canonicalize: 상대 경로를 현재 호스트 기반 절대 URL로 변환
}
```

### 6-4. EXTS 업로드 설정

```js
function onDX5Created(id) {
    if (id !== 'dx5-general-write') return;
    var dx = dx5.get(id);
    dx.setUploadURL(dx5.canonicalize('/api/board/upload-x5-ext'));
    dx.setUploadMode('EXTS');                  // 대용량 모드 활성화
    dx.setUploadBlockSize(10 * 1024 * 1024);   // 청크 크기 10MB
}
```

### 6-5. 저장 버튼 → 자동 업로드 → 글 저장 패턴

**핵심 흐름**: 저장 버튼 클릭 → 파일 있으면 `upload()` → `onDX5UploadCompleted` 콜백 → `_doSave()`

```js
var _uploadedKeys = []; // 이번 세션 업로드된 fileId 목록

// 1. 저장 버튼 클릭
function submitPost() {
    var title = document.getElementById('f-title').value.trim();
    if (!title) { alert('제목을 입력하세요.'); return; }

    var dx = dx5.get('dx5-write');
    if (dx && dx.hasUploadableItems()) {
        // 파일 있음 → 업로드 먼저
        document.getElementById('btn-submit').disabled = true; // 중복 클릭 방지
        dx.upload('AUTO'); // 모든 파일 자동 업로드
    } else {
        _doSave(); // 파일 없음 → 바로 저장
    }
}

// 2. 업로드 완료 콜백
function onDX5UploadCompleted(id) {
    if (id !== 'dx5-write') return;

    // ORAF: responses[0]에 모든 파일이 줄바꿈 구분으로 포함
    var lines = (dx5.get(id).getResponses()[0] || '').split('\n');
    lines.forEach(function(line) {
        var p = line.split(';');
        // p[0]=fileId, p[1]=originalName, p[2]=size
        if (p[0] !== 'ERROR' && p.length >= 2) _uploadedKeys.push(p[0]);
    });

    _doSave(); // 글 저장
}

// EXTS용 (파일마다 responses 배열에 1개씩 추가)
function onDX5UploadCompleted(id) {
    if (id !== 'dx5-exts-write') return;
    dx5.get(id).getResponses().forEach(function(resp) {
        var p = (resp || '').split(';');
        if (p[0] !== 'ERROR') _uploadedKeys.push(p[0]);
    });
    _doSave();
}

// 3. 실제 글 저장
function _doSave() {
    document.getElementById('btn-submit').disabled = false;
    fetch('/api/posts?type=notice', {
        method  : 'POST',
        headers : { 'Content-Type': 'application/json' },
        body    : JSON.stringify({
            title   : document.getElementById('f-title').value.trim(),
            content : document.getElementById('f-content').value.trim(),
            author  : document.getElementById('f-author').value.trim(),
            fileKeys: _uploadedKeys.join(';') // "1;2;3"
        })
    })
    .then(function(r) { if (!r.ok) throw new Error(r.status); return r.json(); })
    .then(function() { location.reload(); })
    .catch(function(e) { alert('저장 실패: ' + e.message); });
}
```

### 6-6. 모달에서 컴포넌트 재초기화

> ⚠️ **중요**: `removeAll()` 대신 반드시 `destroy → create` 재생성을 사용하라.  
> `removeAll()`은 업로드 완료된 항목을 제거하지 못해 이전 파일이 다음 글쓰기에 잔류한다.

```js
function openWriteModal() {
    _uploadedKeys = []; // 업로드 키 초기화

    // ✅ 올바른 방법: 파괴 후 재생성
    try { dx5.destroy('dx5-write'); } catch(e) { /* 최초 실행 시 무시 */ }
    document.getElementById('dx5-container').innerHTML = ''; // DOM 완전 초기화
    dx5.create({ id: 'dx5-write', parentId: 'dx5-container', btnFile: 'btn-add' });
    // onDX5Created 콜백에서 setUploadURL 등 재설정됨

    openModal('write-modal');
}
```

### 6-7. 기존 파일 뷰 컴포넌트 (상세/수정 화면)

저장된 파일을 X5 UI로 표시할 때는 **가상 파일(Virtual File)**을 사용한다.  
`onDX5Created` 콜백 시점에 가상 파일을 등록해야 한다.

```js
var _pendingVfiles = null; // onDX5Created 전 가상 파일 대기열

// 뷰 컴포넌트 초기화
function _reinitView(containerId, dx5Id, files) {
    try { dx5.destroy(dx5Id); } catch(e) {}
    document.getElementById(containerId).innerHTML = '';
    if (!files || !files.length) return;

    _pendingVfiles = files; // onDX5Created에서 소비
    dx5.create({ id: dx5Id, parentId: containerId }); // btnFile 없음 (뷰 전용)
}

function onDX5Created(id) {
    if (id !== 'dx5-view-detail') return;
    if (!_pendingVfiles) return;

    var dx    = dx5.get(id);
    var vlist = _pendingVfiles;
    _pendingVfiles = null;

    dx.setLimitMultiDownloadSize(300 * 1024 * 1024); // 다중 다운로드 최대 300MB

    vlist.forEach(function(f) {
        dx.addVirtualFile({
            vindex  : f.fileId,           // 고유 식별자
            name    : f.originalName,     // 표시 파일명
            size    : parseInt(f.size) || 0,
            downUrl : dx5.canonicalize('/api/board/files/' + encodeURIComponent(f.fileId)),
            // ⚠️ 'url'이 아닌 'downUrl' — url은 열기(Inline), downUrl은 다운로드(Attachment)
            lock    : true                // true: 삭제 버튼 숨김 (읽기 전용)
        });
    });
}
```

### 6-8. 다운로드 버튼 구현

```js
function doDownload(dx5Id, flag, isMulti) {
    var dx = dx5.get(dx5Id);
    if (!dx) return;
    dx.download(flag, isMulti === true);
}
```

| 버튼 | 코드 | 동작 |
|------|------|------|
| 선택 다운로드 | `dx.download('CHECKED', false)` | 체크된 파일 중 첫 번째 |
| 선택 일괄 다운로드 | `dx.download('CHECKED', true)` | 체크된 파일 모두 동시 |
| 전체 다운로드 | `dx.download('AUTO', true)` | 전체 파일 모두 동시 |

```html
<button onclick="doDownload('dx5-view-detail','CHECKED',false)">선택 다운로드</button>
<button onclick="doDownload('dx5-view-detail','CHECKED',true)">선택 일괄 다운로드</button>
<button onclick="doDownload('dx5-view-detail','AUTO',true)">전체 다운로드</button>
```

### 6-9. 공통 콜백 모음

```js
// 오류 처리
function onDX5Error(id, code, msg) {
    if (code === 'ESVG-00038') return; // "삭제할 대상 없음" — 무시
    alert('[X5 오류] ' + code + '\n' + msg);
}

// 업로드 중단 (사용자가 중단하거나 오류 발생)
function onDX5UploadStopped(id) {
    document.getElementById('btn-submit').disabled = false;
    alert('업로드가 중단되었습니다.');
}

// 진행률 (EXTS 전용)
function onDX5UploadProgress(id, fileId, loaded, total) {
    var pct = total > 0 ? Math.round(loaded / total * 100) : 0;
    document.getElementById('prog-bar').value = pct;
    document.getElementById('prog-pct').textContent = pct + '%';
}
```

---

## 7. 게시판 기능 구현

### 7-1. 글쓰기 전체 흐름 (공지사항 기준)

```
사용자가 "저장" 클릭
    │
    ├─ 유효성 검사 (제목/내용 필수)
    │
    ├─ dx.hasUploadableItems() ?
    │   ├─ YES: dx.upload('AUTO')
    │   │         │
    │   │    onDX5UploadCompleted
    │   │         │
    │   │    _uploadedKeys에 fileId 수집
    │   │         │
    │   │    _doSave()
    │   │
    │   └─ NO: _doSave() 바로 호출
    │
    └─ _doSave()
         POST /api/posts?type=notice
         body: { title, content, author, fileKeys: "1;2;3" }
              │
         PostController.create()
              │
         resolveFileKeys("1;2;3")
              │ fileId로 BoardController.fileStore 조회
         post.files = [{ fileId, originalName, size }, ...]
```

### 7-2. 상세 보기 / 수정 화면 파일 표시

```js
// 상세 보기 API 호출 후 파일 목록을 뷰 컴포넌트에 렌더링
fetch('/api/posts/' + id)
.then(r => r.json())
.then(function(post) {
    if (post.files && post.files.length > 0) {
        document.getElementById('file-section').style.display = 'block';
        _reinitView('dx5-view-container', 'dx5-view-detail', post.files);
        // onDX5Created → addVirtualFile (downUrl 포함)
    }
});
```

---

## 8. 자주 하는 실수 & 해결책

### ❌ 실수 1: Spring multipart를 비활성화하지 않음

```
증상: FileItem 파싱 실패, ClassCastException, 파일이 비어있음
원인: Spring의 StandardServletMultipartResolver가 먼저 스트림을 소비
해결: application.properties에 spring.servlet.multipart.enabled=false 추가
```

### ❌ 실수 2: removeAll()로 컴포넌트 초기화

```
증상: 글쓰기 두 번째부터 이전 업로드 파일이 X5 UI에 남아있음
원인: removeAll()은 업로드 완료 상태 항목을 제거하지 못함
해결: try { dx5.destroy(id); } catch(e) {}
      + container.innerHTML = ''
      + dx5.create(...)
```

### ❌ 실수 3: 가상 파일에 url 속성 사용

```
증상: 다운로드 버튼 클릭 시 동작 없음 또는 미리보기만 열림
원인: url은 Inline(열기) 전용, 다운로드는 downUrl 속성 필요
해결: addVirtualFile({ downUrl: '/api/board/files/...' })
```

### ❌ 실수 4: ESVG-00038 오류 팝업

```
증상: 글쓰기 모달 열 때마다 "삭제할 대상이 없습니다" 팝업
원인: 아이템 없는 상태에서 removeAll() 호출 또는 X5 내부 동작
해결: onDX5Error에서 code === 'ESVG-00038'이면 return
```

### ❌ 실수 5: onDX5Created에서 가상 파일 즉시 추가 실패

```
증상: 상세 보기 시 파일 목록이 표시되지 않음
원인: dx5.create() 비동기 — 생성 전에 addVirtualFile 호출 시 컴포넌트가 없음
해결: _pendingVfiles에 저장 → onDX5Created 콜백에서 소비하는 패턴 사용
```

### ❌ 실수 6: 빌드 후 HTML 파일 사라짐

```
증상: mvn package 이후 게시판 페이지 404
원인: frontend-maven-plugin이 src/main/resources/static/ 덮어씀
해결: HTML을 files/web/ 외부 경로에 두고 WebConfig.addResourceHandlers로 서빙
```

---

## 9. 확장 가이드

### 9-1. 파일 메타 DB 연동

현재 `fileStore`는 `ConcurrentHashMap` (인메모리). 실서비스 전환 시:

```java
// 1. 엔티티 생성
@Entity
public class UploadedFile {
    @Id private String fileId;
    private String originalName;
    private String savedPath;
    private long size;
    // ...
}

// 2. Repository 주입
@Autowired
private UploadedFileRepository fileRepo;

// 3. saveMeta 교체
private void saveMeta(String fileId, FileItem item, ...) {
    UploadedFile entity = new UploadedFile();
    entity.setFileId(fileId);
    entity.setOriginalName(item.getFilename());
    entity.setSavedPath(item.getLastSavedFilePath());
    entity.setSize(item.getFileSize());
    fileRepo.save(entity);
}

// 4. BoardController.getFileStore() 제거, PostController도 Repository로 조회
```

### 9-2. 허용 파일 확장자 변경

`DextUploadConfig.WHITE_EXT` 상수 수정:

```java
public static final String WHITE_EXT =
    "jpg,jpeg,gif,png,pdf,txt,zip,hwp,xlsx"; // 필요한 확장자만
```

### 9-3. 파일 크기 제한 변경

```java
env.setMaxFileSize(1024L * 1024 * 50);    // 개별 파일 50MB
env.setMaxTotalSize(1024L * 1024 * 500);  // 총 500MB
```

### 9-4. 새 게시판 페이지 추가

1. `files/web/new-board/index.html` 생성 (notice 또는 general 복사 후 수정)
2. `WebConfig.addResourceHandlers`에 경로 추가:
   ```java
   registry.addResourceHandler("/new-board/**")
           .addResourceLocations(WEB_ROOT + "new-board/");
   ```
3. `PostController`의 `type` 파라미터에 새 타입 값 사용 (`?type=new-board`)

### 9-5. EXTS 청크 크기 조정

네트워크 환경에 따라 최적 청크 크기 조정:

```js
dx.setUploadBlockSize(5  * 1024 * 1024); // 5MB — 느린 네트워크
dx.setUploadBlockSize(10 * 1024 * 1024); // 10MB — 일반 (현재 설정)
dx.setUploadBlockSize(50 * 1024 * 1024); // 50MB — 빠른 내부망
```

---

## 10. Vue 3 + Vite 프론트엔드 가이드

Vanilla JS 버전 외에 **Vue 3 + Vite** 버전이 별도 프로젝트(`~/board-vue`)로 구현되어 있다.

### 프로젝트 생성 및 구조

```bash
npm create vite@latest board-vue -- --template vue
cd board-vue && npm install
```

```
board-vue/
├── index.html                  ← X5 JS 로드 (configuration.js + dextuploadx5.js)
├── vite.config.js              ← 개발 프록시 (/api, /dx5 → :8080)
└── src/
    ├── App.vue                 ← 페이지 라우팅 (home/notice/general)
    ├── style.css               ← 전역 스타일
    ├── composables/
    │   ├── useDx5.js           ← X5 라이프사이클 관리 composable
    │   └── useApi.js           ← 게시글 CRUD fetch composable
    ├── components/
    │   ├── AppNav.vue          ← 상단 네비게이션
    │   ├── PostTable.vue       ← 게시글 목록 테이블
    │   ├── WriteModal.vue      ← 작성/수정 모달 (통합 파일 관리)
    │   └── DetailModal.vue     ← 상세보기 + 파일 뷰 + 다운로드
    └── views/
        ├── HomeView.vue        ← 메인 홈
        └── BoardView.vue       ← 공지사항/일반게시판 공통 뷰
```

### vite.config.js — 개발 프록시

```js
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        // ⚠️ X5 인증키가 :8080 기준 발급 — Origin 헤더 교체로 403 방지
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

### X5 로드 (index.html)

```html
<!-- type="module" 없이 글로벌 스크립트로 로드 — Vue 번들과 분리 -->
<script src="/dx5/dextuploadx5-configuration.js"></script>
<script src="/dx5/dextuploadx5.js"></script>
```

### useDx5.js — Vue 핵심 composable

X5는 전역 콜백(`window.onDX5Created` 등)을 사용하므로 composable에서 등록/정리를 담당한다.

```js
export function useDx5({ writeId, uploadUrl, mode, onUploaded, onStopped }) {

  // 전역 콜백 등록 (컴포넌트 생성 시 1회)
  window.onDX5Created = (id) => {
    if (id !== writeId) return
    const dx = window.dx5.get(id)
    dx.setUploadURL(window.dx5.canonicalize(uploadUrl))
    if (mode === 'EXTS') {
      dx.setUploadMode('EXTS')
      dx.setUploadBlockSize(10 * 1024 * 1024)
    }
    // 기존 파일 가상파일로 등록 (수정 모드)
    if (_pendingVfiles) {
      _pendingVfiles.forEach(f => dx.addVirtualFile({
        vindex: f.fileId, name: f.originalName, size: f.size,
        downUrl: dx5.canonicalize(`/api/board/files/${f.fileId}`),
        lock: false   // 수정 모드: 삭제 가능
      }))
      _pendingVfiles = null
    }
  }

  window.onDX5UploadCompleted = (id) => {
    if (id !== writeId) return
    const newKeys = /* getResponses() 파싱 */ []
    const deletedVindexes = dx5.get(id).getRemovedFiles().map(v => v.vindex)
    onUploaded(newKeys, deletedVindexes)
  }

  // 컴포넌트 초기화 (기존 파일 포함)
  function initWrite(containerId, btnId, existingFiles = []) {
    try { window.dx5.destroy(writeId) } catch(e) {}
    document.getElementById(containerId).innerHTML = ''
    _pendingVfiles = existingFiles.length ? existingFiles : null
    window.dx5.create({ id: writeId, parentId: containerId, btnFile: btnId })
  }

  // 업로드 실행 + 삭제 파일 수집
  function startUpload() {
    const dx = window.dx5.get(writeId)
    if (dx.hasUploadableItems()) { dx.upload('AUTO'); return true }
    // 신규 파일 없음 → 삭제 정보만 수집 후 즉시 onUploaded 호출
    const deletedVindexes = dx.getRemovedFiles().map(v => v.vindex)
    onUploaded([], deletedVindexes)
    return false
  }

  return { initWrite, startUpload, ... }
}
```

### WriteModal.vue — 통합 파일 관리 (수정 모드 핵심)

```vue
<!-- 기존 파일 + 신규 파일을 하나의 X5 컴포넌트로 관리 -->
<div :id="containerId" class="dx5-wrap"></div>
<button :id="addBtnId">파일 추가</button>
<!-- 수정 시 다운로드 버튼 추가 -->

<script setup>
onMounted(async () => {
  await nextTick()
  // 기존 파일(post.files) 전달 → onDX5Created에서 가상파일로 등록
  initWrite(containerId, addBtnId, props.post?.files ?? [])
})

onUnmounted(() => destroyAll())  // 반드시 정리

function submit() {
  // startUpload() → onUploaded(newKeys, deletedVindexes) → _doSave()
  startUpload()
}

async function _doSave() {
  await fetch(`/api/posts/${id}`, {
    body: JSON.stringify({
      ...form,
      fileKeys      : newFileKeys.join(';'),
      deleteFileKeys: deletedKeys.join(';'),  // 삭제된 기존 파일 ID
    })
  })
}
</script>
```

### 수정 모드 파일 관리 흐름

```
수정 모달 열기
  └─ initWrite(containerId, btnId, post.files)
       └─ destroy → innerHTML='' → dx5.create()
            └─ onDX5Created
                 └─ addVirtualFile(기존파일들, lock:false)  ← 삭제 가능

저장 버튼 클릭
  └─ startUpload()
       ├─ 신규 파일 있음: dx.upload('AUTO')
       │    └─ onDX5UploadCompleted
       │         ├─ getResponses() → newKeys
       │         ├─ getRemovedFiles() → deletedVindexes
       │         └─ _doSave(newKeys, deletedVindexes)
       └─ 신규 파일 없음: getRemovedFiles() → _doSave([], deletedVindexes)
```

### Vue 3 핵심 주의사항

| 항목 | 설명 |
|------|------|
| `onMounted` + `nextTick` | DOM 렌더링 후 `dx5.create()` 호출 필요 |
| `onUnmounted` | 반드시 `dx5.destroy()` 호출 — 메모리 누수/충돌 방지 |
| 전역 콜백 | `window.onDX5Created` 등을 composable에서 관리 |
| 상세보기 콜백 래핑 | `origCreated` 저장 후 `id` 분기 처리, 등록 후 원복 |
| `lock: false` | 수정 모드 가상파일 — X 클릭으로 삭제 가능 |
| `lock: true` | 상세보기 가상파일 — 읽기 전용 |

### 실행

```bash
# Spring Boot 먼저 기동 (포트 8080)
cd ~/spring-app && java -jar target/*.jar &

# Vue 개발 서버
cd ~/board-vue && npm run dev
# → http://localhost:5173

# 프로덕션 빌드
cd ~/board-vue && npm run build
# → dist/ 폴더 생성
```

---

*문서 끝*
