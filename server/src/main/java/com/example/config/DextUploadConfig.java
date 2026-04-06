package com.example.config;

import com.example.dx5.DEXTUploadX5ItemArgumentResolver;
import com.example.dx5.DEXTUploadX5ListArgumentResolver;
import dextuploadjk.engine.Environment;
import dextuploadjk.support.spring.JKMultipartResolver;
import dextuploadjk.support.spring.JKSpringExtensionUploadFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletContext;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class DextUploadConfig implements WebMvcConfigurer {

    public static final String TEMP_REPO  = "/your/project/files/temp";
    public static final String STORE_REPO = "/your/project/files/store";
    public static final String LICENSE    = "/your/project/license/dextuploadjk.config";
    public static final String WHITE_EXT  =
        "jpg,jpeg,gif,png,bmp,webp,doc,xls,ppt,docx,xlsx,pptx,pdf,txt,zip,hwp,mp4,avi,mov";
    public static final long MAX_FILE_SIZE  = 1024L * 1024 * 20;   // 20MB (일반 업로드)
    public static final long MAX_TOTAL_SIZE = 1024L * 1024 * 200;  // 200MB (대용량 고려)

    /** 공통 Environment */
    public static Environment createEnvironment() {
        Environment env = new Environment();
        env.setTempRepository(TEMP_REPO);
        env.setDefaultRepository(STORE_REPO);
        env.setLicenseFilePath(LICENSE);
        env.setAutoMakingDirectory(true);
        env.setMaxFileSize(MAX_FILE_SIZE);
        env.setMaxTotalSize(MAX_TOTAL_SIZE);
        env.setWhiteExtensions(WHITE_EXT);
        return env;
    }

    /**
     * 일반 업로드용 JKMultipartResolver
     * - /api/board/upload 에서 사용
     */
    @Bean(name = "multipartResolver")
    public MultipartResolver multipartResolver(ServletContext context) {
        JKMultipartResolver rs = new JKMultipartResolver();
        rs.setEnvironment(createEnvironment());
        return rs;
    }

    /**
     * DEXTUploadX5List 파라미터 바인딩 (ORAF 일반 업로드)
     * DEXTUploadX5Item 파라미터 바인딩 (EXTS 대용량 업로드)
     */
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new DEXTUploadX5ItemArgumentResolver());
        resolvers.add(new DEXTUploadX5ListArgumentResolver());
    }

    /**
     * DEXTUpload X5 Extension(대용량) 필터
     *
     * Preparing → Attaching(청크 전송) → Done 3단계 처리.
     * Done 단계에서만 컨트롤러로 전달된다.
     * /api/board/upload-x5     : 일반 X5 업로드
     * /api/board/upload-x5-ext : 대용량 X5 업로드
     */
    @Bean
    public FilterRegistrationBean<JKSpringExtensionUploadFilter> x5UploadFilter() {
        FilterRegistrationBean<JKSpringExtensionUploadFilter> fb = new FilterRegistrationBean<>();
        fb.addInitParameter("tempRepository",      TEMP_REPO);
        fb.addInitParameter("defaultRepository",   STORE_REPO);
        fb.addInitParameter("licenseFilePath",      LICENSE);
        fb.addInitParameter("autoMakingDirectory", "true");
        fb.addInitParameter("enableCleaner",       "true");
        fb.addInitParameter("whiteExtension",      WHITE_EXT);
        fb.setFilter(new JKSpringExtensionUploadFilter());
        fb.setDispatcherTypes(DispatcherType.REQUEST);
        fb.addUrlPatterns(
            "/api/board/upload-x5",
            "/api/board/upload-x5-ext"
        );
        return fb;
    }
}
