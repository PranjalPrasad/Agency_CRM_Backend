package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.CreativeCommentRequest;
import com.DM.CRM.dto.requestDto.CreativeDecisionRequest;
import com.DM.CRM.dto.requestDto.CreativeRequest;
import com.DM.CRM.dto.requestDto.CreativeUpdateRequest;
import com.DM.CRM.dto.requestDto.CreativeVersionRequest;
import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.CreativeCommentResponse;
import com.DM.CRM.dto.responseDto.CreativeDetailResponse;
import com.DM.CRM.dto.responseDto.CreativeHistoryResponse;
import com.DM.CRM.dto.responseDto.CreativeResponse;
import com.DM.CRM.dto.responseDto.CreativeStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.ApprovalRecord;
import com.DM.CRM.entity.Creative;
import com.DM.CRM.entity.CreativeComment;
import com.DM.CRM.entity.CreativeVersion;
import com.DM.CRM.entity.CreativeVersionMedia;
import com.DM.CRM.entity.MediaFile;
import com.DM.CRM.entity.Product;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.ApprovalAction;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CreativeFormat;
import com.DM.CRM.enums.CreativeStatus;
import com.DM.CRM.enums.MediaType;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.CreativeMapper;
import com.DM.CRM.repository.ApprovalRecordRepository;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CreativeCommentRepository;
import com.DM.CRM.repository.CreativeRepository;
import com.DM.CRM.repository.CreativeVersionMediaRepository;
import com.DM.CRM.repository.CreativeVersionRepository;
import com.DM.CRM.repository.MediaFileRepository;
import com.DM.CRM.repository.ProductRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.CreativeService;
import com.DM.CRM.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Step 9: creatives, versions and client approval.
 * Rule order: role check, client access check, work, audit, notification.
 * Golden rule: only an APPROVED creative may go live. Approval is only possible from WAITING_FOR_APPROVAL,
 * and a price change moves Approved and Waiting creatives to OUTDATED (see PriceChangedListener),
 * so a stale price can never be approved or published.
 * Client users never see drafts.
 */
