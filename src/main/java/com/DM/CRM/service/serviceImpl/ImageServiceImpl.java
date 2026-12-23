package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.ProcessedImage;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.service.ImageService;
import com.DM.CRM.util.ImageUtil;
import com.DM.CRM.util.MediaFileUtil;
import com.DM.CRM.util.WebpHeader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class ImageServiceImpl implements ImageService {

    private final long maxBytes;
    private final int maxDimension;

    public ImageServiceImpl(@Value("${app.image.max-bytes:5242880}") long maxBytes,
                            @Value("${app.image.max-dimension:4096}") int maxDimension) {
        this.maxBytes = maxBytes;
        this.maxDimension = maxDimension;
    }

    @Override
    public ProcessedImage process(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("A selected file is empty");
        }
        String label = MediaFileUtil.cleanName(file.getOriginalFilename());
        if (file.getSize() > maxBytes) {
            throw tooLarge(label);
        }
        try {
            return process(file.getBytes(), label);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the upload " + label, ex);
        }
    }

    @Override
    public ProcessedImage process(byte[] bytes, String label) {
        if (bytes == null || bytes.length == 0) {
            throw new ValidationException(label + " is empty");
        }
        if (bytes.length > maxBytes) {
            throw tooLarge(label);
        }
        String ext = detectExtension(bytes);
        if (ext == null) {
            throw new ValidationException(label + " is not a PNG, JPEG, WEBP or GIF image");
        }

        int[] size = sizeOf(bytes, ext, label);
        byte[] data = bytes;
        // very large png/jpg pictures are shrunk. gif (could be animated) and webp are kept as they are.
        if (("png".equals(ext) || "jpg".equals(ext)) && (size[0] > maxDimension || size[1] > maxDimension)) {
            try {
                data = ImageUtil.resizeToFit(bytes, ext, maxDimension);
            } catch (IOException | RuntimeException ex) {
                throw new ValidationException("Could not read the image " + label);
            }
            size = sizeOf(data, ext, label);
        }

        byte[] thumbnail = null;
        String thumbType = null;
        if (!"webp".equals(ext) && (size[0] > ImageUtil.THUMB_SIZE || size[1] > ImageUtil.THUMB_SIZE)) {
            try {
                thumbnail = ImageUtil.thumbnail(new ByteArrayInputStream(data), ext);
                thumbType = ImageUtil.thumbnailContentType(ext);
            } catch (IOException | RuntimeException ex) {
                throw new ValidationException("Could not read the image " + label);
            }
        }
        return new ProcessedImage(data, thumbnail, MediaFileUtil.contentTypeOf(ext), thumbType, ext,
                size[0], size[1], data.length, sha256(data));
    }

    @Override
    public String detectExtension(byte[] b) {
        if (b == null) {
            return null;
        }
        if (MediaFileUtil.signatureMatches("png", b, b.length)) {
            return "png";
        }
        if (MediaFileUtil.signatureMatches("jpg", b, b.length)) {
            return "jpg";
        }
        if (isGif(b)) {
            return "gif";
        }
        if (MediaFileUtil.signatureMatches("webp", b, b.length)) {
            return "webp";
        }
        return null;
    }

    /** GIF87a or GIF89a. (The shared check only looks for "GIF8".) */
    private static boolean isGif(byte[] b) {
        return b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8'
                && (b[4] == '7' || b[4] == '9') && b[5] == 'a';
    }

    private int[] sizeOf(byte[] bytes, String ext, String label) {
        int[] size;
        if ("webp".equals(ext)) {
            size = WebpHeader.readSize(bytes);
        } else {
            try {
                size = ImageUtil.readSize(new ByteArrayInputStream(bytes));
            } catch (IOException | RuntimeException ex) {
                throw new ValidationException("Could not read the image " + label);
            }
        }
        if (size == null || size[0] <= 0 || size[1] <= 0) {
            throw new ValidationException("Could not read the image " + label);
        }
        if ((long) size[0] * size[1] > ImageUtil.MAX_PIXELS) {
            throw new ValidationException("The image " + label + " has too many pixels. Resize it first");
        }
        return size;
    }

    private ValidationException tooLarge(String label) {
        long mb = Math.max(1, maxBytes / MediaFileUtil.MB);
        return new ValidationException(label + " is too large. The limit for images is " + mb + " MB");
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is missing", ex);
        }
    }
}
