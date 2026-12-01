package com.smartcity.repository;

import com.smartcity.entity.Token;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenRepository extends JpaRepository<Token, Long> {
    List<Token> findByResetUserIdIsNull();
    Optional<Token> findByIdAndResetUserIdIsNull(Long id);
    Optional<Token> findByTokenValueAndResetUserIdIsNotNull(String hash);
    void deleteByResetUserId(Long userId);
    void deleteByResetUserIdAndExpirationDateTimeLessThanEqual(Long userId, Instant time);
}
