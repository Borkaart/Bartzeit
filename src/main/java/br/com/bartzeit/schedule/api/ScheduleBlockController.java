package br.com.bartzeit.schedule.api;

import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.schedule.application.ScheduleBlockService;
import br.com.bartzeit.shared.tenant.TenantAccessService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Front-desk / owner management of any barber's blocks. Barbers use the /me endpoints instead. */
@RestController
@RequestMapping("/api/v1/barbershops/{tenantSlug}/barbers/{barberId}/blocks")
public class ScheduleBlockController {
    private final ScheduleBlockService blockService;
    private final TenantAccessService tenantAccessService;

    public ScheduleBlockController(ScheduleBlockService blockService, TenantAccessService tenantAccessService) {
        this.blockService = blockService;
        this.tenantAccessService = tenantAccessService;
    }

    @GetMapping
    public List<ScheduleBlockService.BlockResponse> list(
            @PathVariable String tenantSlug, @PathVariable UUID barberId,
            @AuthenticationPrincipal TenantUserPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return blockService.list(tenantAccessService.requireTenant(tenantSlug, principal), barberId, from, to);
    }

    @PostMapping
    public ResponseEntity<ScheduleBlockService.BlockResponse> create(
            @PathVariable String tenantSlug, @PathVariable UUID barberId,
            @AuthenticationPrincipal TenantUserPrincipal principal,
            @Valid @RequestBody CreateBlockRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(blockService.create(
                tenantAccessService.requireTenant(tenantSlug, principal), barberId, request.toServiceRequest()));
    }

    @DeleteMapping("/{blockId}")
    public ResponseEntity<Void> delete(
            @PathVariable String tenantSlug, @PathVariable UUID barberId, @PathVariable UUID blockId,
            @AuthenticationPrincipal TenantUserPrincipal principal) {
        blockService.delete(tenantAccessService.requireTenant(tenantSlug, principal), barberId, blockId);
        return ResponseEntity.noContent().build();
    }

    public record CreateBlockRequest(@NotNull LocalDateTime startsAt, @NotNull LocalDateTime endsAt,
                                     @Size(max = 200) String reason) {
        public ScheduleBlockService.CreateBlockRequest toServiceRequest() {
            return new ScheduleBlockService.CreateBlockRequest(startsAt, endsAt, reason);
        }
    }
}
