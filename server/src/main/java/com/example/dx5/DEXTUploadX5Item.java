package com.example.dx5;

import org.springframework.web.multipart.MultipartFile;

/**
 * DEXTUploadX5가 전송하는 파일 1개 + 부가 정보를 담는 VO
 * (샘플 참고 클래스 - 라이브러리 미포함)
 */
public class DEXTUploadX5Item {

    private String controlId;
    private String uniqueId;
    private String folder;
    private String exifData;
    private String metaData;
    private MultipartFile file;

    public DEXTUploadX5Item() {}

    public String getControlId() { return controlId; }
    public void setControlId(String controlId) { this.controlId = controlId; }

    public String getUniqueId() { return uniqueId; }
    public void setUniqueId(String uniqueId) { this.uniqueId = uniqueId; }

    public String getFolder() { return folder; }
    public void setFolder(String folder) { this.folder = folder; }

    public String getEXIFData() { return exifData; }
    public void setEXIFData(String exifData) { this.exifData = exifData; }

    public String getMetaData() { return metaData; }
    public void setMetaData(String metaData) { this.metaData = metaData; }

    public MultipartFile getFileData() { return file; }
    public void setFileData(MultipartFile file) { this.file = file; }
}
