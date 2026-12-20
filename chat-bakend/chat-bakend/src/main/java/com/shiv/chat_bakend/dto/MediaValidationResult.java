package com.shiv.chat_bakend.dto;

import com.shiv.chat_bakend.enums.MediaTypeEnum;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class MediaValidationResult {
    @NotNull
    private String contentType;
    @NotNull
    private MediaTypeEnum mediaType;
}
