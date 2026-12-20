package com.shiv.chat_bakend.dto.auth;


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

//Description :- This dto is used for taking the login request from the frontend (supports userId or email)
public class LogReqDto {
    @Size(min = 3, max = 255, message = "User ID or email must be at least 3 characters.")
    @NotBlank(message = "User ID or email is required.")
    private String userId;
    @NotBlank(message = "Password is required.")
    @Size(min = 4, max = 72, message = "Password must be between 4 and 72 characters.")
    private String password;
}
