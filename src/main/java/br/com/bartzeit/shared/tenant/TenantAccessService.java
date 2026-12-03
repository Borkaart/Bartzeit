package br.com.bartzeit.shared.tenant;

import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.identity.infrastructure.UserRepository;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.error.SessionRevokedException;
import org.springframework.stereotype.Service;

@Service
public class TenantAccessService {
    private final TenantResolver tenantResolver;
    private final UserRepository userRepository;

    public TenantAccessService(TenantResolver tenantResolver, UserRepository userRepository) {
        this.tenantResolver = tenantResolver;
        this.userRepository = userRepository;
    }

    /**
     * Resolves the tenant of a signed-in staff account and checks that the URL slug matches it.
     * The account and tenant are re-checked on every request so deactivation takes effect
     * immediately instead of when the session expires.
     */
    public TenantContext requireTenant(String requestedSlug, TenantUserPrincipal principal) {
        String normalized = tenantResolver.resolve(requestedSlug);
        if (principal == null || !principal.tenantSlug().equals(normalized)) {
            throw new ResourceNotFoundException("Tenant was not found.");
        }
        return requireCurrentTenant(principal);
    }

    public TenantContext requireCurrentTenant(TenantUserPrincipal principal) {
        if (principal == null) {
            throw new ResourceNotFoundException("Tenant was not found.");
        }
        if (!userRepository.isUserAndTenantActive(principal.id(), principal.tenantId())) {
            throw new SessionRevokedException();
        }
        return new TenantContext(principal.tenantSlug(), principal.tenantId());
    }
}