@Service
@Transactional
public class CreativeServiceImpl implements CreativeService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER};
    private static final Role[] CAN_DECIDE = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN};
    private static final Role[] CAN_COMMENT = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER, Role.CLIENT_ADMIN};
    private static final int MAX_CAROUSEL_SLIDES = 10;

    private final CreativeRepository creativeRepository;
    private final CreativeVersionRepository versionRepository;
    private final CreativeVersionMediaRepository versionMediaRepository;
    private final ApprovalRecordRepository approvalRepository;
    private final CreativeCommentRepository commentRepository;
    private final MediaFileRepository mediaFileRepository;
    private final ProductRepository productRepository;
    private final ClientRepository clientRepository;
    private final CampaignRepository campaignRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final CreativeMapper creativeMapper;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public CreativeServiceImpl(CreativeRepository creativeRepository,
                               CreativeVersionRepository versionRepository,
                               CreativeVersionMediaRepository versionMediaRepository,
                               ApprovalRecordRepository approvalRepository,
                               CreativeCommentRepository commentRepository,
                               MediaFileRepository mediaFileRepository,
                               ProductRepository productRepository,
                               ClientRepository clientRepository,
                               CampaignRepository campaignRepository,
                               UserRepository userRepository,
                               CurrentUserService currentUserService,
                               ClientAccessService clientAccessService,
                               CreativeMapper creativeMapper,
                               AuditService auditService,
                               NotificationService notificationService) {
        this.creativeRepository = creativeRepository;
        this.versionRepository = versionRepository;
        this.versionMediaRepository = versionMediaRepository;
        this.approvalRepository = approvalRepository;
        this.commentRepository = commentRepository;
        this.mediaFileRepository = mediaFileRepository;
        this.productRepository = productRepository;
        this.clientRepository = clientRepository;
        this.campaignRepository = campaignRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.creativeMapper = creativeMapper;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    // ------------------------------------------------------------------ reads

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CreativeResponse> list(Long clientId, CreativeStatus status, CreativeFormat format, Long campaignId,
                                               String q, String sort, int page, int size) {
        boolean allClients = false;
        Set<Long> ids = new HashSet<>();
        if (clientId != null) {
            clientAccessService.assertCanAccess(clientId);
            ids.add(clientId);
        } else if (clientAccessService.hasAllClientAccess()) {
            allClients = true;
        } else {
            ids.addAll(clientAccessService.accessibleClientIds());
        }
        if (ids.isEmpty()) {
            ids.add(-1L);
        }
        boolean hideDrafts = currentUserService.getRole().isClientRole();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sortOf(sort));
        Page<Creative> result = creativeRepository.search(allClients, ids, hideDrafts, status, format, campaignId,
                blankToNull(q), pageable);
        return PageResponse.of(creativeMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public CreativeStatsResponse stats(Long clientId) {
        boolean allClients = false;
        Set<Long> ids = new HashSet<>();
        if (clientId != null) {
            clientAccessService.assertCanAccess(clientId);
            ids.add(clientId);
        } else if (clientAccessService.hasAllClientAccess()) {
            allClients = true;
        } else {
            ids.addAll(clientAccessService.accessibleClientIds());
        }
        if (ids.isEmpty()) {
            ids.add(-1L);
        }
        boolean hideDrafts = currentUserService.getRole().isClientRole();
        Map<CreativeStatus, Long> counts = new HashMap<>();
        long total = 0;
        for (Object[] row : creativeRepository.countPerStatus(allClients, ids, hideDrafts)) {
            counts.put((CreativeStatus) row[0], (Long) row[1]);
            total += (Long) row[1];
        }
        return new CreativeStatsResponse(
                total,
                counts.getOrDefault(CreativeStatus.DRAFT, 0L),
                counts.getOrDefault(CreativeStatus.WAITING_FOR_APPROVAL, 0L),
                counts.getOrDefault(CreativeStatus.CHANGES_REQUESTED, 0L),
                counts.getOrDefault(CreativeStatus.OUTDATED, 0L),
                counts.getOrDefault(CreativeStatus.APPROVED, 0L));
    }

    @Override
    @Transactional(readOnly = true)
    public CreativeDetailResponse get(Long id) {
        Creative creative = findCreative(id);

        return new CreativeDetailResponse(creativeMapper.toResponse(creative),
                creativeMapper.toVersionResponses(versionRepository.findByCreativeIdOrderByVersionNoDesc(id)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CreativeHistoryResponse> history(Long id) {
        Creative creative = findCreative(id);

        List<CreativeVersion> versions = versionRepository.findByCreativeIdOrderByVersionNoDesc(id);
        List<ApprovalRecord> approvals = approvalRepository.findByCreativeIdOrderByIdDesc(id);
        List<CreativeComment> comments = commentRepository.findByCreativeIdOrderByIdDesc(id);

        Set<Long> userIds = new HashSet<>();
        for (CreativeVersion version : versions) {
            addId(userIds, version.getCreatedBy());
        }
        for (ApprovalRecord approval : approvals) {
            addId(userIds, approval.getCreatedBy());
        }
        for (CreativeComment comment : comments) {
            addId(userIds, comment.getCreatedBy());
        }
        Map<Long, User> users = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User user : userRepository.findAllById(userIds)) {
                users.put(user.getId(), user);
            }
        }

        List<CreativeHistoryResponse> lines = new ArrayList<>();
        for (CreativeVersion version : versions) {
            String text = "Version " + version.getVersionNo() + " created"
                    + (version.getNote() == null ? "" : ": " + version.getNote());
            lines.add(line("VERSION", text, version.getCreatedBy(), users, null, version.getVersionNo(), version.getCreatedAt()));
        }
        for (ApprovalRecord approval : approvals) {
            String text = approval.getAction().getLabel() + " (v" + approval.getVersionNo() + ")"
                    + (approval.getComment() == null ? "" : ": " + approval.getComment());
            if (approval.getDecidedByName() != null) {
                String role = approval.isRecordedByAgency() ? "Client (recorded by agency)" : "Client";
                lines.add(new CreativeHistoryResponse(approval.getAction().name(), text, approval.getCreatedBy(),
                        approval.getDecidedByName(), role, approval.getVersionNo(), approval.getCreatedAt()));
            } else {
                lines.add(line(approval.getAction().name(), text, approval.getCreatedBy(), users, null,
                        approval.getVersionNo(), approval.getCreatedAt()));
            }
        }
        for (CreativeComment comment : comments) {
            lines.add(line("COMMENT", comment.getText(), comment.getCreatedBy(), users, comment.getAuthorRole(), null,
                    comment.getCreatedAt()));
        }
        lines.sort(Comparator.comparing(CreativeHistoryResponse::at).reversed());
        return lines;
    }

    // ------------------------------------------------------------------ writes

    @Override
    public CreativeResponse create(CreativeRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(request.clientId());

        Long clientId = request.clientId();
        checkClientExists(clientId);
        checkProduct(clientId, request.productId());
        checkCampaign(clientId, request.campaignId());
        List<MediaFile> media = loadMedia(clientId, request.format(), request.mediaFileIds(), request.submit());

        Creative creative = new Creative();
        creative.setClientId(clientId);
        creative.setProductId(request.productId());
        creative.setCampaignId(request.campaignId());
        creative.setTitle(request.title().trim());
        creative.setFormat(request.format());
        creative.setCurrentVersion(1);
        creative.setStatus(CreativeStatus.DRAFT);
        creative.setOffer(blankToNull(request.offer()));
        creative.setCaption(blankToNull(request.caption()));
        creative.setLinkUrl(blankToNull(request.link()));
        Creative saved = creativeRepository.save(creative);
        saveVersion(saved, 1, "First version", media);

        auditService.record(AuditCategory.APPROVAL, clientId, saved.getId(), "Created creative " + saved.getTitle());
        if (request.submit()) {
            sendForApproval(saved, "Submitted v1 for client approval");
        }
        return creativeMapper.toResponse(saved);
    }

    @Override
    public CreativeResponse update(Long id, CreativeUpdateRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Creative creative = findCreative(id);
        clientAccessService.assertCanAccess(creative.getClientId());

        checkProduct(creative.getClientId(), request.productId());
        checkCampaign(creative.getClientId(), request.campaignId());
        String offer = blankToNull(request.offer());
        String caption = blankToNull(request.caption());
        String link = blankToNull(request.link());
        boolean contentChanged = !Objects.equals(creative.getOffer(), offer)
                || !Objects.equals(creative.getCaption(), caption)
                || !Objects.equals(creative.getLinkUrl(), link);

        creative.setTitle(request.title().trim());
        creative.setProductId(request.productId());
        creative.setCampaignId(request.campaignId());
        creative.setOffer(offer);
        creative.setCaption(caption);
        creative.setLinkUrl(link);
        Creative saved = creativeRepository.save(creative);

        // keep the text of the current version the same as the creative
        versionRepository.findByCreativeIdAndVersionNo(id, saved.getCurrentVersion()).ifPresent(version -> {
            version.setOffer(offer);
            version.setCaption(caption);
            version.setLinkUrl(link);
            versionRepository.save(version);
        });

        auditService.record(AuditCategory.APPROVAL, saved.getClientId(), saved.getId(), "Updated creative " + saved.getTitle());
        if (contentChanged && saved.getStatus() == CreativeStatus.APPROVED) {
            sendForApproval(saved, "Offer, caption or link changed after approval. Sent for re-approval.");
        }
        return creativeMapper.toResponse(saved);
    }

    @Override
    public CreativeResponse newVersion(Long id, CreativeVersionRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Creative creative = findCreative(id);
        clientAccessService.assertCanAccess(creative.getClientId());

        if (creative.getStatus() == CreativeStatus.WAITING_FOR_APPROVAL) {
            throw new ConflictException("The client is still deciding on the current version");
        }
        List<MediaFile> media = loadMedia(creative.getClientId(), creative.getFormat(), request.mediaFileIds(), true);

        if (request.offer() != null) {
            creative.setOffer(blankToNull(request.offer()));
        }
        if (request.caption() != null) {
            creative.setCaption(blankToNull(request.caption()));
        }
        if (request.link() != null) {
            creative.setLinkUrl(blankToNull(request.link()));
        }
        int next = creative.getCurrentVersion() + 1;
        creative.setCurrentVersion(next);
        Creative saved = creativeRepository.save(creative);
        saveVersion(saved, next, blankToNull(request.note()), media);

        String note = blankToNull(request.note());
        auditService.record(AuditCategory.APPROVAL, saved.getClientId(), saved.getId(),
                "Uploaded v" + next + " of creative " + saved.getTitle() + (note == null ? "" : ": " + note));
        sendForApproval(saved, note == null ? "Submitted v" + next + " for client approval" : note);
        return creativeMapper.toResponse(saved);
    }

    @Override
    public CreativeResponse submit(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Creative creative = findCreative(id);
        clientAccessService.assertCanAccess(creative.getClientId());

        if (creative.getStatus() != CreativeStatus.DRAFT) {
            throw new ConflictException("Only a draft can be submitted. Upload a new version instead");
        }
        CreativeVersion version = versionRepository.findByCreativeIdAndVersionNo(id, creative.getCurrentVersion())
                .orElseThrow(() -> new NotFoundException("Version not found"));
        if (!versionMediaRepository.existsByCreativeVersionId(version.getId())) {
            throw new ValidationException("Attach the image or video before submitting. Upload a new version with files");
        }
        sendForApproval(creative, "Submitted v" + creative.getCurrentVersion() + " for client approval");
        return creativeMapper.toResponse(creative);
    }

    @Override
    public CreativeResponse approve(Long id, CreativeDecisionRequest request) {
        return decide(id, request, true);
    }

    @Override
    public CreativeResponse requestChanges(Long id, CreativeDecisionRequest request) {
        return decide(id, request, false);
    }

    @Override
    public void remind(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Creative creative = findCreative(id);
        clientAccessService.assertCanAccess(creative.getClientId());

        if (creative.getStatus() != CreativeStatus.WAITING_FOR_APPROVAL) {
            throw new ConflictException("Only a creative that is waiting for approval can be reminded");
        }
        notificationService.notifyClient(creative.getClientId(), notice(NotificationType.APPROVAL,
                "Reminder: creative waiting for your approval", creative.getTitle() + " (v" + creative.getCurrentVersion() + ")", creative));
    }

    @Override
    public CreativeCommentResponse addComment(Long id, CreativeCommentRequest request) {
        currentUserService.assertAnyRole(CAN_COMMENT);

        Creative creative = findCreative(id);
        clientAccessService.assertCanAccess(creative.getClientId());

        Role role = currentUserService.getRole();
        CreativeComment comment = new CreativeComment();
        comment.setClientId(creative.getClientId());
        comment.setCreativeId(id);
        comment.setText(request.text().trim());
        comment.setAuthorRole(role.name());
        CreativeComment saved = commentRepository.save(comment);

        String title = "New comment on " + creative.getTitle();
        if (role.isClientRole()) {
            notificationService.notifyAgencyTeam(creative.getClientId(),
                    notice(NotificationType.RESPONSE, title, cut(saved.getText(), 200), creative));
        } else if (creative.getStatus() != CreativeStatus.DRAFT) {
            notificationService.notifyClient(creative.getClientId(),
                    notice(NotificationType.GENERAL, title, cut(saved.getText(), 200), creative));
        }
        return creativeMapper.toCommentResponses(List.of(saved)).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public void assertApprovedForPublish(Long clientId, Collection<Long> creativeIds) {
        clientAccessService.assertCanAccess(clientId);

        if (creativeIds == null || creativeIds.isEmpty()) {
            throw new ValidationException("Attach at least one approved creative");
        }
        Set<Long> unique = new LinkedHashSet<>(creativeIds);
        List<Creative> found = creativeRepository.findByClientIdAndIdIn(clientId, unique);
        if (found.size() != unique.size()) {
            throw new NotFoundException("A creative was not found for this client");
        }
        List<String> notApproved = new ArrayList<>();
        for (Creative creative : found) {
            if (creative.getStatus() != CreativeStatus.APPROVED) {
                notApproved.add(creative.getTitle() + " (" + creative.getStatus().getLabel() + ")");
            }
        }
        if (!notApproved.isEmpty()) {
            throw new ConflictException("These creatives are not approved: " + String.join(", ", notApproved));
        }
    }

    // ------------------------------------------------------------------ approval flow

    private CreativeResponse decide(Long id, CreativeDecisionRequest request, boolean approve) {
        currentUserService.assertAnyRole(CAN_DECIDE);

        Creative creative = findCreative(id);
        clientAccessService.assertCanAccess(creative.getClientId());

        if (creative.getStatus() == CreativeStatus.OUTDATED) {
            throw new ConflictException("This creative is outdated because a price changed. Upload a new version first");
        }
        if (creative.getStatus() != CreativeStatus.WAITING_FOR_APPROVAL) {
            throw new ConflictException("Only a creative that is waiting for approval can get a decision. Current status: "
                    + creative.getStatus().getLabel());
        }
        String comment = request == null ? null : blankToNull(request.comment());
        if (!approve && comment == null) {
            throw new ValidationException("Write what must be changed");
        }
        // Agency staff may record a decision the client gave outside the CRM. They must name the client person.
        boolean byAgency = currentUserService.getRole().isStaff();
        String decidedBy;
        if (byAgency) {
            decidedBy = request == null ? null : blankToNull(request.decidedByName());
            if (decidedBy == null) {
                throw new ValidationException("Enter the name of the client person who gave this decision");
            }
        } else {
            decidedBy = currentUserName();
        }
        Instant now = Instant.now();
        creative.setStatus(approve ? CreativeStatus.APPROVED : CreativeStatus.CHANGES_REQUESTED);
        creative.setDecidedByName(decidedBy);
        creative.setDecidedAt(now);
        creative.setSubmittedAt(null);
        creative.setOutdatedReason(null);
        Creative saved = creativeRepository.save(creative);

        record(saved, approve ? ApprovalAction.APPROVED : ApprovalAction.CHANGES_REQUESTED, comment, decidedBy, byAgency);

        String verb = approve ? "approved" : "asked for changes on";
        auditService.record(AuditCategory.APPROVAL, saved.getClientId(), saved.getId(),
                "Client " + verb + " creative " + saved.getTitle() + " v" + saved.getCurrentVersion() + " (" + decidedBy + ")"
                        + (byAgency ? ". Recorded by agency staff" : "") + (comment == null ? "" : ". Comment: " + comment));
        notificationService.notifyAgencyTeam(saved.getClientId(), notice(NotificationType.RESPONSE,
                (approve ? "Creative approved: " : "Changes requested: ") + saved.getTitle(),
                decidedBy + (comment == null ? "" : ": " + cut(comment, 300)), saved));
        return creativeMapper.toResponse(saved);
    }

    /** Moves the creative to WAITING_FOR_APPROVAL, writes history and tells the client. */
    private void sendForApproval(Creative creative, String comment) {
        creative.setStatus(CreativeStatus.WAITING_FOR_APPROVAL);
        creative.setSubmittedAt(Instant.now());
        creative.setOutdatedReason(null);
        creative.setDecidedByName(null);
        creative.setDecidedAt(null);
        Creative saved = creativeRepository.save(creative);

        record(saved, ApprovalAction.SUBMITTED, comment, null, false);
        auditService.record(AuditCategory.APPROVAL, saved.getClientId(), saved.getId(),
                "Sent creative " + saved.getTitle() + " v" + saved.getCurrentVersion() + " for client approval");
        notificationService.notifyClient(saved.getClientId(), notice(NotificationType.APPROVAL,
                "Creative waiting for your approval", saved.getTitle() + " (v" + saved.getCurrentVersion() + ")", saved));
    }

    // ------------------------------------------------------------------ helpers

    private void record(Creative creative, ApprovalAction action, String comment, String decidedBy, boolean byAgency) {
        ApprovalRecord record = new ApprovalRecord();
        record.setClientId(creative.getClientId());
        record.setCreativeId(creative.getId());
        record.setVersionNo(creative.getCurrentVersion());
        record.setAction(action);
        record.setComment(cut(comment, 500));
        record.setDecidedByName(decidedBy);
        record.setRecordedByAgency(byAgency);
        approvalRepository.save(record);
    }

    private void saveVersion(Creative creative, int versionNo, String note, List<MediaFile> media) {
        CreativeVersion version = new CreativeVersion();
        version.setClientId(creative.getClientId());
        version.setCreativeId(creative.getId());
        version.setVersionNo(versionNo);
        version.setNote(cut(note, 300));
        version.setOffer(creative.getOffer());
        version.setCaption(creative.getCaption());
        version.setLinkUrl(creative.getLinkUrl());
        CreativeVersion saved = versionRepository.save(version);

        int order = 0;
        for (MediaFile file : media) {
            CreativeVersionMedia link = new CreativeVersionMedia();
            link.setClientId(creative.getClientId());
            link.setCreativeVersionId(saved.getId());
            link.setMediaFileId(file.getId());
            link.setSortOrder(order++);
            versionMediaRepository.save(link);
        }
    }

    /**
     * Loads the chosen files of this client in the order given and checks them against the format:
     * Image = 1 image, Video = 1 video, Carousel = 2 to 10 images.
     * With required = false, an empty list is allowed (a draft without files).
     */
    private List<MediaFile> loadMedia(Long clientId, CreativeFormat format, List<Long> mediaFileIds, boolean required) {
        if (mediaFileIds == null || mediaFileIds.isEmpty()) {
            if (required) {
                throw new ValidationException("Choose the " + (format == CreativeFormat.VIDEO ? "video" : "image")
                        + " file(s) from the Media library first");
            }
            return new ArrayList<>();
        }
        Set<Long> unique = new LinkedHashSet<>(mediaFileIds);
        List<MediaFile> found = mediaFileRepository.findByClientIdAndIdIn(clientId, unique);
        if (found.size() != unique.size()) {
            throw new ValidationException("A selected file was not found in this client's media library");
        }
        Map<Long, MediaFile> byId = new HashMap<>();
        for (MediaFile file : found) {
            byId.put(file.getId(), file);
        }
        List<MediaFile> ordered = new ArrayList<>();
        for (Long fileId : unique) {
            ordered.add(byId.get(fileId));
        }
        switch (format) {
            case IMAGE -> {
                if (ordered.size() != 1 || ordered.get(0).getMediaType() != MediaType.IMAGE) {
                    throw new ValidationException("An Image creative needs exactly 1 image file");
                }
            }
            case VIDEO -> {
                if (ordered.size() != 1 || ordered.get(0).getMediaType() != MediaType.VIDEO) {
                    throw new ValidationException("A Video creative needs exactly 1 video file");
                }
            }
            case CAROUSEL -> {
                if (ordered.size() < 2 || ordered.size() > MAX_CAROUSEL_SLIDES) {
                    throw new ValidationException("A Carousel needs 2 to " + MAX_CAROUSEL_SLIDES + " images");
                }
                for (MediaFile file : ordered) {
                    if (file.getMediaType() != MediaType.IMAGE) {
                        throw new ValidationException("Every carousel slide must be an image");
                    }
                }
            }
        }
        return ordered;
    }

    private void checkProduct(Long clientId, Long productId) {
        if (productId == null) {
            return;
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ValidationException("Product not found"));
        if (!product.getClientId().equals(clientId)) {
            throw new ValidationException("Product belongs to another client");
        }
    }

    private void checkCampaign(Long clientId, Long campaignId) {
        if (campaignId != null && !campaignRepository.existsByIdAndClientId(campaignId, clientId)) {
            throw new ValidationException("Campaign not found for this client");
        }
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    /** Loads the creative, checks client access, and hides drafts from client users. */
    private Creative findCreative(Long id) {
        Creative creative = creativeRepository.findById(id).orElseThrow(() -> new NotFoundException("Creative not found"));
        clientAccessService.assertCanAccess(creative.getClientId());
        if (currentUserService.getRole().isClientRole() && creative.getStatus() == CreativeStatus.DRAFT) {
            throw new NotFoundException("Creative not found");
        }
        return creative;
    }

    private String currentUserName() {
        return userRepository.findById(currentUserService.getUserId()).map(User::getFullName).orElse("Unknown");
    }

    private NotificationRequest notice(NotificationType type, String title, String message, Creative creative) {
        return new NotificationRequest(type, cut(title, 150), cut(message, 500), creative.getId(),
                "creatives.html?id=" + creative.getId());
    }

    private CreativeHistoryResponse line(String kind, String text, Long userId, Map<Long, User> users, String roleName,
                                         Integer versionNo, Instant at) {
        User user = userId == null ? null : users.get(userId);
        String name = userId == null ? "System" : (user == null ? "Unknown" : user.getFullName());
        String role = roleName != null ? Role.fromLabel(roleName).getLabel()
                : (user == null ? "System" : user.getRole().getLabel());
        return new CreativeHistoryResponse(kind, text, userId, name, role, versionNo, at);
    }

    private Sort sortOf(String sort) {
        String key = sort == null ? "new" : sort.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "old" -> Sort.by("id").ascending();
            case "name" -> Sort.by("title").ascending();
            default -> Sort.by("id").descending();
        };
    }

    private static void addId(Set<Long> ids, Long id) {
        if (id != null) {
            ids.add(id);
        }
    }

    private static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}