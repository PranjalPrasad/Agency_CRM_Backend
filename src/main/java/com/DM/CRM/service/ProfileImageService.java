package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.ImageInfoResponse;
import com.DM.CRM.dto.responseDto.StoredImage;
import org.springframework.web.multipart.MultipartFile;

/** Agency logo, client logo and user avatar. One picture each, stored in its own blob table. */
public interface ProfileImageService {

    ImageInfoResponse saveAgencyLogo(MultipartFile image);

    StoredImage agencyLogo(boolean thumb);

    void deleteAgencyLogo();

    ImageInfoResponse saveClientLogo(Long clientId, MultipartFile image);

    StoredImage clientLogo(Long clientId, boolean thumb);

    void deleteClientLogo(Long clientId);

    ImageInfoResponse saveUserAvatar(Long userId, MultipartFile image);

    StoredImage userAvatar(Long userId, boolean thumb);

    void deleteUserAvatar(Long userId);
}
