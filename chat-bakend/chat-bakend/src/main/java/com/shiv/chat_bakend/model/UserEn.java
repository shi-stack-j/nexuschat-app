package com.shiv.chat_bakend.model;



import com.shiv.chat_bakend.enums.AccountStatusEnum;
import com.shiv.chat_bakend.enums.RoleEnum;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;


import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(
        name = "user_en",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_user_en_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_user_en_phone_number", columnNames = "phone_number")
        }
)
public class UserEn {
    @Id
    @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    @Size(min = 3 , message = "Size must be greater then 3 ")
    private String userId;
    @Column(nullable = false)
    private String nickName;
    @Column(nullable = false)
    @NotBlank(message = "Password is required")
    private String password;
    private String avatarUrl;
    @Column(name = "email", length = 255)
    private String email;
    @Column(name = "phone_number", length = 20)
    private String phoneNumber;
    @Column(name = "phone_verified", nullable = false)
    private boolean phoneVerified = false;
    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatusEnum accountStatus = AccountStatusEnum.ACTIVE;
    @Column(name = "totp_enabled", nullable = false)
    private boolean totpEnabled = false;
    @Column(name = "encrypted_totp_secret", length = 512)
    private String encryptedTotpSecret;
    @Column(name = "last_used_totp_step")
    private Long lastUsedTotpStep;
    @Column(name = "pending_enrollment_expires_at")
    private LocalDateTime pendingEnrollmentExpiresAt;
    @Column(name = "totp_enrolled_at")
    private LocalDateTime totpEnrolledAt;
    @Column(name = "token_version", nullable = false)
    private long tokenVersion = 0L;
    private boolean isActive=true;
    private boolean deleted=false;
    @CreationTimestamp
    private LocalDateTime createdAt;
    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private LocalDateTime deactivatedOn;
    private LocalDateTime deletedOn;

    @Enumerated(EnumType.STRING)
    private RoleEnum role;
}
