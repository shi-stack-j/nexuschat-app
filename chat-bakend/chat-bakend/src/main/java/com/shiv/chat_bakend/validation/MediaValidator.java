package com.shiv.chat_bakend.validation;

import com.shiv.chat_bakend.dto.MediaValidationResult;
import com.shiv.chat_bakend.enums.MediaTypeEnum;
import org.apache.tika.Tika;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;

@Component
public class MediaValidator {

    private static final long MAX_FILE_SIZE = 50L * 1024 * 1024;

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp",

            "video/mp4",
            "video/webm",

            "audio/mpeg",
            "audio/wav",
            "audio/ogg",

            "application/pdf"
    );

    private final Tika tika = new Tika();

    public MediaValidationResult validate(MultipartFile file) {

        validateBasic(file);
        validateSize(file);

        String contentType = detectContentType(file);

        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new RuntimeException(
                    "Unsupported file type: " + contentType
            );
        }

        MediaTypeEnum mediaType =
                resolveMediaType(contentType);

        return new MediaValidationResult(
                contentType,
                mediaType
        );
    }

    private void validateBasic(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new RuntimeException("File is required");
        }

        String filename = file.getOriginalFilename();

        if (filename == null || filename.isBlank()) {
            throw new RuntimeException("File name is required");
        }
    }

    private void validateSize(MultipartFile file) {

        if (file.getSize() <= 0) {
            throw new RuntimeException("File is empty");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new RuntimeException(
                    "File size exceeds the allowed limit"
            );
        }
    }

    private String detectContentType(MultipartFile file) {

        try (InputStream inputStream = file.getInputStream()) {

            return tika.detect(
                    inputStream,
                    file.getOriginalFilename()
            );

        } catch (IOException e) {
            throw new RuntimeException(
                    "Could not determine file type",
                    e
            );
        }
    }

    private MediaTypeEnum resolveMediaType(
            String contentType
    ) {

        if (contentType.startsWith("image/")) {
            return MediaTypeEnum.IMAGE;
        }

        if (contentType.startsWith("video/")) {
            return MediaTypeEnum.VIDEO;
        }

        if (contentType.startsWith("audio/")) {
            return MediaTypeEnum.AUDIO;
        }

        if (contentType.equals("application/pdf")) {
            return MediaTypeEnum.DOCUMENT;
        }

        throw new RuntimeException(
                "Unsupported media type"
        );
    }
}