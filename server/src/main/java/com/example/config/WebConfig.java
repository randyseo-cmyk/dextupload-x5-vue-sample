package com.example.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private static final String WEB_ROOT = "file:/your/project/files/web/";

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins("http://localhost:3000", "http://localhost:8080", "http://localhost:5173")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // DEXTUpload X5 JS 라이브러리
        registry.addResourceHandler("/dx5/**")
                .addResourceLocations(WEB_ROOT + "dx5/");
        // 게시판 페이지 (/board/ → files/web/board/)
        registry.addResourceHandler("/board/**")
                .addResourceLocations(WEB_ROOT + "board/");
        // 공지사항 페이지
        registry.addResourceHandler("/notice/**")
                .addResourceLocations(WEB_ROOT + "notice/");
        // 일반 게시판 페이지
        registry.addResourceHandler("/general/**")
                .addResourceLocations(WEB_ROOT + "general/");
        // 테스트 페이지
        registry.addResourceHandler("/test/**")
                .addResourceLocations(WEB_ROOT);
    }
}
