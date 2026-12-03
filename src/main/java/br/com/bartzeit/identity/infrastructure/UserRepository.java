package br.com.bartzeit.identity.infrastructure;

import br.com.bartzeit.identity.domain.TenantUserPrincipal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {
    TenantUserPrincipal save(TenantUserPrincipal user);
    Optional<TenantUserPrincipal> findByEmail(String email);
    Optional<TenantUserPrincipal> findByIdAndTenantId(UUID id, UUID tenantId);
    List<TenantUserPrincipal> findAllByTenantId(UUID tenantId);
    boolean existsByEmail(String email);
    Optional<UUID> findUserIdByBarberId(UUID tenantId, UUID barberId);
    void updateActive(UUID id, UUID tenantId, boolean active);
    void updateBarberLink(UUID id, UUID tenantId, UUID barberId);
    /** True only when both the user and its tenant are active. */
    boolean isUserAndTenantActive(UUID id, UUID tenantId);
}
