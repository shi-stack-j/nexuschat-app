package com.shiv.chat_bakend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PasswordResetInitReqDto {
    @NotBlank(message = "User ID or email address is required.")
    @Size(min = 3, max = 255, message = "Please enter a valid User ID or email address.")
    private String identifier;
}
