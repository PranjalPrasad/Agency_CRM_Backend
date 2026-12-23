package com.DM.CRM.mapper;

import com.DM.CRM.enums.MediaType;

import com.DM.CRM.util.MediaFileUtil;

import com.DM.CRM.dto.responseDto.MediaFileResponse;
import com.DM.CRM.dto.responseDto.MediaFolderResponse;
import com.DM.CRM.entity.MediaFile;
import com.DM.CRM.entity.MediaFolder;
import com.DM.CRM.entity.User;
import com.DM.CRM.repository.MediaFolderRepository;
import com.DM.CRM.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Entity to response, written by hand, for media folders and files.
 */
@Component
public class MediaMapper {

    private final MediaFolderRepository folderRepository;
    private final UserRepository userRepository;

    public MediaMapper(MediaFolderRepository folderRepository, UserRepository userRepository) {
        this.folderRepository = folderRepository;
        this.userRepository = userRepository;
    }

    // ---------------- folder

    public MediaFolderResponse toResponse(MediaFolder folder, long fileCount) {
        return new MediaFolderResponse(folder.getId(), folder.getClientId(), folder.getName(), fileCount, folder.getCreatedAt());
    }

    // ---------------- file

    public MediaFileResponse toResponse(MediaFile file) {
        return toFileResponses(List.of(file)).get(0);
    }

    /** One query for all folder names and one for all user names, instead of one per file. */
    public List<MediaFileResponse> toFileResponses(List<MediaFile> files) {
        Set<Long> folderIds = new HashSet<>();
        Set<Long> userIds = new HashSet<>();
        for (MediaFile file : files) {
            if (file.getFolderId() != null) {
                folderIds.add(file.getFolderId());
            }
            if (file.getCreatedBy() != null) {
                userIds.add(file.getCreatedBy());
            }
        }
        Map<Long, String> folderNames = new HashMap<>();
        if (!folderIds.isEmpty()) {
            for (MediaFolder folder : folderRepository.findByIdIn(folderIds)) {
                folderNames.put(folder.getId(), folder.getName());
            }
        }
        Map<Long, String> userNames = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User user : userRepository.findAllById(userIds)) {
                userNames.put(user.getId(), user.getFullName());
            }
        }
        List<MediaFileResponse> result = new ArrayList<>();
        for (MediaFile file : files) {
            result.add(build(file, folderNames.get(file.getFolderId()), userNames.get(file.getCreatedBy())));
        }
        return result;
    }

    /** "a, b, c" stored text to a list. */
    public static List<String> splitTags(String tags) {
        List<String> result = new ArrayList<>();
        if (tags == null || tags.isBlank()) {
            return result;
        }
        for (String part : tags.split(",")) {
            String tag = part.trim();
            if (!tag.isEmpty()) {
                result.add(tag);
            }
        }
        return result;
    }

    private MediaFileResponse build(MediaFile file, String folderName, String uploaderName) {
        String meta;
        if (file.getWidth() != null && file.getHeight() != null) {
            meta = file.getWidth() + " x " + file.getHeight();
        } else {
            meta = switch (file.getMediaType()) {
                case IMAGE -> "Image file";
                case VIDEO -> "Video file";
                case DOCUMENT -> "Document";
            };
        }
        String base = "/api/media/" + file.getId();
        return new MediaFileResponse(
                file.getId(),
                file.getClientId(),
                file.getFolderId(),
                folderName,
                file.getName(),
                file.getMediaType(),
                file.getMediaType().getLabel(),
                file.getContentType(),
                file.getSizeBytes(),
                file.getWidth(),
                file.getHeight(),
                meta,
                splitTags(file.getTags()),
                base + "/download",
                file.hasThumbnail() ? base + "/thumbnail" : null,
                file.getCreatedBy(),
                file.getCreatedBy() == null ? "System" : userNames(uploaderName),
                file.getCreatedAt(),
                file.getUpdatedAt(),
                showsAsPicture(file) ? base + "/image" : null,
                file.hasThumbnail() ? base + "/thumb" : null);
    }

    /** Database pictures and old disk pictures of a safe type (not SVG, which can carry scripts). */
    private static boolean showsAsPicture(MediaFile file) {
        return file.getMediaType() == MediaType.IMAGE
                && (file.isImageInDb() || MediaFileUtil.canShowInline(MediaFileUtil.extensionOf(file.getName())));
    }

    private static String userNames(String name) {
        return name == null ? "Unknown" : name;
    }
}