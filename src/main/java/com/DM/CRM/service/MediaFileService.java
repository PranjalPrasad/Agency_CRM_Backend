package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.StoredImage;

import com.DM.CRM.dto.requestDto.MediaFileUpdateRequest;
import com.DM.CRM.dto.requestDto.MediaMoveRequest;
import com.DM.CRM.dto.responseDto.MediaDownloadResponse;
import com.DM.CRM.dto.responseDto.MediaFileResponse;
import com.DM.CRM.dto.responseDto.MediaStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.MediaType;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface MediaFileService {

    PageResponse<MediaFileResponse> list(Long clientId, String q, Long folderId, MediaType type, String sort, int page, int size);

    MediaStatsResponse stats(Long clientId);

    List<MediaFileResponse> upload(Long clientId, Long folderId, String tags, List<MultipartFile> files);

    MediaFileResponse get(Long id);

    MediaFileResponse update(Long id, MediaFileUpdateRequest request);

    List<MediaFileResponse> move(Long clientId, MediaMoveRequest request);

    void delete(Long id);

    MediaDownloadResponse download(Long id, boolean inline);

    MediaDownloadResponse thumbnail(Long id);

    /** The picture itself (original size) with an ETag. Same access check as download. */
    StoredImage image(Long id);

    /** The 320 px thumbnail, or the original when the picture is too small to need one. */
    StoredImage thumb(Long id);

    /** For a valid signed public link: no login. Only pictures and videos. The caller has already entered the agency. */
    MediaDownloadResponse publicFile(Long id);
}