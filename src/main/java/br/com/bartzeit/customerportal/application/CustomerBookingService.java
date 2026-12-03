package br.com.bartzeit.customerportal.application;

import br.com.bartzeit.appointments.application.AppointmentService;
import br.com.bartzeit.appointments.domain.AppointmentSource;
import br.com.bartzeit.appointments.domain.AppointmentStatus;
import br.com.bartzeit.appointments.infrastructure.AppointmentRepository;
import br.com.bartzeit.customerportal.domain.CustomerAppointmentView;
import br.com.bartzeit.customerportal.domain.CustomerPrincipal;
import br.com.bartzeit.customerportal.infrastructure.CustomerAccountRepository;
import br.com.bartzeit.customerportal.infrastructure.CustomerAppointmentQueries;
import br.com.bartzeit.customers.domain.Customer;
import br.com.bartzeit.customers.infrastructure.CustomerRepository;
import br.com.bartzeit.shared.error.BusinessRuleException;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.error.SessionRevokedException;
import br.com.bartzeit.shared.tenant.TenantContext;
import br.com.bartzeit.shared.tenant.TenantResolver;
import br.com.bartzeit.tenants.domain.Barbershop;
import br.com.bartzeit.tenants.infrastructure.BarbershopRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Online booking for marketplace customers. Business rules:
 * <ul>
 *   <li>bookings at most {@value #MAX_ADVANCE_DAYS} days ahead and inside business hours;</li>
 *   <li>at most {@value #MAX_UPCOMING_PER_SHOP} upcoming bookings per barbershop per customer;</li>
 *   <li>customers may cancel up to {@link #CANCELLATION_NOTICE} before the start time.</li>
 * </ul>
 */
@Service
public class CustomerBookingService {
    static final int MAX_ADVANCE_DAYS = 60;
    static final int MAX_UPCOMING_PER_SHOP = 3;
    public static final Duration CANCELLATION_NOTICE = Duration.ofHours(2);
    private static final int HISTORY_LIMIT = 200;

    private final CustomerAccountRepository accountRepository;
    private final CustomerAppointmentQueries appointmentQueries;
    private final CustomerRepository customerRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentService appointmentService;
    private final BarbershopRepository barbershopRepository;
    private final TenantResolver tenantResolver;

    public CustomerBookingService(CustomerAccountRepository accountRepository,
                                  CustomerAppointmentQueries appointmentQueries,
                                  CustomerRepository customerRepository,
                                  AppointmentRepository appointmentRepository,
                                  AppointmentService appointmentService,
                                  BarbershopRepository barbershopRepository,
                                  TenantResolver tenantResolver) {
        this.accountRepository = accountRepository;
        this.appointmentQueries = appointmentQueries;
        this.customerRepository = customerRepository;
        this.appointmentRepository = appointmentRepository;
        this.appointmentService = appointmentService;
        this.barbershopRepository = barbershopRepository;
        this.tenantResolver = tenantResolver;
    }

    @Transactional
    public CustomerAppointmentResponse book(CustomerPrincipal principal, BookingRequest request) {
        CustomerPrincipal account = accountRepository.lockById(principal.id())
                .filter(CustomerPrincipal::isEnabled)
                .orElseThrow(SessionRevokedException::new);
        Barbershop shop = barbershopRepository.findBySlug(tenantResolver.resolve(request.barbershopSlug()))
                .filter(Barbershop::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Barbershop was not found."));
        TenantContext tenant = new TenantContext(shop.getSlug(), shop.getId());

        if (request.startsAt() == null || request.startsAt().isAfter(LocalDateTime.now().plusDays(MAX_ADVANCE_DAYS))) {
            throw new BusinessRuleException("TOO_FAR_AHEAD", "Bookings can be made at most 60 days ahead.");
        }
        Customer customer = customerRepository.findByAccount(shop.getId(), account.id())
                .orElseGet(() -> customerRepository.save(new Customer(UUID.randomUUID(), shop.getId(),
                        account.name(), account.getUsername(), account.phone(), account.id())));
        if (appointmentRepository.countActiveUpcomingForCustomer(shop.getId(), customer.getId(), LocalDateTime.now())
                >= MAX_UPCOMING_PER_SHOP) {
            throw new BusinessRuleException("BOOKING_LIMIT_REACHED",
                    "You already have the maximum number of upcoming bookings at this barbershop.");
        }

        AppointmentService.AppointmentResponse created = appointmentService.createAppointment(tenant,
                new AppointmentService.CreateAppointmentRequest(request.serviceId(), request.barberId(),
                        customer.getId(), null, request.startsAt(), request.notes()),
                AppointmentSource.ONLINE);
        return appointmentQueries.findForAccount(account.id(), created.id())
                .map(CustomerBookingService::toResponse)
                .orElseThrow(() -> new IllegalStateException("Created appointment is not visible to its customer."));
    }

    public List<CustomerAppointmentResponse> listMine(CustomerPrincipal principal) {
        return appointmentQueries.listForAccount(principal.id(), HISTORY_LIMIT).stream()
                .map(CustomerBookingService::toResponse)
                .toList();
    }

    @Transactional
    public CustomerAppointmentResponse cancel(CustomerPrincipal principal, UUID appointmentId) {
        CustomerAppointmentView appointment = appointmentQueries.findForAccount(principal.id(), appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment was not found."));
        if (!isCancellable(appointment)) {
            throw new BusinessRuleException("CANCELLATION_WINDOW_CLOSED",
                    "This appointment can no longer be cancelled online. Please contact the barbershop.");
        }
        appointmentService.updateStatus(new TenantContext(appointment.barbershopSlug(), appointment.tenantId()),
                appointmentId, AppointmentStatus.CANCELLED);
        return appointmentQueries.findForAccount(principal.id(), appointmentId)
                .map(CustomerBookingService::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment was not found."));
    }

    static boolean isCancellable(CustomerAppointmentView appointment) {
        return appointment.status() == AppointmentStatus.CONFIRMED
                && appointment.startsAt().isAfter(LocalDateTime.now().plus(CANCELLATION_NOTICE));
    }

    private static CustomerAppointmentResponse toResponse(CustomerAppointmentView view) {
        return new CustomerAppointmentResponse(view.id(), view.barbershopSlug(), view.barbershopName(),
                view.barbershopAddress(), view.barbershopPhone(), view.serviceId(), view.serviceName(),
                view.barberName(), view.startsAt(), view.endsAt(), view.durationMinutes(), view.price(),
                view.status(), view.notes(), isCancellable(view));
    }

    public record BookingRequest(String barbershopSlug, UUID serviceId, UUID barberId, LocalDateTime startsAt,
                                 String notes) {
    }

    public record CustomerAppointmentResponse(
            UUID id,
            String barbershopSlug,
            String barbershopName,
            String barbershopAddress,
            String barbershopPhone,
            UUID serviceId,
            String serviceName,
            String barberName,
            LocalDateTime startsAt,
            LocalDateTime endsAt,
            int durationMinutes,
            BigDecimal price,
            AppointmentStatus status,
            String notes,
            boolean cancellable
    ) {
    }
}
