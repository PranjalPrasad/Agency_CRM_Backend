package com.DM.CRM.repository;

import com.DM.CRM.dto.responseDto.StoredImage;
import com.DM.CRM.entity.MediaFileData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MediaFileDataRepository extends JpaRepository<MediaFileData, Long> {

    boolean existsByMediaFileId(Long mediaFileId);

    /** Original bytes only. The constructor expression reads two columns plus the hash, not the whole row. */
    @Query("select new com.DM.CRM.dto.responseDto.StoredImage(d.data, d.contentType, d.sha256) "
            + "from MediaFileData d where d.mediaFileId = :id")
    Optional<StoredImage> findOriginal(@Param("id") Long mediaFileId);

    /** Thumbnail bytes only (bytes are null when the picture was too small to need one). */
    @Query("select new com.DM.CRM.dto.responseDto.StoredImage(d.thumbnail, d.thumbContentType, d.sha256) "
            + "from MediaFileData d where d.mediaFileId = :id")
    Optional<StoredImage> findThumbnail(@Param("id") Long mediaFileId);

    @Modifying
    @Query("delete from MediaFileData d where d.mediaFileId = :id")
    void deleteByMediaFileId(@Param("id") Long mediaFileId);
}
