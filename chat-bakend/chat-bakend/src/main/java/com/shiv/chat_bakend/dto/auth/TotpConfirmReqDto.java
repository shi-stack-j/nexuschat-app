package com.shiv.chat_bakend.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class TotpConfirmReqDto {
    @NotBlank(message = "Enrollment token is required.")
    private String enrollmentToken;

    @NotBlank(message = "Google Authenticator code is required.")
    @Pattern(regexp = "^\\d{6}$", message = "Authenticator code must be exactly 6 digits.")
    private String totpCode;
}
