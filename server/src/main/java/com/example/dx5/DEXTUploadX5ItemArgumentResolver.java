package com.example.dx5;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.multipart.support.AbstractMultipartHttpServletRequest;

/**
 * DEXTUploadX5Item 매개변수를 처리하는 ArgumentResolver
 * EXTS(대용량 Extension) 업로드 방식에서 사용한다.
 * 대용량 업로드는 파일 1개씩 청크 단위로 전송하고, 필터가 조합하여 완성 후 컨트롤러로 전달한다.
 */
public class DEXTUploadX5ItemArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == DEXTUploadX5Item.class;
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory) throws Exception {

        AbstractMultipartHttpServletRequest req =
            webRequest.getNativeRequest(AbstractMultipartHttpServletRequest.class);

        DEXTUploadX5Item item = new DEXTUploadX5Item();
        if (req == null) return item;

        item.setControlId(req.getParameter("DEXTUploadX5_ControlId"));
        item.setUniqueId(req.getParameter("DEXTUploadX5_UniqueId"));
        item.setFolder(req.getParameter("DEXTUploadX5_Folder"));
        item.setMetaData(req.getParameter("DEXTUploadX5_MetaData"));
        item.setEXIFData(req.getParameter("DEXTUploadX5_EXIFData"));
        item.setFileData(req.getFile("DEXTUploadX5_FileData"));

        return item;
    }
}
