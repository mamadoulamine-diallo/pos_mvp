
package com.projectpos.user.repository;

import com.projectpos.user.entity.UserActivationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserActivationTokenRepository
        extends JpaRepository<UserActivationToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserActivationToken> findByTokenHash(
            String tokenHash
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<UserActivationToken> findByUserIdAndUsedAtIsNull(
            Integer userId
    );

    List<UserActivationToken> findAllByUserIdAndUsedAtIsNull(
            Integer userId
    );

    @Query("""
        SELECT t.user.id
        FROM UserActivationToken t
        WHERE t.tokenHash = :tokenHash
        """)
    Optional<Integer> findUserIdByTokenHash(
            @Param("tokenHash") String tokenHash
    );
}
