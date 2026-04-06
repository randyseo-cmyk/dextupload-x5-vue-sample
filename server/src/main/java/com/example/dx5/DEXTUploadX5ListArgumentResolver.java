package com.example.dx5;

import java.util.List;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.AbstractMultipartHttpServletRequest;

/**
 * DEXTUploadX5List 매개변수를 처리하는 ArgumentResolver
 * ORAF(일반 다중 파일 업로드) 방식에서 사용한다.
 */
public class DEXTUploadX5ListArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == DEXTUploadX5List.class;
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory) throws Exception {

        AbstractMultipartHttpServletRequest req =
            webRequest.getNativeRequest(AbstractMultipartHttpServletRequest.class);

        DEXTUploadX5List list = new DEXTUploadX5List();
        if (req == null) return list;

        List<MultipartFile> files = req.getFiles("DEXTUploadX5_FileData");
        if (files == null || files.isEmpty()) return list;

        String[] controlIds = req.getParameterValues("DEXTUploadX5_ControlId");
        String[] uniqueIds  = req.getParameterValues("DEXTUploadX5_UniqueId");
        String[] folders    = req.getParameterValues("DEXTUploadX5_Folder");
        String[] metadatas  = req.getParameterValues("DEXTUploadX5_MetaData");
        String[] exifs      = req.getParameterValues("DEXTUploadX5_EXIFData");

        for (int i = 0; i < files.size(); i++) {
            DEXTUploadX5Item item = new DEXTUploadX5Item();
            item.setControlId(safe(controlIds, i));
            item.setUniqueId(safe(uniqueIds, i));
            item.setFolder(safe(folders, i));
            item.setMetaData(safe(metadatas, i));
            item.setEXIFData(safe(exifs, i));
            item.setFileData(files.get(i));
            list.add(item);
        }
        return list;
    }

    private String safe(String[] arr, int i) {
        if (arr == null || i >= arr.length) return "";
        return arr[i] != null ? arr[i] : "";
    }
}
