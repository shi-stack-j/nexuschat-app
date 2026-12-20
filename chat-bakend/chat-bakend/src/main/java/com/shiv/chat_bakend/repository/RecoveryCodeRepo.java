package com.shiv.chat_bakend.repository;

import com.shiv.chat_bakend.model.RecoveryCodeEn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface RecoveryCodeRepo extends JpaRepository<RecoveryCodeEn, Long> {

    Optional<RecoveryCodeEn> findByUser_IdAndCodeHash(Long userId, String codeHash);

    long countByUser_IdAndUsedFalse(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RecoveryCodeEn rc
            SET rc.used = true, rc.usedAt = :usedAt
            WHERE rc.id = :id AND rc.used = false
            """)
    int markUsedAtomically(@Param("id") Long id, @Param("usedAt") LocalDateTime usedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM RecoveryCodeEn rc WHERE rc.user.id = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
