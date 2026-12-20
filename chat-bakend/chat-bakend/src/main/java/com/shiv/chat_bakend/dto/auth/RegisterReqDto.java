package com.shiv.chat_bakend.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class RegisterReqDto {

    @NotBlank(message = "User ID is required.")
    @Size(min = 4, max = 20, message = "User ID must be between 4 and 20 characters.")
    @Pattern(
            regexp = "^[A-Za-z0-9_]+$",
            message = "User ID may contain only letters, numbers, and underscores."
    )
    private String userId;

    @Size(max = 100, message = "Full name must not exceed 100 characters.")
    private String fullName;

    @Size(max = 100, message = "Full name must not exceed 100 characters.")
    private String nickName;

    @NotBlank(message = "Email address is required.")
    @Email(message = "Please enter a valid email address.")
    @Size(max = 255, message = "Email address must not exceed 255 characters.")
    private String email;

    @NotBlank(message = "Mobile number is required.")
    @Size(max = 25, message = "Mobile number is too long.")
    private String phoneNumber;

    @NotBlank(message = "Password is required.")
    @Size(min = 4, max = 72, message = "Password must be between 4 and 72 characters.")
    private String password;

    @NotBlank(message = "Confirm password is required.")
    private String confirmPassword;

    private String avatarUrl;

    /**
     * Resolves display name accepting either {@code fullName} or legacy {@code nickName}.
     */
    public String resolvedFullName() {
        if (fullName != null && !fullName.isBlank()) {
            return fullName.trim();
        }
        if (nickName != null && !nickName.isBlank()) {
            return nickName.trim();
        }
        return null;
    }
}
