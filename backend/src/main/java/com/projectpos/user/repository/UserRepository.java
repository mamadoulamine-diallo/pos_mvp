package com.projectpos.user.repository;

import com.projectpos.user.entity.AppUser;
import com.projectpos.user.entity.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository
        extends JpaRepository<AppUser, Integer> {

    Optional<AppUser> findByPinCodeAndActiveTrue(
            String pinCode
    );

    boolean existsByPinCode(String pinCode);

    boolean existsByPinCodeAndIdNot(String pinCode, Integer id);

    boolean existsByRole(UserRole role);


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM AppUser u WHERE u.id = :id")
    Optional<AppUser> findByIdForUpdate(
            @Param("id") Integer id
    );

}