package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.MediaFolderRequest;
import com.DM.CRM.dto.responseDto.MediaFolderResponse;
import com.DM.CRM.entity.MediaFolder;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.mapper.MediaMapper;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.MediaFileRepository;
import com.DM.CRM.repository.MediaFolderRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.MediaFolderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 8: media folders. Rule order: role check, client access check, work, audit.
 */
@Service
@Transactional
public class MediaFolderServiceImpl implements MediaFolderService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER, Role.CLIENT_ADMIN};

    private final MediaFolderRepository folderRepository;
    private final MediaFileRepository fileRepository;
    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final MediaMapper mediaMapper;
    private final AuditService auditService;

    public MediaFolderServiceImpl(MediaFolderRepository folderRepository,
                                  MediaFileRepository fileRepository,
                                  ClientRepository clientRepository,
                                  CurrentUserService currentUserService,
                                  ClientAccessService clientAccessService,
                                  MediaMapper mediaMapper,
                                  AuditService auditService) {
        this.folderRepository = folderRepository;
        this.fileRepository = fileRepository;
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.mediaMapper = mediaMapper;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MediaFolderResponse> list(Long clientId) {
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : fileRepository.countPerFolder(clientId)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return folderRepository.findByClientIdOrderByNameAsc(clientId).stream()
                .map(folder -> mediaMapper.toResponse(folder, counts.getOrDefault(folder.getId(), 0L)))
                .toList();
    }

    @Override
    public MediaFolderResponse create(Long clientId, MediaFolderRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        String name = request.name().trim();
        if (folderRepository.existsByClientIdAndNameIgnoreCase(clientId, name)) {
            throw new ConflictException("This client already has a folder with this name");
        }
        MediaFolder folder = new MediaFolder();
        folder.setClientId(clientId);
        folder.setName(name);
        MediaFolder saved = folderRepository.save(folder);

        auditService.record(AuditCategory.CLIENT, clientId, saved.getId(), "Created media folder " + saved.getName());
        return mediaMapper.toResponse(saved, 0);
    }

    @Override
    public MediaFolderResponse rename(Long id, MediaFolderRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        MediaFolder folder = findFolder(id);
        clientAccessService.assertCanAccess(folder.getClientId());

        String name = request.name().trim();
        if (folderRepository.existsByClientIdAndNameIgnoreCaseAndIdNot(folder.getClientId(), name, id)) {
            throw new ConflictException("This client already has a folder with this name");
        }
        String oldName = folder.getName();
        folder.setName(name);
        MediaFolder saved = folderRepository.save(folder);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(),
                "Renamed media folder " + oldName + " to " + saved.getName());
        return mediaMapper.toResponse(saved, fileRepository.countByFolderId(id));
    }

    @Override
    public void delete(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        MediaFolder folder = findFolder(id);
        clientAccessService.assertCanAccess(folder.getClientId());

        if (fileRepository.countByFolderId(id) > 0) {
            throw new ConflictException("This folder still has files. Move or delete them first");
        }
        folderRepository.delete(folder);

        auditService.record(AuditCategory.CLIENT, folder.getClientId(), folder.getId(), "Deleted media folder " + folder.getName());
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    private MediaFolder findFolder(Long id) {
        return folderRepository.findById(id).orElseThrow(() -> new NotFoundException("Folder not found"));
    }
}