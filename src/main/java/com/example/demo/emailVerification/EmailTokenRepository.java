package com.example.demo.emailVerification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EmailTokenRepository extends JpaRepository<EmailToken, Long> {

    Optional<EmailToken> findByToken(String token);

    Optional<EmailToken> findByUser_Id(Long userId);

    @Modifying(flushAutomatically = true)
    @Query("delete from EmailToken token where token.user.id = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
