# DEXTUpload X5 + JK 연동 샘플

> DEXTUpload X5 (클라이언트 UI) + DEXTUpload JK (Spring Boot 서버) 연동 구현 샘플  
> 공지사항(ORAF) + 일반게시판(EXTS 대용량) + Vue 3 + Vanilla HTML 버전 포함

---

## 패키지 구성

```
dextupload-sample/
├── README.md
├── docs/
│   ├── developer-guide.md               ← 개발 가이드 (서버+클라이언트)
│   ├── dextupload-x5-jk-integration.md  ← 시스템 연동 전체 문서
│   └── vue3-source-guide.md             ← Vue 3 소스 가이드
│
├── server/                              ← Spring Boot (com.example 패키지)
│   ├── pom.xml
│   └── src/main/java/com/example/
│       ├── BoardController.java
│       ├── PostController.java
│       ├── dx5/   (VO/Resolver 4종)
│       └── config/ (DextUploadConfig, WebConfig)
│
├── client/                              ← Vanilla HTML + JS
│   ├── index.html
│   ├── notice/index.html    (ORAF)
│   ├── general/index.html   (EXTS)
│   ├── board/index.html     (테스트)
│   └── dx5/dextuploadx5-configuration.js
│
└── vue/                                 ← Vue 3 + Vite
    ├── index.html
    ├── vite.config.js
    ├── package.json
    └── src/
        ├── App.vue
        ├── style.css
        ├── composables/ (useDx5.js, useApi.js)
        ├── components/  (AppNav, PostTable, WriteModal, DetailModal)
        └── views/       (HomeView, BoardView)
```

---

## 빠른 시작

### 공통 준비

```bash
# 1. JK 라이브러리 로컬 설치
mvn install:install-file -Dfile=dextuploadjk-1.1.0.jar \
  -DgroupId=dextsolution -DartifactId=dextuploadjk -Dversion=1.1.0 -Dpackaging=jar

mvn install:install-file -Dfile=dextuploadjk-spring-1.1.0.jar \
  -DgroupId=dextsolution -DartifactId=dextuploadjk-spring -Dversion=1.1.0 -Dpackaging=jar

# 2. 파일 경로 설정 (server/src/main/java/com/example/config/DextUploadConfig.java)
#    TEMP_REPO, STORE_REPO, LICENSE 상수 수정

# 3. WebConfig.java WEB_ROOT 경로 수정

# 4. X5 JS 배치 (dextuploadx5 ZIP 압축 해제 후)
cp -r /path/to/dx5/* /your/project/files/web/dx5/

# 5. 인증키 설정 (client/dx5/dextuploadx5-configuration.js, vue/의 프록시)
authkey: "발급받은_X5_인증키"
```

### Spring Boot 서버

```bash
cd server
mvn clean package -DskipTests
java -jar target/dextupload-sample-1.0.0.jar
# → http://localhost:8080
```

### Vanilla HTML 클라이언트

```bash
# client/ 폴더를 /your/project/files/web/ 경로에 복사
cp -r client/* /your/project/files/web/
# → http://localhost:8080/notice/
```

### Vue 3 클라이언트

```bash
cd vue
npm install
npm run dev    # 개발: http://localhost:5173
npm run build  # 프로덕션 빌드 → dist/
```

---

## 업로드 엔드포인트

| 방식 | URL | 게시판 |
|------|-----|--------|
| ORAF | POST /api/board/upload-x5 | 공지사항 |
| EXTS | POST /api/board/upload-x5-ext | 일반게시판 |
| 다운로드 | GET /api/board/files/{fileId} | 공통 |

## 필수 설정

```properties
# application.properties
spring.servlet.multipart.enabled=false  # 반드시 필요
```

## 참고 문서

- `docs/developer-guide.md` — 서버/클라이언트 전체 개발 가이드
- `docs/dextupload-x5-jk-integration.md` — 시스템 연동 문서
- `docs/vue3-source-guide.md` — Vue 3 소스 상세 가이드
