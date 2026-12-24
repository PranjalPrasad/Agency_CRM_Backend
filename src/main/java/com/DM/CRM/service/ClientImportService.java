package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.ImportCommitResponse;
import com.DM.CRM.dto.responseDto.ImportPreviewResponse;
import org.springframework.web.multipart.MultipartFile;

public interface ClientImportService {

    byte[] template();

    /** Reads and checks the file. No client is created. */
    ImportPreviewResponse preview(MultipartFile file);

    /** Creates the valid rows. Calling it again returns the first result. */
    ImportCommitResponse commit(Long importId);
}