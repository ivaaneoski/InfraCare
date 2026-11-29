package com.infracare.api.security.persistence;

import com.infracare.contracts.Role;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUserEntity, UUID> {

    @Query("SELECT u FROM AppUserEntity u WHERE LOWER(u.username) = LOWER(:username)")
    Optional<AppUserEntity> findByUsernameIgnoreCase(@Param("username") String username);

    List<AppUserEntity> findByRoleInAndEnabledTrue(List<Role> roles);
}
