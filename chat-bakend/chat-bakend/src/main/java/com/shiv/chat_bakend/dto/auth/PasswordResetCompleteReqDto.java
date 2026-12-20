package com.shiv.chat_bakend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PasswordResetCompleteReqDto {
    @NotBlank(message = "User ID or email address is required.")
    @Size(min = 3, max = 255, message = "Please enter a valid User ID or email address.")
    private String identifier;

    private String totpCode;

    private String recoveryCode;

    @NotBlank(message = "New password is required.")
    @Size(min = 4, max = 72, message = "Password must be between 4 and 72 characters.")
    private String newPassword;

    @NotBlank(message = "Confirm password is required.")
    private String confirmPassword;
}
