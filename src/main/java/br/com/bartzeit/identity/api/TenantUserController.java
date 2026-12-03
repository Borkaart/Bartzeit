package br.com.bartzeit.identity.api;

import br.com.bartzeit.identity.application.TenantUserService;
import br.com.bartzeit.identity.domain.PasswordPolicy;
import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.identity.domain.UserRole;
import br.com.bartzeit.shared.tenant.TenantAccessService;
import br.com.bartzeit.shared.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/barbershops/{tenantSlug}/users")
public class TenantUserController {
    private final TenantUserService tenantUserService;
    private final TenantAccessService tenantAccessService;

    public TenantUserController(TenantUserService tenantUserService, TenantAccessService tenantAccessService) {
        this.tenantUserService = tenantUserService;
        this.tenantAccessService = tenantAccessService;
    }

    @GetMapping
    public List<TenantUserService.UserResponse> listUsers(
            @PathVariable String tenantSlug, @AuthenticationPrincipal TenantUserPrincipal principal) {
        TenantContext tenant = tenantAccessService.requireTenant(tenantSlug, principal);
        return tenantUserService.listUsers(tenant);
    }

    @PostMapping
    public ResponseEntity<TenantUserService.UserResponse> createMember(
            @PathVariable String tenantSlug,
            @AuthenticationPrincipal TenantUserPrincipal principal,
            @Valid @RequestBody CreateMemberRequest request) {
        TenantContext tenant = tenantAccessService.requireTenant(tenantSlug, principal);
        TenantUserService.UserResponse response = tenantUserService.createMember(tenant, request.toServiceRequest());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/{userId}/status")
    public TenantUserService.UserResponse updateStatus(
            @PathVariable String tenantSlug, @PathVariable UUID userId,
            @AuthenticationPrincipal TenantUserPrincipal principal,
            @Valid @RequestBody UpdateStatusRequest request) {
        TenantContext tenant = tenantAccessService.requireTenant(tenantSlug, principal);
        return tenantUserService.updateStatus(tenant, principal.id(), userId, request.active());
    }

    @PutMapping("/{userId}/barber-link")
    public TenantUserService.UserResponse updateBarberLink(
            @PathVariable String tenantSlug, @PathVariable UUID userId,
            @AuthenticationPrincipal TenantUserPrincipal principal,
            @RequestBody BarberLinkRequest request) {
        TenantContext tenant = tenantAccessService.requireTenant(tenantSlug, principal);
        return tenantUserService.updateBarberLink(tenant, userId, request == null ? null : request.barberId());
    }

    public record CreateMemberRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 72) String password,
            UserRole role,
            UUID barberId
    ) {
        @AssertTrue(message = "Password exceeds the supported length.")
        public boolean isPasswordLengthValid() {
            return PasswordPolicy.isWithinBcryptLimit(password);
        }

        private TenantUserService.CreateMemberRequest toServiceRequest() {
            return new TenantUserService.CreateMemberRequest(name, email, password, role, barberId);
        }
    }

    public record UpdateStatusRequest(@NotNull Boolean active) {
    }

    public record BarberLinkRequest(UUID barberId) {
    }
}
