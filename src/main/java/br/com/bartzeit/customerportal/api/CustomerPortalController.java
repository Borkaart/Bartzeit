package br.com.bartzeit.customerportal.api;

import br.com.bartzeit.customerportal.application.CustomerAccountService;
import br.com.bartzeit.customerportal.application.CustomerBookingService;
import br.com.bartzeit.customerportal.domain.CustomerPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Self-service endpoints for a signed-in marketplace customer. */
@RestController
@RequestMapping("/api/customer")
public class CustomerPortalController {
    private final CustomerAccountService accountService;
    private final CustomerBookingService bookingService;

    public CustomerPortalController(CustomerAccountService accountService, CustomerBookingService bookingService) {
        this.accountService = accountService;
        this.bookingService = bookingService;
    }

    @GetMapping("/me")
    public CustomerAccountService.ProfileResponse me(@AuthenticationPrincipal CustomerPrincipal principal) {
        return accountService.getProfile(principal);
    }

    @PutMapping("/me")
    public CustomerAccountService.ProfileResponse updateMe(@AuthenticationPrincipal CustomerPrincipal principal,
                                                           @Valid @RequestBody UpdateProfileRequest request) {
        return accountService.updateProfile(principal,
                new CustomerAccountService.UpdateProfileRequest(request.name(), request.phone()));
    }

    @GetMapping("/appointments")
    public List<CustomerBookingService.CustomerAppointmentResponse> myAppointments(
            @AuthenticationPrincipal CustomerPrincipal principal) {
        return bookingService.listMine(accountService.requireActive(principal));
    }

    @PostMapping("/appointments")
    public ResponseEntity<CustomerBookingService.CustomerAppointmentResponse> book(
            @AuthenticationPrincipal CustomerPrincipal principal,
            @Valid @RequestBody BookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.book(accountService.requireActive(principal),
                new CustomerBookingService.BookingRequest(request.barbershopSlug(), request.serviceId(),
                        request.barberId(), request.startsAt(), request.notes())));
    }

    @PostMapping("/appointments/{appointmentId}/cancel")
    public CustomerBookingService.CustomerAppointmentResponse cancel(
            @AuthenticationPrincipal CustomerPrincipal principal, @PathVariable UUID appointmentId) {
        return bookingService.cancel(accountService.requireActive(principal), appointmentId);
    }

    public record UpdateProfileRequest(@NotBlank @Size(max = 120) String name, @Size(max = 40) String phone) {
    }

    public record BookingRequest(
            @NotBlank @Size(max = 80) String barbershopSlug,
            @NotNull UUID serviceId,
            UUID barberId,
            @NotNull LocalDateTime startsAt,
            @Size(max = 500) String notes
    ) {
    }
}
