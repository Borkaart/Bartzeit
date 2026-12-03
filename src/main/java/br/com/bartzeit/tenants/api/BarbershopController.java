package br.com.bartzeit.tenants.api;

import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.shared.tenant.TenantAccessService;
import br.com.bartzeit.tenants.application.BarbershopService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalTime;

@RestController
@RequestMapping("/api/v1/barbershops")
public class BarbershopController {
    private final BarbershopService barbershopService;
    private final TenantAccessService tenantAccessService;

    public BarbershopController(BarbershopService barbershopService, TenantAccessService tenantAccessService) {
        this.barbershopService = barbershopService;
        this.tenantAccessService = tenantAccessService;
    }

    @GetMapping
    public BarbershopService.BarbershopResponse getCurrentTenant(
            @AuthenticationPrincipal TenantUserPrincipal principal) {
        return barbershopService.getCurrentTenant(tenantAccessService.requireCurrentTenant(principal));
    }

    @GetMapping("/{tenantSlug}")
    public BarbershopService.BarbershopResponse getBySlug(
            @PathVariable String tenantSlug,
            @AuthenticationPrincipal TenantUserPrincipal principal) {
        return barbershopService.getCurrentTenant(tenantAccessService.requireTenant(tenantSlug, principal));
    }

    @PutMapping("/{tenantSlug}")
    public BarbershopService.BarbershopResponse updateSettings(
            @PathVariable String tenantSlug,
            @AuthenticationPrincipal TenantUserPrincipal principal,
            @Valid @RequestBody UpdateSettingsRequest request) {
        return barbershopService.updateSettings(
                tenantAccessService.requireTenant(tenantSlug, principal), request.toServiceRequest());
    }

    public record UpdateSettingsRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 120) String city,
            @NotBlank @Size(max = 240) String address,
            @Size(max = 40) String phone,
            @Size(max = 500) String description,
            @NotNull LocalTime openingTime,
            @NotNull LocalTime closingTime,
            @Min(5) @Max(120) int slotIntervalMinutes,
            boolean publicListing
    ) {
        BarbershopService.UpdateSettingsRequest toServiceRequest() {
            return new BarbershopService.UpdateSettingsRequest(name, city, address, phone, description,
                    openingTime, closingTime, slotIntervalMinutes, publicListing);
        }
    }
}
