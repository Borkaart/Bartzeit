package br.com.bartzeit.myschedule.api;

import br.com.bartzeit.appointments.application.AppointmentService;
import br.com.bartzeit.appointments.domain.AppointmentStatus;
import br.com.bartzeit.barbers.application.BarberService;
import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.myschedule.application.MyScheduleService;
import br.com.bartzeit.schedule.application.ScheduleBlockService;
import br.com.bartzeit.shared.tenant.TenantAccessService;
import br.com.bartzeit.shared.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Barber area: the signed-in professional's own agenda, status updates and schedule blocks. */
@RestController
@RequestMapping("/api/v1/barbershops/{tenantSlug}/me")
public class MyScheduleController {
    private final MyScheduleService myScheduleService;
    private final TenantAccessService tenantAccessService;

    public MyScheduleController(MyScheduleService myScheduleService, TenantAccessService tenantAccessService) {
        this.myScheduleService = myScheduleService;
        this.tenantAccessService = tenantAccessService;
    }

    @GetMapping("/barber")
    public BarberService.BarberResponse profile(@PathVariable String tenantSlug,
                                                @AuthenticationPrincipal TenantUserPrincipal principal) {
        return myScheduleService.profile(tenant(tenantSlug, principal), principal);
    }

    @GetMapping("/summary")
    public MyScheduleService.Summary summary(
            @PathVariable String tenantSlug, @AuthenticationPrincipal TenantUserPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return myScheduleService.summary(tenant(tenantSlug, principal), principal, date);
    }

    @GetMapping("/appointments")
    public List<AppointmentService.AppointmentResponse> agenda(
            @PathVariable String tenantSlug, @AuthenticationPrincipal TenantUserPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return myScheduleService.agenda(tenant(tenantSlug, principal), principal, from, to);
    }

    @PatchMapping("/appointments/{appointmentId}/status")
    public AppointmentService.AppointmentResponse updateStatus(
            @PathVariable String tenantSlug, @PathVariable UUID appointmentId,
            @AuthenticationPrincipal TenantUserPrincipal principal,
            @Valid @RequestBody UpdateStatusRequest request) {
        return myScheduleService.updateStatus(tenant(tenantSlug, principal), principal, appointmentId, request.status());
    }

    @GetMapping("/blocks")
    public List<ScheduleBlockService.BlockResponse> blocks(
            @PathVariable String tenantSlug, @AuthenticationPrincipal TenantUserPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return myScheduleService.blocks(tenant(tenantSlug, principal), principal, from, to);
    }

    @PostMapping("/blocks")
    public ResponseEntity<ScheduleBlockService.BlockResponse> createBlock(
            @PathVariable String tenantSlug, @AuthenticationPrincipal TenantUserPrincipal principal,
            @Valid @RequestBody CreateBlockRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(myScheduleService.createBlock(
                tenant(tenantSlug, principal), principal,
                new ScheduleBlockService.CreateBlockRequest(request.startsAt(), request.endsAt(), request.reason())));
    }

    @DeleteMapping("/blocks/{blockId}")
    public ResponseEntity<Void> deleteBlock(
            @PathVariable String tenantSlug, @PathVariable UUID blockId,
            @AuthenticationPrincipal TenantUserPrincipal principal) {
        myScheduleService.deleteBlock(tenant(tenantSlug, principal), principal, blockId);
        return ResponseEntity.noContent().build();
    }

    private TenantContext tenant(String tenantSlug, TenantUserPrincipal principal) {
        return tenantAccessService.requireTenant(tenantSlug, principal);
    }

    public record UpdateStatusRequest(@NotNull AppointmentStatus status) {
    }

    public record CreateBlockRequest(@NotNull LocalDateTime startsAt, @NotNull LocalDateTime endsAt,
                                     @Size(max = 200) String reason) {
    }
}
