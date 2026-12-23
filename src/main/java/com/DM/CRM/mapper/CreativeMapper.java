package com.DM.CRM.mapper;

import com.DM.CRM.dto.responseDto.CreativeCommentResponse;
import com.DM.CRM.dto.responseDto.CreativeMediaResponse;
import com.DM.CRM.dto.responseDto.CreativeResponse;
import com.DM.CRM.dto.responseDto.CreativeVersionResponse;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.Creative;
import com.DM.CRM.entity.CreativeComment;
import com.DM.CRM.entity.CreativeVersion;
import com.DM.CRM.entity.CreativeVersionMedia;
import com.DM.CRM.entity.MediaFile;
import com.DM.CRM.entity.Product;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.CreativeStatus;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CreativeVersionMediaRepository;
import com.DM.CRM.repository.CreativeVersionRepository;
import com.DM.CRM.repository.MediaFileRepository;
import com.DM.CRM.repository.ProductRepository;
import com.DM.CRM.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Entity to response, written by hand, for creatives, versions and comments.
 * Lists use one query per kind of data (clients, products, files, users), never one per row.
 */
@Component
public class CreativeMapper {

    private final ClientRepository clientRepository;
    private final CampaignRepository campaignRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final MediaFileRepository mediaFileRepository;
    private final CreativeVersionRepository versionRepository;
    private final CreativeVersionMediaRepository versionMediaRepository;

    public CreativeMapper(ClientRepository clientRepository,
                          CampaignRepository campaignRepository,
                          ProductRepository productRepository,
                          UserRepository userRepository,
                          MediaFileRepository mediaFileRepository,
                          CreativeVersionRepository versionRepository,
                          CreativeVersionMediaRepository versionMediaRepository) {
        this.clientRepository = clientRepository;
        this.campaignRepository = campaignRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.mediaFileRepository = mediaFileRepository;
        this.versionRepository = versionRepository;
        this.versionMediaRepository = versionMediaRepository;
    }

    // ---------------- creative

    public CreativeResponse toResponse(Creative creative) {
        return toResponses(List.of(creative)).get(0);
    }

