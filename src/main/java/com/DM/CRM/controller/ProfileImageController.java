package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ImageInfoResponse;
import com.DM.CRM.service.ProfileImageService;
import com.DM.CRM.util.ImageHttp;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Agency logo, client logo, user avatar. Uploads are multipart/form-data with the picture in the part "image".
 * GET answers the picture bytes with ETag (304 on repeat); add ?thumb=true for the 320 px version.
 * The JSON answers contain a URL only, never bytes.
 */
@RestController
@RequestMapping("/api")
public class ProfileImageController {

    private final ProfileImageService profileImageService;

    public ProfileImageController(ProfileImageService profileImageService) {
        this.profileImageService = profileImageService;
    }

    // ---- agency logo

    @PostMapping(value = "/agency/logo", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<ImageInfoResponse> saveAgencyLogo(@RequestPart("image") MultipartFile image) {
        return ApiResponse.success(profileImageService.saveAgencyLogo(image), "Logo saved");
    }

    @GetMapping("/agency/logo")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> agencyLogo(@RequestParam(defaultValue = "false") boolean thumb,
                                             @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ImageHttp.respond(profileImageService.agencyLogo(thumb), ifNoneMatch);
    }

    @DeleteMapping("/agency/logo")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<Void> deleteAgencyLogo() {
        profileImageService.deleteAgencyLogo();
        return ApiResponse.success(null, "Logo removed");
    }

    // ---- client logo

    @PostMapping(value = "/clients/{clientId}/logo", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ImageInfoResponse> saveClientLogo(@PathVariable Long clientId,
                                                         @RequestPart("image") MultipartFile image) {
        return ApiResponse.success(profileImageService.saveClientLogo(clientId, image), "Logo saved");
    }

    @GetMapping("/clients/{clientId}/logo")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> clientLogo(@PathVariable Long clientId,
                                             @RequestParam(defaultValue = "false") boolean thumb,
                                             @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ImageHttp.respond(profileImageService.clientLogo(clientId, thumb), ifNoneMatch);
    }

    @DeleteMapping("/clients/{clientId}/logo")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<Void> deleteClientLogo(@PathVariable Long clientId) {
        profileImageService.deleteClientLogo(clientId);
        return ApiResponse.success(null, "Logo removed");
    }

    // ---- user avatar (own picture, or any user for the Owner)

    @PostMapping(value = "/users/{userId}/avatar", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ImageInfoResponse> saveAvatar(@PathVariable Long userId,
                                                     @RequestPart("image") MultipartFile image) {
        return ApiResponse.success(profileImageService.saveUserAvatar(userId, image), "Picture saved");
    }

    @GetMapping("/users/{userId}/avatar")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> avatar(@PathVariable Long userId,
                                         @RequestParam(defaultValue = "false") boolean thumb,
                                         @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ImageHttp.respond(profileImageService.userAvatar(userId, thumb), ifNoneMatch);
    }

    @DeleteMapping("/users/{userId}/avatar")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> deleteAvatar(@PathVariable Long userId) {
        profileImageService.deleteUserAvatar(userId);
        return ApiResponse.success(null, "Picture removed");
    }
}