package com.DM.CRM.service.serviceImpl;

import java.util.IdentityHashMap;

import org.springframework.core.io.ByteArrayResource;

import com.DM.CRM.repository.MediaFileDataRepository;

import com.DM.CRM.entity.MediaFileData;

import com.DM.CRM.dto.responseDto.StoredImage;

import com.DM.CRM.dto.responseDto.ProcessedImage;

import com.DM.CRM.service.ImageService;

import com.DM.CRM.dto.requestDto.MediaFileUpdateRequest;
import com.DM.CRM.dto.requestDto.MediaMoveRequest;
import com.DM.CRM.dto.responseDto.MediaDownloadResponse;
import com.DM.CRM.dto.responseDto.MediaFileResponse;
import com.DM.CRM.dto.responseDto.MediaStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.MediaFile;
import com.DM.CRM.entity.MediaFolder;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.MediaType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.MediaMapper;
import com.DM.CRM.provider.FileStorageProvider;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.MediaFileRepository;
import com.DM.CRM.repository.MediaFolderRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.MediaFileService;
import com.DM.CRM.util.ImageUtil;
import com.DM.CRM.util.MediaFileUtil;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Step 8: media library files.
 * Rule order: role check, client access check, work, audit.
 * Files are checked BEFORE anything is stored: allowed type, size, real file signature, picture size.
 * Bytes go through FileStorageProvider, so moving to R2 later changes no code here.
 */
