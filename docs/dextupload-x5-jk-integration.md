# DEXTUpload X5 + JK 연동 개발 문서

> 작성일: 2026-03-29  
> 프로젝트: `/your/project/spring-app`
> 서버: `your-server` (Linux, x64)

---

## 목차

1. [개요](#1-개요)
2. [환경 구성](#2-환경-구성)
3. [라이브러리 설치](#3-라이브러리-설치)
4. [Spring Boot 서버 설정](#4-spring-boot-서버-설정)
5. [업로드 구현](#5-업로드-구현)
6. [다운로드 구현](#6-다운로드-구현)
7. [프론트엔드 (DEXTUpload X5) 설정](#7-프론트엔드-dextupload-x5-설정)
8. [게시판 구성](#8-게시판-구성)
9. [API 목록](#9-api-목록)
10. [디렉터리 구조](#10-디렉터리-구조)
11. [오류 및 해결책](#11-오류-및-해결책)
12. [프론트엔드 구성](#12-프론트엔드-구성)

---

## 1. 개요

### 제품 구성

| 제품 | 역할 | 버전 |
|------|------|------|
| **DEXTUpload X5** | 클라이언트 (브라우저 파일 업로드 UI) | 4.3.5.0 |
| **DEXTUpload JK** | 서버 (Spring Boot 파일 수신 라이브러리) | 1.1.0 |

### 업로드 방식

| 방식 | 설명 | 용도 |
|------|------|------|
| **ORAF** | 여러 파일을 한 번의 요청으로 전송 | 공지사항 (일반 첨부파일) |
| **EXTS** | 파일을 청크(블록) 단위로 분할 전송 | 일반게시판 (대용량 파일) |

---

## 2. 환경 구성

### 서버 환경

| 항목 | 내용 |
|------|------|
| OS | Linux 6.17.0-19-generic (x64) |
| Java | JDK 21 |
| Spring Boot | 3.5.0 |
| Maven | 3.x |
| 서비스 포트 | 8080 |

### 라이선스 정보

| 항목 | 경로 / 값 |
|------|-----------|
| JK 서버 라이선스 파일 | `/your/project/license/dextuploadjk.config` |
| X5 클라이언트 인증키 | `YOUR_AUTH_KEY_HERE` |

### 파일 저장 경로

| 경로 | 용도 |
|------|------|
| `/your/project/files/temp/` | 업로드 임시 파일 |
| `/your/project/files/store/` | 최종 저장 파일 |
| `/your/project/files/web/` | 정적 HTML/JS 서빙 루트 |
| `/your/project/files/web/dx5/` | X5 JS 라이브러리 |

---

## 3. 라이브러리 설치

### Maven 로컬 저장소 등록

dextuploadjk는 Maven Central에 없으므로 로컬 저장소에 수동 설치한다.

```bash
# dextuploadjk (코어)
mvn install:install-file \
  -Dfile=dextuploadjk-1.1.0.jar \
  -DgroupId=dextsolution \
  -DartifactId=dextuploadjk \
  -Dversion=1.1.0 \
  -Dpackaging=jar

# dextuploadjk-spring (Spring 통합)
mvn install:install-file \
  -Dfile=dextuploadjk-spring-1.1.0.jar \
  -DgroupId=dextsolution \
  -DartifactId=dextuploadjk-spring \
  -Dversion=1.1.0 \
  -Dpackaging=jar
```

설치 경로: `~/.m2/repository/dextsolution/`

### pom.xml 의존성

```xml
<!-- DEXTUploadJK 코어 -->
<dependency>
    <groupId>dextsolution</groupId>
    <artifactId>dextuploadjk</artifactId>
    <version>1.1.0</version>
</dependency>

<!-- DEXTUploadJK Spring 통합 -->
<dependency>
    <groupId>dextsolution</groupId>
    <artifactId>dextuploadjk-spring</artifactId>
    <version>1.1.0</version>
</dependency>

<!-- commons-codec (JK 내부 의존) -->
<dependency>
    <groupId>commons-codec</groupId>
    <artifactId>commons-codec</artifactId>
</dependency>
```

---

## 4. Spring Boot 서버 설정

### application.properties

```properties
spring.application.name=spring-app
server.port=8080

# ⚠️ 반드시 비활성화 — JKMultipartResolver가 multipart를 처리한다
# Spring이 먼저 스트림을 소비하면 JK가 파일을 읽지 못한다
spring.servlet.multipart.enabled=false
```

### DextUploadConfig.java

```java
@Configuration
public class DextUploadConfig implements WebMvcConfigurer {

    public static final String TEMP_REPO  = "/your/project/files/temp";
    public static final String STORE_REPO = "/your/project/files/store";
    public static final String LICENSE    = "/your/project/license/dextuploadjk.config";
    public static final String WHITE_EXT  =
        "jpg,jpeg,gif,png,bmp,webp,doc,xls,ppt,docx,xlsx,pptx,pdf,txt,zip,hwp,mp4,avi,mov";

    /** 공통 Environment 팩토리 */
    public static Environment createEnvironment() {
        Environment env = new Environment();
        env.setTempRepository(TEMP_REPO);
        env.setDefaultRepository(STORE_REPO);
        env.setLicenseFilePath(LICENSE);
        env.setAutoMakingDirectory(true);
        env.setMaxFileSize(1024L * 1024 * 20);    // 20MB
        env.setMaxTotalSize(1024L * 1024 * 200);  // 200MB
        env.setWhiteExtensions(WHITE_EXT);
        return env;
    }

    /** 일반 업로드용 JKMultipartResolver */
    @Bean(name = "multipartResolver")
    public MultipartResolver multipartResolver(ServletContext context) {
        JKMultipartResolver rs = new JKMultipartResolver();
        rs.setEnvironment(createEnvironment());
        return rs;
    }

    /** X5 ORAF/EXTS ArgumentResolver 등록 */
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new DEXTUploadX5ItemArgumentResolver()); // EXTS용 (파일 1개)
        resolvers.add(new DEXTUploadX5ListArgumentResolver()); // ORAF용 (파일 목록)
    }

    /** X5 Extension 필터 (청크 조립 + 진행 상태 응답) */
    @Bean
    public FilterRegistrationBean<JKSpringExtensionUploadFilter> x5UploadFilter() {
        FilterRegistrationBean<JKSpringExtensionUploadFilter> fb = new FilterRegistrationBean<>();
        fb.addInitParameter("tempRepository",      TEMP_REPO);
        fb.addInitParameter("defaultRepository",   STORE_REPO);
        fb.addInitParameter("licenseFilePath",     LICENSE);
        fb.addInitParameter("autoMakingDirectory", "true");
        fb.addInitParameter("enableCleaner",       "true");
        fb.addInitParameter("whiteExtension",      WHITE_EXT);
        fb.setFilter(new JKSpringExtensionUploadFilter());
        fb.setDispatcherTypes(DispatcherType.REQUEST);
        fb.addUrlPatterns("/api/board/upload-x5", "/api/board/upload-x5-ext");
        return fb;
    }
}
```

### WebConfig.java

```java
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private static final String WEB_ROOT = "file:/your/project/files/web/";

    /** CORS 설정 */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins("http://localhost:3000", "http://localhost:8080")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true);
    }

    /**
     * 정적 파일 서빙 — 외부 경로 사용 이유:
     * frontend-maven-plugin이 빌드 시 src/main/resources/static/을 덮어쓰므로
     * files/web/ 외부 경로를 ResourceHandler로 서빙하면 재빌드 없이 즉시 반영된다.
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/dx5/**")    .addResourceLocations(WEB_ROOT + "dx5/");
        registry.addResourceHandler("/board/**")  .addResourceLocations(WEB_ROOT + "board/");
        registry.addResourceHandler("/notice/**") .addResourceLocations(WEB_ROOT + "notice/");
        registry.addResourceHandler("/general/**").addResourceLocations(WEB_ROOT + "general/");
        registry.addResourceHandler("/test/**")   .addResourceLocations(WEB_ROOT);
    }
}
```

---

## 5. 업로드 구현

### VO/Resolver 클래스 (샘플 참고, 라이브러리 미포함)

```
src/main/java/com/jake/springapp/dx5/
├── DEXTUploadX5Item.java               — 파일 1개 + 메타 VO
├── DEXTUploadX5List.java               — ArrayList<DEXTUploadX5Item>
├── DEXTUploadX5ListArgumentResolver.java  — ORAF 파라미터 바인딩
└── DEXTUploadX5ItemArgumentResolver.java  — EXTS 파라미터 바인딩
```

**DEXTUploadX5Item 필드:**

| 필드 | 설명 |
|------|------|
| `fileData` (MultipartFile) | 실제 파일 데이터 → `(FileItem)` 캐스팅 후 `save()` |
| `controlId` | X5 컴포넌트 ID |
| `uniqueId` | 파일 항목 고유 ID |
| `folder` | 저장 하위 폴더 경로 |
| `metaData` | 메타데이터 문자열 |
| `exifData` | EXIF 데이터 문자열 |

**DEXTUploadX5ListArgumentResolver 핵심:**

```java
// AbstractMultipartHttpServletRequest에서 X5 전용 파라미터 추출
List<MultipartFile> files = req.getFiles("DEXTUploadX5_FileData");
String[] controlIds = req.getParameterValues("DEXTUploadX5_ControlId");
// ... 파일 수만큼 DEXTUploadX5Item 생성 후 DEXTUploadX5List에 추가
```

### 5-1. ORAF 업로드 (공지사항)

여러 파일을 **한 번의 HTTP 요청**으로 전송한다.

```java
@PostMapping(value = "/api/board/upload-x5", produces = "text/plain;charset=UTF-8")
public String uploadX5(DEXTUploadX5List list) {
    List<String> results = new ArrayList<>();

    for (DEXTUploadX5Item x5item : list) {
        FileItem fileItem = (FileItem) x5item.getFileData(); // JKMultipartFile 캐스팅
        if (fileItem.isEmpty()) continue;

        fileItem.save(); // defaultRepository(files/store/)에 저장

        String fileId = newId();
        saveMeta(fileId, fileItem, x5item.getControlId(), x5item.getUniqueId());
        results.add(fileId + ";" + fileItem.getFilename() + ";" + fileItem.getFileSize());
    }

    return results.isEmpty() ? "ERROR;전송된 파일 없음;0" : String.join("\n", results);
}
```

**응답 형식:**
```
1;report.pdf;204800
2;image.jpg;512000
```

### 5-2. EXTS 업로드 (일반게시판 — 대용량)

파일을 **청크(10MB) 단위로 분할 전송**한다.  
`JKSpringExtensionUploadFilter`가 Preparing → Attaching → Done 3단계를 처리하고,  
Done 단계(청크 조립 완료)에서만 컨트롤러가 호출된다. 파일 1개당 컨트롤러 1회 호출.

```java
@PostMapping(value = "/api/board/upload-x5-ext", produces = "text/plain;charset=UTF-8")
public String uploadX5Extension(DEXTUploadX5Item x5item) {
    FileItem fileItem = (FileItem) x5item.getFileData();
    if (fileItem.isEmpty()) return "ERROR;파일 없음;0";

    // 임시 파일 위치와 저장 위치가 같은 파티션이면 복사 대신 이동으로 처리되어 빠르다
    fileItem.save();

    String fileId = newId();
    saveMeta(fileId, fileItem, x5item.getControlId(), x5item.getUniqueId());
    return fileId + ";" + fileItem.getFilename() + ";" + fileItem.getFileSize();
}
```

**응답 형식:**
```
3;large-file.zip;2147483648
```

### 5-3. JK 직접 파싱 업로드 (일반)

X5 없이 `FileUpload` 클래스로 직접 multipart 스트림을 파싱한다.

```java
@PostMapping("/api/board/upload")
public Map<String, Object> upload(HttpServletRequest request) {
    try (FileUpload fu = new FileUpload(request, DextUploadConfig.createEnvironment())) {
        for (FileItem item : fu.getFileItems()) {
            if (item.isEmpty()) continue;
            item.save();
            // 메타 저장 ...
        }
    }
}
```

---

## 6. 다운로드 구현

`JKFileDownloadView`를 사용한다. Content-Disposition, Range 헤더 자동 처리.

```java
@GetMapping("/api/board/files/{fileId}")
public ModelAndView download(@PathVariable String fileId) {
    Map<String, Object> meta = fileStore.get(fileId);
    if (meta == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);

    File file = new File((String) meta.get("savedPath"));
    if (!file.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);

    JKFileDownloadView view = new JKFileDownloadView(file);
    view.setCharsetName("UTF-8");
    view.setContentDisposition(FileResponseContentDisposition.Attachment); // 다운로드
    view.setAllowingWeakRange(true); // Range 요청 허용
    return new ModelAndView(view);
}
```

> `FileResponseContentDisposition.Inline`으로 설정하면 브라우저에서 열기(미리보기)로 동작한다.

---

## 7. 프론트엔드 (DEXTUpload X5) 설정

### JS 파일 배치

```
files/web/dx5/
├── dextuploadx5-configuration.js  ← 인증키 + productPath 설정
├── dextuploadx5.js                ← 메인 라이브러리
├── module/                        ← 내부 모듈 (자동 로드)
├── assets/icons/                  ← 파일 타입 아이콘 SVG
├── client/                        ← HD 다운로드 클라이언트 exe
└── res/                           ← 메시지 XML 리소스
```

### dextuploadx5-configuration.js

```js
(function (win) {
    win.dextuploadx5Configuration = {
        authkey: "YOUR_AUTH_KEY_HERE",
        productPath: location.origin + "/dx5/",
    };
})(window);
```

### HTML 로드 순서

```html
<script src="/dx5/dextuploadx5-configuration.js"></script>  <!-- 반드시 먼저 -->
<script src="/dx5/dextuploadx5.js"></script>
```

### 컴포넌트 생성

```js
dx5.create({
    id       : 'dx5-write',          // 고유 ID
    parentId : 'dx5-container',      // 마운트할 div ID
    btnFile  : 'btn-add'             // 파일 추가 버튼 ID
});
```

### ORAF 업로드 설정

```js
function onDX5Created(id) {
    if (id === 'dx5-notice-write') {
        dx5.get(id).setUploadURL(dx5.canonicalize('/api/board/upload-x5'));
    }
}
```

### EXTS 업로드 설정

```js
function onDX5Created(id) {
    if (id === 'dx5-general-write') {
        var dx = dx5.get(id);
        dx.setUploadURL(dx5.canonicalize('/api/board/upload-x5-ext'));
        dx.setUploadMode('EXTS');                  // 대용량 모드
        dx.setUploadBlockSize(10 * 1024 * 1024);   // 10MB 청크
    }
}
```

### 저장 버튼 — 파일 자동 업로드 후 글 저장 흐름

```js
// 저장 버튼 클릭
function submitPost() {
    var dx = dx5.get('dx5-write');
    if (dx && dx.hasUploadableItems()) {
        // 파일 있음 → 업로드 먼저
        document.getElementById('btn-submit').disabled = true;
        dx.upload('AUTO');
    } else {
        // 파일 없음 → 바로 글 저장
        _doSave();
    }
}

// 업로드 완료 → 자동으로 글 저장
function onDX5UploadCompleted(id) {
    var responses = dx5.get(id).getResponses();

    // ORAF: responses[0]에 줄바꿈 구분 다중 파일
    var lines = (responses[0] || '').split('\n');
    lines.forEach(function(line) {
        var p = line.split(';');
        if (p[0] !== 'ERROR') _uploadedKeys.push(p[0]); // fileId 수집
    });

    // EXTS: responses 배열에 파일 1개씩
    // responses.forEach(function(r) { ... })

    _doSave(); // 글 저장 실행
}
```

### 모달 열 때 컴포넌트 재초기화

```js
// ⚠️ removeAll() 대신 반드시 destroy → 재생성
// removeAll()은 업로드 완료된 항목을 제거하지 못해 이전 파일이 잔류하는 버그 발생
function _reinitWrite() {
    try { dx5.destroy('dx5-write'); } catch(e) {}
    document.getElementById('dx5-container').innerHTML = '';
    dx5.create({ id: 'dx5-write', parentId: 'dx5-container', btnFile: 'btn-add' });
}
```

### 기존 파일 뷰 표시 (상세보기 / 수정)

```js
var _pendingVfiles = null;

function _reinitView(containerId, dx5Id, files) {
    try { dx5.destroy(dx5Id); } catch(e) {}
    document.getElementById(containerId).innerHTML = '';
    if (!files || !files.length) return;
    _pendingVfiles = files; // onDX5Created에서 소비
    dx5.create({ id: dx5Id, parentId: containerId });
}

function onDX5Created(id) {
    if (id === 'dx5-view-detail' && _pendingVfiles) {
        var dx    = dx5.get(id);
        var vlist = _pendingVfiles;
        _pendingVfiles = null;
        dx.setLimitMultiDownloadSize(300 * 1024 * 1024);
        vlist.forEach(function(f) {
            dx.addVirtualFile({
                vindex  : f.fileId,
                name    : f.originalName,
                size    : parseInt(f.size) || 0,
                downUrl : dx5.canonicalize('/api/board/files/' + encodeURIComponent(f.fileId)),
                lock    : true  // 삭제 불가 (읽기 전용)
            });
        });
    }
}
```

> ⚠️ 다운로드 URL은 `url`이 아닌 **`downUrl`** 속성을 사용해야 한다.  
> `url` → Inline(미리보기), `downUrl` → Attachment(다운로드)

### 다운로드 버튼

```js
function doDownload(dx5Id, flag, isMulti) {
    var dx = dx5.get(dx5Id);
    if (!dx) return;
    dx.download(flag, isMulti === true);
    // flag: 'AUTO'(전체), 'SELECTED'(선택 1개), 'CHECKED'(체크 1개 or 다중)
    // isMulti: true = 체크된 파일 모두 동시 다운로드
}
```

```html
<button onclick="doDownload('dx5-view-detail','CHECKED',false)">선택 다운로드</button>
<button onclick="doDownload('dx5-view-detail','CHECKED',true)">선택 일괄 다운로드</button>
<button onclick="doDownload('dx5-view-detail','AUTO',true)">전체 다운로드</button>
```

### 공통 콜백

```js
function onDX5Error(id, code, msg) {
    if (code === 'ESVG-00038') return; // 삭제할 대상 없음 — 무시
    alert('[오류] ' + code + '\n' + msg);
}

function onDX5UploadStopped(id) {
    document.getElementById('upload-status').textContent = '⚠️ 업로드 중단';
    document.getElementById('btn-submit').disabled = false;
}

function onDX5UploadProgress(id, fileId, loaded, total) {
    // EXTS 진행률 표시
    var pct = total > 0 ? Math.round(loaded / total * 100) : 0;
    document.getElementById('prog-bar').value = pct;
}
```

---

## 8. 게시판 구성

### 접속 URL

| 페이지 | URL | 업로드 방식 |
|--------|-----|------------|
| 메인 홈 | `http://서버IP:8080/` | — |
| 공지사항 | `http://서버IP:8080/notice/` | ORAF |
| 일반게시판 | `http://서버IP:8080/general/` | EXTS |
| 업로드 테스트 | `http://서버IP:8080/board/` | ORAF + EXTS |

### 게시판 API (PostController)

| 메서드 | URL | 설명 |
|--------|-----|------|
| GET | `/api/posts?type=notice` | 공지사항 목록 |
| GET | `/api/posts?type=general` | 일반게시판 목록 |
| POST | `/api/posts?type=notice\|general` | 글 등록 |
| GET | `/api/posts/{id}` | 글 상세 조회 |
| PUT | `/api/posts/{id}` | 글 수정 |
| DELETE | `/api/posts/{id}` | 글 삭제 |

**Request Body (등록/수정):**
```json
{
    "title": "제목",
    "content": "내용",
    "author": "작성자",
    "fileKeys": "1;2;3"
}
```

`fileKeys`: 업로드된 fileId를 `;` 구분으로 전달. BoardController의 fileStore에서 메타 조회하여 글에 연결.

### 화면 기능

| 기능 | 공지사항 | 일반게시판 |
|------|----------|-----------|
| 글쓰기 | ✅ | ✅ |
| 수정 | ✅ | ✅ |
| 삭제 | ✅ | ✅ |
| 상세보기 | ✅ | ✅ |
| 파일 첨부 (글 등록 시 자동 업로드) | ✅ ORAF | ✅ EXTS |
| 상세보기 기존 파일 X5 UI 표시 | ✅ | ✅ |
| 선택/전체 다운로드 버튼 | ✅ | ✅ |
| 업로드 진행률 표시 | — | ✅ |
| 드래그앤드롭 | ✅ | ✅ |

---

## 9. API 목록

### 파일 업로드/다운로드 (BoardController)

| 메서드 | URL | 파라미터 | 설명 |
|--------|-----|----------|------|
| POST | `/api/board/upload` | `FileUpload` 직접 | JK 직접 파싱 일반 업로드 |
| POST | `/api/board/upload-x5` | `DEXTUploadX5List` | X5 ORAF 다중 파일 |
| POST | `/api/board/upload-x5-ext` | `DEXTUploadX5Item` | X5 EXTS 대용량 |
| GET | `/api/board/files/{fileId}` | — | 파일 다운로드 |
| GET | `/api/board/files/{fileId}/info` | — | 파일 메타 조회 |

**업로드 응답 형식 (text/plain):**
```
fileId;originalName;fileSize
```
오류 시: `ERROR;오류메시지;0`

---

## 10. 디렉터리 구조

```
spring-app/
├── src/main/
│   ├── java/com/jake/springapp/
│   │   ├── SpringAppApplication.java
│   │   ├── BoardController.java          ← 파일 업로드/다운로드 API
│   │   ├── PostController.java           ← 게시글 CRUD API
│   │   ├── HelloController.java          ← ping/health
│   │   ├── dx5/
│   │   │   ├── DEXTUploadX5Item.java
│   │   │   ├── DEXTUploadX5List.java
│   │   │   ├── DEXTUploadX5ListArgumentResolver.java
│   │   │   └── DEXTUploadX5ItemArgumentResolver.java
│   │   └── config/
│   │       ├── DextUploadConfig.java     ← JK 설정, X5 필터, ArgumentResolver
│   │       └── WebConfig.java            ← CORS, 정적 파일 서빙
│   └── resources/
│       └── application.properties
├── files/
│   ├── temp/                             ← 업로드 임시 파일
│   ├── store/                            ← 최종 저장 파일
│   └── web/                             ← 정적 HTML/JS (재빌드 불필요)
│       ├── index.html                    ← 메인 홈
│       ├── notice/index.html             ← 공지사항
│       ├── general/index.html            ← 일반게시판
│       ├── board/index.html              ← 업로드 테스트
│       └── dx5/                          ← X5 JS 라이브러리
│           ├── dextuploadx5-configuration.js
│           ├── dextuploadx5.js
│           ├── module/
│           ├── assets/icons/
│           └── res/
└── license/
    └── dextuploadjk.config               ← JK 서버 라이선스
```

---

## 11. 오류 및 해결책

| 오류 | 원인 | 해결 |
|------|------|------|
| 파일 업로드 시 `FileItem` 파싱 안 됨 | Spring이 multipart 스트림을 먼저 소비 | `spring.servlet.multipart.enabled=false` 설정 |
| `ESVG-00038` 팝업 반복 | 아이템 없는 상태에서 `removeAll()` 호출 | `onDX5Error`에서 해당 코드 무시 처리 |
| 글쓰기 두 번째부터 이전 파일 잔류 | `removeAll()`이 업로드 완료 항목 미제거 | `dx5.destroy()` + `innerHTML=''` + `dx5.create()` 재생성 |
| 다운로드 버튼 미동작 | 가상 파일에 `url` 속성 사용 | `url` → `downUrl` 속성으로 변경 |
| `ClassCastException` (FileItem 캐스팅) | JKMultipartResolver 미등록 또는 Spring multipart 활성화 | multipart 비활성화 + JKMultipartResolver 빈 등록 확인 |
| 빌드 후 HTML 파일 사라짐 | `frontend-maven-plugin`이 `static/` 폴더 덮어씀 | `files/web/` 외부 경로를 `ResourceHandler`로 서빙 |
| 대용량 업로드 중 타임아웃 | 청크 전송이 느린 경우 | `setUploadBlockSize` 조정, 서버 커넥션 타임아웃 확인 |

---

---

## 12. 프론트엔드 구성

게시판 프론트엔드는 별도 프레임워크 없이 **순수 HTML + Vanilla JavaScript**로 구성되어 있다.

### 기술 스택

| 항목 | 내용 |
|------|------|
| **프레임워크** | 없음 (Vanilla JS) |
| **스타일** | 인라인 CSS (외부 라이브러리 없음) |
| **파일 업로드 UI** | DEXTUpload X5 JS 컴포넌트 |
| **API 통신** | `fetch()` (브라우저 기본 내장) |
| **빌드 도구** | 없음 |
| **서빙 방식** | Spring Boot `ResourceHandler` → `files/web/` 외부 경로 직접 서빙 |

### 파일 구조

```
files/web/
├── index.html           ← 메인 홈 (공지사항/일반게시판 메뉴 카드)
├── notice/index.html    ← 공지사항 (목록/작성/수정/삭제/상세 + ORAF 업로드)
├── general/index.html   ← 일반게시판 (목록/작성/수정/삭제/상세 + EXTS 대용량 업로드)
├── board/index.html     ← X5 업로드 테스트 페이지
└── dx5/                 ← DEXTUpload X5 JS 라이브러리
    ├── dextuploadx5-configuration.js
    └── dextuploadx5.js
```

### 화면 구성 방식

각 HTML 파일이 **단일 페이지(SPA-like)**로 동작한다.

- 목록: 테이블 형태, `fetch()`로 API 호출 후 DOM 동적 렌더링
- 글쓰기 / 수정 / 상세보기: CSS `position: fixed` **모달** 방식으로 페이지 전환 없이 처리
- 네비게이션: 상단 고정 바 (`<nav>`)로 공지사항 ↔ 일반게시판 이동

### 외부 라이브러리

**의도적으로 외부 CDN/npm 패키지를 사용하지 않았다.**  
DEXTUpload X5 JS 파일만 로컬 경로에서 로드한다.

```html
<!-- 필요한 스크립트 전부 -->
<script src="/dx5/dextuploadx5-configuration.js"></script>
<script src="/dx5/dextuploadx5.js"></script>
```

### 서빙 방식 선택 이유

이 프로젝트에는 별도의 Next.js 앱(`:3000`)이 존재한다.  
게시판 프론트는 **DEXTUpload X5 연동 구현·시연** 목적으로 빠르게 제작한 것이므로 순수 HTML로 구성했다.

Spring Boot `ResourceHandler`가 `files/web/` 외부 경로를 직접 서빙하기 때문에,  
HTML/JS 수정 시 **서버 재빌드 없이 즉시 반영**된다는 장점이 있다.

---

## 13. Vue 3 + Vite 프론트엔드

Vanilla JS 버전과 별도로 **Vue 3 + Vite** 버전이 `~/board-vue` 프로젝트로 구현되어 있다.

### 프로젝트 위치 및 실행

```
프로젝트: ~/board-vue
포트    : 5173 (Vite 개발 서버)
접속    : http://localhost:5173
```

```bash
cd ~/board-vue
npm run dev    # 개발 서버
npm run build  # 프로덕션 빌드 → dist/
```

### 기술 스택

| 항목 | 내용 |
|------|------|
| 프레임워크 | Vue 3 (Composition API) |
| 빌드 도구 | Vite 8 |
| 상태 관리 | `ref` / `reactive` (외부 라이브러리 없음) |
| API 통신 | `fetch()` |
| X5 통합 | `useDx5` composable (글로벌 콜백 관리) |

### Vite 프록시 설정 (403 방지)

X5 인증키가 `:8080` 기준으로 발급되어 있어, Vite(`5173`)에서 직접 요청 시 `Origin` 헤더 불일치로 **403** 발생.  
프록시에서 `Origin` 헤더를 `:8080`으로 교체해 해결한다.

```js
// vite.config.js
proxy: {
  '/api': {
    target: 'http://localhost:8080',
    changeOrigin: true,
    headers: { origin: 'http://localhost:8080' }  // ← 핵심
  }
}
```

### 컴포넌트 구성

| 컴포넌트 | 역할 |
|----------|------|
| `App.vue` | 페이지 라우팅 (홈/공지사항/일반게시판) |
| `AppNav.vue` | 상단 네비게이션 |
| `BoardView.vue` | 게시판 공통 뷰 (type prop으로 notice/general 분기) |
| `PostTable.vue` | 게시글 목록 |
| `WriteModal.vue` | 작성/수정 모달 — 단일 X5 컴포넌트로 기존+신규 파일 통합 관리 |
| `DetailModal.vue` | 상세보기 — X5 가상파일 뷰 + 다운로드 버튼 |

### 수정 모드 단일 컴포넌트 패턴 (X5 샘플 07 기반)

기존 파일과 신규 파일을 **하나의 X5 컴포넌트**에서 통합 관리한다.

```
기존 파일 → addVirtualFile({ lock: false })  삭제 가능
신규 파일 → 사용자 드래그앤드롭으로 추가
저장 시   → getResponses() 신규 키 + getRemovedFiles() 삭제 키 → API 전송
```

---

*문서 끝*
