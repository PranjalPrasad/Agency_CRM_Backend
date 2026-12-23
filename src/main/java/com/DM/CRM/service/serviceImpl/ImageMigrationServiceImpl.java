package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.ProcessedImage;
import com.DM.CRM.entity.Agency;
import com.DM.CRM.entity.MediaFile;
import com.DM.CRM.entity.MediaFileData;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.provider.FileStorageProvider;
import com.DM.CRM.repository.MediaFileDataRepository;
import com.DM.CRM.repository.MediaFileRepository;
import com.DM.CRM.service.AgencyService;
import com.DM.CRM.service.ImageMigrationService;
import com.DM.CRM.service.ImageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.List;

/**
 * Not one big transaction: each picture is copied in its own small transaction, inside its agency, so a bad file
 * never blocks the others and the job can simply be started again (rows already copied are skipped).
 */
@Service
public class ImageMigrationServiceImpl implements ImageMigrationService {

    private static final Logger LOG = LoggerFactory.getLogger(ImageMigrationServiceImpl.class);
    private static final int BATCH = 50;

    private final AgencyService agencyService;
    private final MediaFileRepository fileRepository;
    private final MediaFileDataRepository dataRepository;
    private final ImageService imageService;
    private final FileStorageProvider storage;
    private final TransactionTemplate transactionTemplate;

    public ImageMigrationServiceImpl(AgencyService agencyService,
                                     MediaFileRepository fileRepository,
                                     MediaFileDataRepository dataRepository,
                                     ImageService imageService,
                                     FileStorageProvider storage,
                                     TransactionTemplate transactionTemplate) {
        this.agencyService = agencyService;
        this.fileRepository = fileRepository;
        this.dataRepository = dataRepository;
        this.imageService = imageService;
        this.storage = storage;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public String migrateAll(boolean deleteDiskFiles) {
        int copied = 0;
        int skipped = 0;
        for (Agency agency : agencyService.activeAgencies()) {
            int[] counts = agencyService.callAs(agency.getId(), () -> migrateCurrentAgency(deleteDiskFiles));
            copied += counts[0];
            skipped += counts[1];
        }
        String summary = "Pictures copied to the database: " + copied + ", left on disk: " + skipped;
        LOG.info(summary);
        return summary;
    }

    private int[] migrateCurrentAgency(boolean deleteDiskFiles) {
        int copied = 0;
        int skipped = 0;
        long afterId = 0;
        while (true) {
            List<Long> ids = fileRepository.findDiskImageIds(afterId, PageRequest.of(0, BATCH));
            if (ids.isEmpty()) {
                return new int[]{copied, skipped};
            }
            for (Long id : ids) {
                afterId = id;
                try {
                    Boolean done = transactionTemplate.execute(status -> migrateOne(id, deleteDiskFiles));
                    if (Boolean.TRUE.equals(done)) {
                        copied++;
                    } else {
                        skipped++;
                    }
                } catch (RuntimeException ex) {
                    skipped++;
                    LOG.warn("Picture {} could not be copied and stays on disk: {}", id, ex.getMessage());
                }
            }
        }
    }

    /** Returns true when the picture was copied. Runs inside a transaction of the right agency. */
    private boolean migrateOne(Long id, boolean deleteDiskFiles) {
        MediaFile file = fileRepository.findById(id).orElse(null);
        if (file == null || file.isImageInDb() || file.getStoredPath() == null) {
            return false;
        }
        ProcessedImage picture;
        try {
            byte[] bytes = storage.load(file.getStoredPath()).getContentAsByteArray();
            picture = imageService.process(bytes, file.getName());
        } catch (IOException ex) {
            LOG.warn("Picture {} ({}) could not be read from disk: {}", id, file.getName(), ex.getMessage());
            return false;
        } catch (ValidationException ex) {
            LOG.warn("Picture {} ({}) stays on disk: {}", id, file.getName(), ex.getMessage());
            return false;
        }

        MediaFileData blob = new MediaFileData();
        blob.setMediaFileId(id);
        blob.apply(picture);
        dataRepository.save(blob);

        String storedPath = file.getStoredPath();
        String thumbPath = file.getThumbPath();
        file.setImageInDb(true);
        file.setContentType(picture.contentType());
        file.setSizeBytes(picture.sizeBytes());
        file.setWidth(picture.width());
        file.setHeight(picture.height());
        if (deleteDiskFiles) {
            file.setStoredPath(null);
            file.setThumbPath(null);
        }
        fileRepository.save(file);

        if (deleteDiskFiles) {
            // the database copy is saved; a failed delete only leaves an unused file behind
            try {
                storage.delete(storedPath);
                if (thumbPath != null) {
                    storage.delete(thumbPath);
                }
            } catch (RuntimeException ex) {
                LOG.warn("Old disk file of picture {} could not be deleted: {}", id, ex.getMessage());
            }
        }
        return true;
    }
}