@Service
@Transactional
public class MediaFileServiceImpl implements MediaFileService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER, Role.CLIENT_ADMIN};
    private static final long STORAGE_LIMIT_BYTES = 10L * 1024 * 1024 * 1024; // 10 GB per client, as the Media screen shows
    private static final int MAX_FILES_PER_UPLOAD = 20;
    private static final int MAX_TAGS = 10;
    private static final int MAX_TAG_LENGTH = 30;
    /** Extensions that go into the database (the same checks and limit as logos). SVG stays on disk: it can carry scripts. */
    private static final Set<String> DB_IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");

    private final MediaFileRepository fileRepository;
    private final MediaFolderRepository folderRepository;
    private final ClientRepository clientRepository;
    private final FileStorageProvider storage;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final MediaMapper mediaMapper;
    private final AuditService auditService;
    private final ImageService imageService;
    private final MediaFileDataRepository dataRepository;

    public MediaFileServiceImpl(MediaFileRepository fileRepository,
                                MediaFolderRepository folderRepository,
                                ClientRepository clientRepository,
                                FileStorageProvider storage,
                                CurrentUserService currentUserService,
                                ClientAccessService clientAccessService,
                                MediaMapper mediaMapper,
                                AuditService auditService,
                                ImageService imageService,
                                MediaFileDataRepository dataRepository) {
        this.fileRepository = fileRepository;
        this.folderRepository = folderRepository;
        this.clientRepository = clientRepository;
        this.storage = storage;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.mediaMapper = mediaMapper;
        this.auditService = auditService;
        this.imageService = imageService;
        this.dataRepository = dataRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MediaFileResponse> list(Long clientId, String q, Long folderId, MediaType type,
                                                String sort, int page, int size) {
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sortOf(sort));
        Page<MediaFile> result = fileRepository.search(clientId, folderId, type, blankToNull(q), pageable);
        return PageResponse.of(mediaMapper.toFileResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public MediaStatsResponse stats(Long clientId) {
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        return new MediaStatsResponse(
                fileRepository.countByClientId(clientId),
                fileRepository.countByClientIdAndMediaType(clientId, MediaType.IMAGE),
                fileRepository.countByClientIdAndMediaType(clientId, MediaType.VIDEO),
                fileRepository.countByClientIdAndMediaType(clientId, MediaType.DOCUMENT),
                fileRepository.sumSizeByClientId(clientId),
                STORAGE_LIMIT_BYTES);
    }

    @Override
    public List<MediaFileResponse> upload(Long clientId, Long folderId, String tags, List<MultipartFile> files) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        MediaFolder folder = folderId == null ? null : findFolderOfClient(clientId, folderId);
        if (files == null || files.isEmpty()) {
            throw new ValidationException("Choose at least one file");
        }
        if (files.size() > MAX_FILES_PER_UPLOAD) {
            throw new ValidationException("You can upload at most " + MAX_FILES_PER_UPLOAD + " files at a time");
        }
        String tagText = normalizeTags(tags);

        // 1. check every file first, so a bad file never leaves the others half uploaded
        long incoming = 0;
        Map<MultipartFile, ProcessedImage> pictures = new IdentityHashMap<>();
        for (MultipartFile file : files) {
            if (isDatabaseImage(file)) {
                pictures.put(file, checkPicture(file));
            } else {
                validate(file);
            }
            incoming += file.getSize();
        }
        if (fileRepository.sumSizeByClientId(clientId) + incoming > STORAGE_LIMIT_BYTES) {
            throw new ValidationException("Storage limit of this client is full");
        }

        // 2. store the bytes and save the rows. If anything fails, remove the bytes already written.
        List<String> storedKeys = new ArrayList<>();
        try {
            List<MediaFile> saved = new ArrayList<>();
            for (MultipartFile file : files) {
                ProcessedImage picture = pictures.get(file);
                saved.add(picture != null
                        ? storePicture(clientId, folderId, tagText, file, picture)
                        : storeOne(clientId, folderId, tagText, file, storedKeys));
            }
            for (MediaFile file : saved) {
                auditService.record(AuditCategory.CLIENT, clientId, file.getId(),
                        "Uploaded media " + file.getName() + (folder == null ? "" : " to folder " + folder.getName()));
            }
            return mediaMapper.toFileResponses(saved);
        } catch (RuntimeException ex) {
            for (String key : storedKeys) {
                try {
                    storage.delete(key);
                } catch (RuntimeException ignored) {
                    // the original error is more useful than a failed clean up
                }
            }
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public MediaFileResponse get(Long id) {
        MediaFile file = findFile(id);
        clientAccessService.assertCanAccess(file.getClientId());

        return mediaMapper.toResponse(file);
    }

    @Override
    public MediaFileResponse update(Long id, MediaFileUpdateRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        MediaFile file = findFile(id);
        clientAccessService.assertCanAccess(file.getClientId());

        if (request.folderId() != null) {
            findFolderOfClient(file.getClientId(), request.folderId());
        }
        // the file keeps its real extension, so a download never gets a wrong one
        String ext = MediaFileUtil.extensionOf(file.getName());
        String name = MediaFileUtil.cleanName(request.name());
        if (!MediaFileUtil.extensionOf(name).equals(ext)) {
            name = MediaFileUtil.cleanName(name + "." + ext);
        }
        String oldName = file.getName();
        file.setName(name);
        file.setFolderId(request.folderId());
        file.setTags(normalizeTags(request.tags()));
        MediaFile saved = fileRepository.save(file);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(),
                "Updated media " + oldName + (oldName.equals(saved.getName()) ? "" : " (now " + saved.getName() + ")"));
        return mediaMapper.toResponse(saved);
    }

    @Override
    public List<MediaFileResponse> move(Long clientId, MediaMoveRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        MediaFolder folder = request.folderId() == null ? null : findFolderOfClient(clientId, request.folderId());
        Set<Long> ids = new LinkedHashSet<>(request.ids());
        List<MediaFile> files = fileRepository.findByClientIdAndIdIn(clientId, ids);
        if (files.size() != ids.size()) {
            throw new NotFoundException("Some files were not found for this client");
        }
        for (MediaFile file : files) {
            file.setFolderId(request.folderId());
        }
        List<MediaFile> saved = fileRepository.saveAll(files);

        auditService.record(AuditCategory.CLIENT, clientId, request.folderId(),
                "Moved " + saved.size() + " media file(s) to " + (folder == null ? "no folder" : "folder " + folder.getName()));
        return mediaMapper.toFileResponses(saved);
    }

    @Override
    public void delete(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        MediaFile file = findFile(id);
        clientAccessService.assertCanAccess(file.getClientId());

        // Step 9: before deleting, refuse when a creative still uses this file.
        if (file.isImageInDb()) {
            dataRepository.deleteByMediaFileId(file.getId());
        }
        fileRepository.delete(file);

        auditService.record(AuditCategory.CLIENT, file.getClientId(), file.getId(), "Deleted media " + file.getName());

        // Last, so a failed database step never leaves a row without its file.
        if (file.getStoredPath() != null) {
            storage.delete(file.getStoredPath());
        }
        if (file.getThumbPath() != null) {
            storage.delete(file.getThumbPath());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public MediaDownloadResponse download(Long id, boolean inline) {
        MediaFile file = findFile(id);
        clientAccessService.assertCanAccess(file.getClientId());

        String ext = MediaFileUtil.extensionOf(file.getName());
        Resource resource = file.isImageInDb()
                ? new ByteArrayResource(originalOf(file).bytes())
                : storage.load(file.getStoredPath());
        return new MediaDownloadResponse(resource, file.getName(), file.getContentType(),
                inline && MediaFileUtil.canShowInline(ext));
    }

    @Override
    @Transactional(readOnly = true)
    public MediaDownloadResponse thumbnail(Long id) {
        MediaFile file = findFile(id);
        clientAccessService.assertCanAccess(file.getClientId());

        if (file.isImageInDb()) {
            StoredImage thumb = thumbOf(file);
            return new MediaDownloadResponse(new ByteArrayResource(thumb.bytes()),
                    "thumbnail-" + file.getId() + "." + extensionOfContentType(thumb.contentType()), thumb.contentType(), true);
        }
        if (file.getThumbPath() == null) {
            throw new NotFoundException("This file has no thumbnail");
        }
        String ext = MediaFileUtil.extensionOf(file.getThumbPath());
        return new MediaDownloadResponse(storage.load(file.getThumbPath()), "thumbnail-" + file.getId() + "." + ext,
                MediaFileUtil.contentTypeOf(ext), true);
    }

    @Override
    @Transactional(readOnly = true)
    public StoredImage image(Long id) {
        MediaFile file = findFile(id);
        clientAccessService.assertCanAccess(file.getClientId());
        return pictureOf(file);
    }

    @Override
    @Transactional(readOnly = true)
    public StoredImage thumb(Long id) {
        MediaFile file = findFile(id);
        clientAccessService.assertCanAccess(file.getClientId());
        if (file.isImageInDb()) {
            return thumbOf(file);
        }
        if (file.getThumbPath() == null) {
            // an old disk picture without a thumbnail: the picture itself
            return pictureOf(file);
        }
        String ext = MediaFileUtil.extensionOf(file.getThumbPath());
        return new StoredImage(readBytes(storage.load(file.getThumbPath())), MediaFileUtil.contentTypeOf(ext), diskEtag(file) + "-t");
    }

    @Override
    @Transactional(readOnly = true)
    public MediaDownloadResponse publicFile(Long id) {
        MediaFile file = findFile(id);
        if (file.getMediaType() != MediaType.IMAGE && file.getMediaType() != MediaType.VIDEO) {
            throw new NotFoundException("File not found");
        }
        String ext = MediaFileUtil.extensionOf(file.getName());
        Resource resource = file.isImageInDb()
                ? new ByteArrayResource(originalOf(file).bytes())
                : storage.load(file.getStoredPath());
        return new MediaDownloadResponse(resource, file.getName(), file.getContentType(), MediaFileUtil.canShowInline(ext));
    }

    // ------------------------------------------------------------------ picture helpers

    private boolean isDatabaseImage(MultipartFile file) {
        String ext = MediaFileUtil.extensionOf(MediaFileUtil.cleanName(file.getOriginalFilename()));
        return DB_IMAGE_EXTENSIONS.contains(ext);
    }

    /** Runs the shared picture checks. The real type must match the extension: a text file renamed .png is refused. */
    private ProcessedImage checkPicture(MultipartFile file) {
        String name = MediaFileUtil.cleanName(file.getOriginalFilename());
        String ext = MediaFileUtil.extensionOf(name);
        ProcessedImage picture = imageService.process(file);
        String real = picture.extension();
        boolean sameKind = real.equals(ext) || ("jpg".equals(real) && "jpeg".equals(ext));
        if (!sameKind) {
            throw new ValidationException(name + " is not a real ." + ext + " file");
        }
        return picture;
    }

    private MediaFile storePicture(Long clientId, Long folderId, String tags, MultipartFile file, ProcessedImage picture) {
        MediaFile media = new MediaFile();
        media.setClientId(clientId);
        media.setFolderId(folderId);
        media.setName(MediaFileUtil.cleanName(file.getOriginalFilename()));
        media.setStoredPath(null);
        media.setImageInDb(true);
        media.setMediaType(MediaType.IMAGE);
        media.setContentType(picture.contentType());
        media.setSizeBytes(picture.sizeBytes());
        media.setWidth(picture.width());
        media.setHeight(picture.height());
        media.setTags(tags);
        MediaFile saved = fileRepository.save(media);

        MediaFileData blob = new MediaFileData();
        blob.setMediaFileId(saved.getId());
        blob.apply(picture);
        dataRepository.save(blob);
        return saved;
    }

    private StoredImage originalOf(MediaFile file) {
        return dataRepository.findOriginal(file.getId()).orElseThrow(() -> new NotFoundException("File not found"));
    }

    /** The stored thumbnail, or the original when the picture was too small to need one. */
    private StoredImage thumbOf(MediaFile file) {
        StoredImage thumb = dataRepository.findThumbnail(file.getId()).orElseThrow(() -> new NotFoundException("File not found"));
        if (thumb.bytes() == null) {
            StoredImage original = originalOf(file);
            return new StoredImage(original.bytes(), original.contentType(), original.etag());
        }
        return new StoredImage(thumb.bytes(), thumb.contentType(), thumb.etag() + "-t");
    }

    /** The picture in full size. Only pictures that are safe to show in a browser (not SVG). */
    private StoredImage pictureOf(MediaFile file) {
        if (file.isImageInDb()) {
            return originalOf(file);
        }
        String ext = MediaFileUtil.extensionOf(file.getName());
        if (file.getMediaType() != MediaType.IMAGE || !MediaFileUtil.canShowInline(ext)) {
            throw new NotFoundException("This file is not a picture");
        }
        return new StoredImage(readBytes(storage.load(file.getStoredPath())), file.getContentType(), diskEtag(file));
    }

    private static String diskEtag(MediaFile file) {
        return file.getId() + "-" + (file.getUpdatedAt() == null ? 0 : file.getUpdatedAt().toEpochMilli());
    }

    private static byte[] readBytes(Resource resource) {
        try {
            return resource.getContentAsByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the file", ex);
        }
    }

    private static String extensionOfContentType(String contentType) {
        return switch (contentType == null ? "" : contentType) {
            case "image/jpeg" -> "jpg";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> "png";
        };
    }

    // ------------------------------------------------------------------ upload helpers

    /** Throws a 400 with a clear message when the file must not be accepted. */
    private void validate(MultipartFile file) {
        if (file.isEmpty()) {
            throw new ValidationException("A selected file is empty");
        }
        String name = MediaFileUtil.cleanName(file.getOriginalFilename());
        String ext = MediaFileUtil.extensionOf(name);
        if (!MediaFileUtil.isAllowed(ext)) {
            throw new ValidationException("File type is not allowed: " + name);
        }
        MediaType type = MediaFileUtil.typeOf(ext);
        long max = MediaFileUtil.maxSizeFor(type);
        if (file.getSize() > max) {
            throw new ValidationException(name + " is too large. The limit for "
                    + type.getLabel().toLowerCase(Locale.ROOT) + " files is " + (max / MediaFileUtil.MB) + " MB");
        }
        try (InputStream in = file.getInputStream()) {
            byte[] header = in.readNBytes(512);
            if (!MediaFileUtil.signatureMatches(ext, header, header.length)) {
                throw new ValidationException(name + " is not a real ." + ext + " file");
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the upload " + name, ex);
        }
        if (MediaFileUtil.isRaster(ext)) {
            dimensions(file, name);
        }
    }

    /** Width and height of a jpg, png or gif. Refuses unreadable or huge pictures. */
    private int[] dimensions(MultipartFile file, String name) {
        int[] size;
        try (InputStream in = file.getInputStream()) {
            size = ImageUtil.readSize(in);
        } catch (IOException ex) {
            throw new ValidationException("Could not read the image " + name);
        }
        if (size == null || size[0] <= 0 || size[1] <= 0) {
            throw new ValidationException("Could not read the image " + name);
        }
        if ((long) size[0] * size[1] > ImageUtil.MAX_PIXELS) {
            throw new ValidationException("The image " + name + " has too many pixels. Resize it first");
        }
        return size;
    }

    private MediaFile storeOne(Long clientId, Long folderId, String tags, MultipartFile file, List<String> storedKeys) {
        String name = MediaFileUtil.cleanName(file.getOriginalFilename());
        String ext = MediaFileUtil.extensionOf(name);
        String key = clientId + "/" + UUID.randomUUID() + "." + ext;
        try (InputStream in = file.getInputStream()) {
            storage.save(key, in);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not store " + name, ex);
        }
        storedKeys.add(key);

        Integer width = null;
        Integer height = null;
        String thumbKey = null;
        if (MediaFileUtil.isRaster(ext)) {
            int[] size = dimensions(file, name);
            width = size[0];
            height = size[1];
            byte[] thumb;
            try (InputStream in = file.getInputStream()) {
                thumb = ImageUtil.thumbnail(in, ext);
            } catch (IOException ex) {
                throw new ValidationException("Could not read the image " + name);
            }
            thumbKey = clientId + "/thumbs/" + UUID.randomUUID() + "." + ImageUtil.thumbnailExtension(ext);
            storage.save(thumbKey, new ByteArrayInputStream(thumb));
            storedKeys.add(thumbKey);
        }

        MediaFile media = new MediaFile();
        media.setClientId(clientId);
        media.setFolderId(folderId);
        media.setName(name);
        media.setStoredPath(key);
        media.setThumbPath(thumbKey);
        media.setMediaType(MediaFileUtil.typeOf(ext));
        media.setContentType(MediaFileUtil.contentTypeOf(ext));
        media.setSizeBytes(file.getSize());
        media.setWidth(width);
        media.setHeight(height);
        media.setTags(tags);
        return fileRepository.save(media);
    }

    // ------------------------------------------------------------------ helpers

    /** Splits "a, b, c", removes duplicates, limits count and length. Returns null for no tags. */
    private String normalizeTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return null;
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (String part : tags.split(",")) {
            String tag = part.trim();
            if (tag.isEmpty()) {
                continue;
            }
            if (tag.length() > MAX_TAG_LENGTH) {
                throw new ValidationException("A tag can have at most " + MAX_TAG_LENGTH + " characters");
            }
            unique.putIfAbsent(tag.toLowerCase(Locale.ROOT), tag);
        }
        if (unique.size() > MAX_TAGS) {
            throw new ValidationException("Use at most " + MAX_TAGS + " tags");
        }
        return unique.isEmpty() ? null : String.join(",", unique.values());
    }

    private Sort sortOf(String sort) {
        String key = sort == null ? "new" : sort.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "old" -> Sort.by("id").ascending();
            case "name" -> Sort.by("name").ascending();
            case "size" -> Sort.by("sizeBytes").descending();
            default -> Sort.by("id").descending();
        };
    }

    private MediaFolder findFolderOfClient(Long clientId, Long folderId) {
        MediaFolder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new ValidationException("Folder not found"));
        if (!folder.getClientId().equals(clientId)) {
            throw new ValidationException("Folder belongs to another client");
        }
        return folder;
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    private MediaFile findFile(Long id) {
        return fileRepository.findById(id).orElseThrow(() -> new NotFoundException("File not found"));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}