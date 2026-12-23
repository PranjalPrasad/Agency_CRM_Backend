package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.ImageInfoResponse;
import com.DM.CRM.dto.responseDto.ProcessedImage;
import com.DM.CRM.dto.responseDto.StoredImage;
import com.DM.CRM.entity.AgencyLogo;
import com.DM.CRM.entity.ClientLogo;
import com.DM.CRM.entity.ImageBlob;
import com.DM.CRM.entity.UserAvatar;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.repository.AgencyLogoRepository;
import com.DM.CRM.repository.ClientLogoRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.UserAvatarRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ImageService;
import com.DM.CRM.service.ProfileImageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Rule order: role check, access check, work, audit. Every table is tenant-filtered, so another agency's
 * client or user id simply finds nothing (404).
 */
@Service
@Transactional
public class ProfileImageServiceImpl implements ProfileImageService {

    private static final Role[] CAN_EDIT_CLIENT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};

    private final ImageService imageService;
    private final AgencyLogoRepository agencyLogoRepository;
    private final ClientLogoRepository clientLogoRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final AuditService auditService;

    public ProfileImageServiceImpl(ImageService imageService,
                                   AgencyLogoRepository agencyLogoRepository,
                                   ClientLogoRepository clientLogoRepository,
                                   UserAvatarRepository userAvatarRepository,
                                   ClientRepository clientRepository,
                                   UserRepository userRepository,
                                   CurrentUserService currentUserService,
                                   ClientAccessService clientAccessService,
                                   AuditService auditService) {
        this.imageService = imageService;
        this.agencyLogoRepository = agencyLogoRepository;
        this.clientLogoRepository = clientLogoRepository;
        this.userAvatarRepository = userAvatarRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------ agency logo

    @Override
    public ImageInfoResponse saveAgencyLogo(MultipartFile image) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        ProcessedImage picture = imageService.process(image);
        AgencyLogo logo = agencyLogoRepository.findFirstByOrderByIdAsc().orElseGet(AgencyLogo::new);
        logo.apply(picture);
        agencyLogoRepository.save(logo);
        auditService.record(AuditCategory.SETTINGS, null, null, "Changed the agency logo");
        return info("/api/agency/logo", picture);
    }

    /** No login needed for the public login page, so no role check here. */
    @Override
    @Transactional(readOnly = true)
    public StoredImage agencyLogo(boolean thumb) {
        AgencyLogo logo = agencyLogoRepository.findFirstByOrderByIdAsc().orElseThrow(() -> new NotFoundException("No logo"));
        return stored(logo, thumb);
    }

    @Override
    public void deleteAgencyLogo() {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        agencyLogoRepository.findFirstByOrderByIdAsc().ifPresent(logo -> {
            agencyLogoRepository.delete(logo);
            auditService.record(AuditCategory.SETTINGS, null, null, "Removed the agency logo");
        });
    }

    // ------------------------------------------------------------------ client logo

    @Override
    public ImageInfoResponse saveClientLogo(Long clientId, MultipartFile image) {
        currentUserService.assertAnyRole(CAN_EDIT_CLIENT);
        clientAccessService.assertCanAccess(clientId);
        checkClientExists(clientId);

        ProcessedImage picture = imageService.process(image);
        ClientLogo logo = clientLogoRepository.findByClientId(clientId).orElseGet(() -> {
            ClientLogo fresh = new ClientLogo();
            fresh.setClientId(clientId);
            return fresh;
        });
        logo.apply(picture);
        clientLogoRepository.save(logo);
        auditService.record(AuditCategory.CLIENT, clientId, clientId, "Changed the client logo");
        return info("/api/clients/" + clientId + "/logo", picture);
    }

    @Override
    @Transactional(readOnly = true)
    public StoredImage clientLogo(Long clientId, boolean thumb) {
        clientAccessService.assertCanAccess(clientId);
        ClientLogo logo = clientLogoRepository.findByClientId(clientId).orElseThrow(() -> new NotFoundException("No logo"));
        return stored(logo, thumb);
    }

    @Override
    public void deleteClientLogo(Long clientId) {
        currentUserService.assertAnyRole(CAN_EDIT_CLIENT);
        clientAccessService.assertCanAccess(clientId);
        clientLogoRepository.findByClientId(clientId).ifPresent(logo -> {
            clientLogoRepository.delete(logo);
            auditService.record(AuditCategory.CLIENT, clientId, clientId, "Removed the client logo");
        });
    }

    // ------------------------------------------------------------------ user avatar

    @Override
    public ImageInfoResponse saveUserAvatar(Long userId, MultipartFile image) {
        assertSelfOrOwner(userId);
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("User not found");
        }
        ProcessedImage picture = imageService.process(image);
        UserAvatar avatar = userAvatarRepository.findByUserId(userId).orElseGet(() -> {
            UserAvatar fresh = new UserAvatar();
            fresh.setUserId(userId);
            return fresh;
        });
        avatar.apply(picture);
        userAvatarRepository.save(avatar);
        auditService.record(AuditCategory.USER_ACCESS, null, userId, "Changed the profile picture of user " + userId);
        return info("/api/users/" + userId + "/avatar", picture);
    }

    @Override
    @Transactional(readOnly = true)
    public StoredImage userAvatar(Long userId, boolean thumb) {
        UserAvatar avatar = userAvatarRepository.findByUserId(userId).orElseThrow(() -> new NotFoundException("No picture"));
        return stored(avatar, thumb);
    }

    @Override
    public void deleteUserAvatar(Long userId) {
        assertSelfOrOwner(userId);
        userAvatarRepository.findByUserId(userId).ifPresent(avatar -> {
            userAvatarRepository.delete(avatar);
            auditService.record(AuditCategory.USER_ACCESS, null, userId, "Removed the profile picture of user " + userId);
        });
    }

    // ------------------------------------------------------------------ helpers

    private void assertSelfOrOwner(Long userId) {
        if (!userId.equals(currentUserService.getUserId())) {
            currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        }
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    private static StoredImage stored(ImageBlob blob, boolean thumb) {
        if (thumb && blob.getThumbnail() != null) {
            return new StoredImage(blob.getThumbnail(), blob.getThumbContentType(), blob.getSha256() + "-t");
        }
        return new StoredImage(blob.getData(), blob.getContentType(), blob.getSha256());
    }

    private static ImageInfoResponse info(String url, ProcessedImage picture) {
        return new ImageInfoResponse(url, url + "?thumb=true", picture.contentType(), picture.sizeBytes(),
                picture.width(), picture.height());
    }
}