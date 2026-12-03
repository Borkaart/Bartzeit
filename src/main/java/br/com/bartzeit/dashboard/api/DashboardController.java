package br.com.bartzeit.dashboard.api;

import br.com.bartzeit.dashboard.application.DashboardService;
import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.shared.tenant.TenantAccessService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
public class DashboardController {
    private final DashboardService dashboardService;
    private final TenantAccessService tenantAccessService;

    public DashboardController(DashboardService dashboardService, TenantAccessService tenantAccessService) {
        this.dashboardService = dashboardService;
        this.tenantAccessService = tenantAccessService;
    }

    @GetMapping("/api/v1/barbershops/{tenantSlug}/dashboard")
    public DashboardService.Dashboard dashboard(
            @PathVariable String tenantSlug, @AuthenticationPrincipal TenantUserPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return dashboardService.build(tenantAccessService.requireTenant(tenantSlug, principal), date);
    }
}