    public List<CreativeResponse> toResponses(List<Creative> creatives) {
        if (creatives.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> creativeIds = new HashSet<>();
        Set<Long> clientIds = new HashSet<>();
        Set<Long> productIds = new HashSet<>();
        Set<Long> campaignIds = new HashSet<>();
        for (Creative creative : creatives) {
            if (creative.getCampaignId() != null) {
                campaignIds.add(creative.getCampaignId());
            }
            creativeIds.add(creative.getId());
            clientIds.add(creative.getClientId());
            if (creative.getProductId() != null) {
                productIds.add(creative.getProductId());
            }
        }
        Map<Long, String> clientNames = new HashMap<>();
        for (Client client : clientRepository.findAllById(clientIds)) {
            clientNames.put(client.getId(), client.getName());
        }
        Map<Long, String> productNames = new HashMap<>();
        if (!productIds.isEmpty()) {
            for (Product product : productRepository.findAllById(productIds)) {
                productNames.put(product.getId(), product.getName());
            }
        }
        Map<Long, String> campaignNames = new HashMap<>();
        if (!campaignIds.isEmpty()) {
            for (Campaign campaign : campaignRepository.findAllById(campaignIds)) {
                campaignNames.put(campaign.getId(), campaign.getName());
            }
        }
        // files of the current version of every creative
        Map<Long, Long> versionToCreative = new HashMap<>();
        for (CreativeVersion version : versionRepository.findCurrentVersions(creativeIds)) {
            versionToCreative.put(version.getId(), version.getCreativeId());
        }
        Map<Long, List<CreativeMediaResponse>> mediaByCreative = new HashMap<>();
        if (!versionToCreative.isEmpty()) {
            Map<Long, List<CreativeMediaResponse>> byVersion = mediaByVersion(versionToCreative.keySet());
            for (Map.Entry<Long, List<CreativeMediaResponse>> entry : byVersion.entrySet()) {
                mediaByCreative.put(versionToCreative.get(entry.getKey()), entry.getValue());
            }
        }
        List<CreativeResponse> result = new ArrayList<>();
        for (Creative creative : creatives) {
            result.add(build(creative, clientNames.get(creative.getClientId()),
                    productNames.get(creative.getProductId()),
                    campaignNames.get(creative.getCampaignId()),
                    mediaByCreative.getOrDefault(creative.getId(), new ArrayList<>())));
        }
        return result;
    }

    // ---------------- versions

    public List<CreativeVersionResponse> toVersionResponses(List<CreativeVersion> versions) {
        Set<Long> versionIds = new HashSet<>();
        Set<Long> userIds = new HashSet<>();
        for (CreativeVersion version : versions) {
            versionIds.add(version.getId());
            if (version.getCreatedBy() != null) {
                userIds.add(version.getCreatedBy());
            }
        }
        Map<Long, List<CreativeMediaResponse>> media = versionIds.isEmpty() ? new HashMap<>() : mediaByVersion(versionIds);
        Map<Long, String> names = userNames(userIds);
        List<CreativeVersionResponse> result = new ArrayList<>();
        for (CreativeVersion version : versions) {
            result.add(new CreativeVersionResponse(
                    version.getId(),
                    version.getVersionNo(),
                    version.getNote(),
                    version.getOffer(),
                    version.getCaption(),
                    version.getLinkUrl(),
                    media.getOrDefault(version.getId(), new ArrayList<>()),
                    version.getCreatedBy(),
                    version.getCreatedBy() == null ? "System" : names.getOrDefault(version.getCreatedBy(), "Unknown"),
                    version.getCreatedAt()));
        }
        return result;
    }

    // ---------------- comments

    public List<CreativeCommentResponse> toCommentResponses(List<CreativeComment> comments) {
        Set<Long> userIds = new HashSet<>();
        for (CreativeComment comment : comments) {
            if (comment.getCreatedBy() != null) {
                userIds.add(comment.getCreatedBy());
            }
        }
        Map<Long, String> names = userNames(userIds);
        return comments.stream().map(comment -> new CreativeCommentResponse(
                comment.getId(),
                comment.getCreativeId(),
                comment.getText(),
                comment.getCreatedBy(),
                comment.getCreatedBy() == null ? "System" : names.getOrDefault(comment.getCreatedBy(), "Unknown"),
                comment.getAuthorRole(),
                comment.getCreatedAt())).toList();
    }

    /** User id to full name, one query. */
    public Map<Long, String> userNames(Set<Long> userIds) {
        Map<Long, String> names = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User user : userRepository.findAllById(userIds)) {
                names.put(user.getId(), user.getFullName());
            }
        }
        return names;
    }

    // ---------------- helpers

    private Map<Long, List<CreativeMediaResponse>> mediaByVersion(Set<Long> versionIds) {
        List<CreativeVersionMedia> links = versionMediaRepository.findByCreativeVersionIdInOrderBySortOrderAsc(versionIds);
        Set<Long> mediaIds = new HashSet<>();
        for (CreativeVersionMedia link : links) {
            mediaIds.add(link.getMediaFileId());
        }
        Map<Long, MediaFile> files = new HashMap<>();
        for (MediaFile file : mediaFileRepository.findAllById(mediaIds)) {
            files.put(file.getId(), file);
        }
        Map<Long, List<CreativeMediaResponse>> result = new HashMap<>();
        for (CreativeVersionMedia link : links) {
            MediaFile file = files.get(link.getMediaFileId());
            if (file == null) {
                continue;
            }
            String base = "/api/media/" + file.getId();
            result.computeIfAbsent(link.getCreativeVersionId(), key -> new ArrayList<>()).add(new CreativeMediaResponse(
                    file.getId(),
                    file.getName(),
                    file.getMediaType(),
                    file.hasThumbnail() ? base + "/thumbnail" : null,
                    base + "/download"));
        }
        return result;
    }

    private CreativeResponse build(Creative creative, String clientName, String productName, String campaignName,
                                   List<CreativeMediaResponse> media) {
        Integer waitingDays = null;
        if (creative.getStatus() == CreativeStatus.WAITING_FOR_APPROVAL && creative.getSubmittedAt() != null) {
            waitingDays = (int) Duration.between(creative.getSubmittedAt(), Instant.now()).toDays();
        }
        return new CreativeResponse(
                creative.getId(),
                creative.getClientId(),
                clientName,
                creative.getProductId(),
                productName,
                creative.getCampaignId(),
                campaignName,
                creative.getTitle(),
                creative.getFormat(),
                creative.getFormat().getLabel(),
                creative.getCurrentVersion(),
                creative.getStatus(),
                creative.getStatus().getLabel(),
                creative.getOffer(),
                creative.getCaption(),
                creative.getLinkUrl(),
                creative.getOutdatedReason(),
                waitingDays,
                creative.getDecidedByName(),
                creative.getDecidedAt(),
                media,
                creative.getCreatedAt(),
                creative.getUpdatedAt());
    }
}