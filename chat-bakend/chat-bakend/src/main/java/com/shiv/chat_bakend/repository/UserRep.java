package com.shiv.chat_bakend.repository;

import com.shiv.chat_bakend.model.UserEn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface UserRep extends JpaRepository<UserEn,Long> {

//    This is used to fetch the userBy id
    Optional<UserEn> findByUserId(String userId);
//    Fetch by normalized email (case-insensitive)
    Optional<UserEn> findByEmailIgnoreCase(String email);
//    This method is used to fetch the User by id and only the user who's active status is true
    Optional<UserEn> findByUserIdAndIsActiveTrue(String userId);
//    To check that weather the user exists by the userId
    boolean existsByUserId(String userId);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByPhoneNumber(String phoneNumber);
//    To fetch the user only if deleted status is false and also active status is true
    Optional<UserEn> findByUserIdAndIsActiveTrueAndDeletedFalse(String userId);
//    This method is used to check that weather the userExistsById and only fetch the active users
    boolean existsByUserIdAndDeletedFalseAndIsActiveTrue(String userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserEn u
            SET u.accountStatus = com.shiv.chat_bakend.enums.AccountStatusEnum.ACTIVE,
                u.isActive = true,
                u.totpEnabled = true,
                u.totpEnrolledAt = :now,
                u.lastUsedTotpStep = :step,
                u.pendingEnrollmentExpiresAt = null
            WHERE u.id = :id
              AND u.deleted = false
              AND u.accountStatus = com.shiv.chat_bakend.enums.AccountStatusEnum.PENDING_TOTP
              AND (u.lastUsedTotpStep IS NULL OR u.lastUsedTotpStep < :step)
            """)
    int activatePendingTotpAccount(@Param("id") Long id, @Param("step") Long step, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserEn u
            SET u.totpEnabled = true,
                u.totpEnrolledAt = :now,
                u.lastUsedTotpStep = :step,
                u.pendingEnrollmentExpiresAt = null
            WHERE u.id = :id
              AND u.deleted = false
              AND u.isActive = true
              AND u.totpEnabled = false
              AND (u.lastUsedTotpStep IS NULL OR u.lastUsedTotpStep < :step)
            """)
    int confirmExistingUserTotp(@Param("id") Long id, @Param("step") Long step, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserEn u
            SET u.lastUsedTotpStep = :step
            WHERE u.id = :id
              AND u.deleted = false
              AND u.isActive = true
              AND u.totpEnabled = true
              AND (u.lastUsedTotpStep IS NULL OR u.lastUsedTotpStep < :step)
            """)
    int consumeTotpStep(@Param("id") Long id, @Param("step") Long step);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserEn u
            SET u.password = :passwordHash,
                u.tokenVersion = u.tokenVersion + 1,
                u.lastUsedTotpStep = :step
            WHERE u.id = :id
              AND u.deleted = false
              AND u.isActive = true
              AND u.totpEnabled = true
              AND (u.lastUsedTotpStep IS NULL OR u.lastUsedTotpStep < :step)
            """)
    int consumeTotpStepAndUpdatePassword(
            @Param("id") Long id,
            @Param("step") Long step,
            @Param("passwordHash") String passwordHash
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserEn u
            SET u.password = :passwordHash,
                u.tokenVersion = u.tokenVersion + 1
            WHERE u.id = :id
              AND u.deleted = false
              AND u.isActive = true
            """)
    int updatePasswordAndIncrementTokenVersion(@Param("id") Long id, @Param("passwordHash") String passwordHash);
}
