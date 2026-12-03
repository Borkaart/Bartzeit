package br.com.bartzeit.appointments.application;

import br.com.bartzeit.appointments.domain.Appointment;
import br.com.bartzeit.appointments.domain.AppointmentDetails;
import br.com.bartzeit.appointments.domain.AppointmentSource;
import br.com.bartzeit.appointments.domain.AppointmentStatus;
import br.com.bartzeit.appointments.infrastructure.AppointmentRepository;
import br.com.bartzeit.barbers.application.BarberService;
import br.com.bartzeit.barbers.domain.Barber;
import br.com.bartzeit.barbers.infrastructure.BarberRepository;
import br.com.bartzeit.customers.domain.Customer;
import br.com.bartzeit.customers.infrastructure.CustomerRepository;
import br.com.bartzeit.schedule.domain.ScheduleBlock;
import br.com.bartzeit.schedule.infrastructure.ScheduleBlockRepository;
import br.com.bartzeit.services.application.ServiceCatalogService;
import br.com.bartzeit.services.domain.ServiceOffering;
import br.com.bartzeit.shared.error.BusinessRuleException;
import br.com.bartzeit.shared.error.ConflictException;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.tenant.TenantContext;
import br.com.bartzeit.tenants.domain.Barbershop;
import br.com.bartzeit.tenants.infrastructure.BarbershopRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AppointmentService {
    /** An appointment may be started/completed at most this long before its scheduled time. */
    static final Duration EARLY_START_TOLERANCE = Duration.ofMinutes(60);
    private static final Duration MAX_LIST_RANGE = Duration.ofDays(400);
    private static final int CUSTOMER_HISTORY_LIMIT = 100;

    private final AppointmentRepository appointmentRepository;
    private final BarberRepository barberRepository;
    private final CustomerRepository customerRepository;
    private final ServiceCatalogService serviceCatalogService;
    private final BarberService barberService;
    private final BarbershopRepository barbershopRepository;
    private final ScheduleBlockRepository scheduleBlockRepository;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              BarberRepository barberRepository,
                              CustomerRepository customerRepository,
                              ServiceCatalogService serviceCatalogService,
                              BarberService barberService,
                              BarbershopRepository barbershopRepository,
                              ScheduleBlockRepository scheduleBlockRepository) {
        this.appointmentRepository = appointmentRepository;
        this.barberRepository = barberRepository;
        this.customerRepository = customerRepository;
        this.serviceCatalogService = serviceCatalogService;
        this.barberService = barberService;
        this.barbershopRepository = barbershopRepository;
        this.scheduleBlockRepository = scheduleBlockRepository;
    }

    @Transactional
    public AppointmentResponse createAppointment(TenantContext tenant, CreateAppointmentRequest request) {
        return createAppointment(tenant, request, AppointmentSource.STAFF);
    }

    /**
     * Creates a booking. Online bookings must also fit the barbershop's business hours; the front desk
     * may book outside them (e.g. a late walk-in). Barber blocks and overlaps apply to every source.
     */
    @Transactional
    public AppointmentResponse createAppointment(TenantContext tenant, CreateAppointmentRequest request,
                                                 AppointmentSource source) {
        if (request.serviceId() == null || request.startsAt() == null) {
            throw new IllegalArgumentException("Service and start time are required.");
        }
        if (request.customerId() == null && (request.customerName() == null || request.customerName().isBlank())) {
            throw new IllegalArgumentException("A customer ID or customer name is required.");
        }

        ServiceOffering service = requireActiveService(tenant, request.serviceId());
        LocalDateTime startsAt = request.startsAt();
        if (startsAt.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Appointments cannot be scheduled in the past.");
        }
        if (source == AppointmentSource.ONLINE) {
            requireWithinBusinessHours(tenant, startsAt, service.getDurationMinutes());
        }
        Customer customer = resolveCustomer(tenant, request.customerId(), request.customerName(), null);
        Barber barber = lockAvailableBarber(tenant, request.barberId(), startsAt, service.getDurationMinutes(), null);

        Appointment appointment = new Appointment(
                UUID.randomUUID(),
                tenant.barbershopId(),
                service.getId(),
                barber.getId(),
                customer.getId(),
                customer.getName(),
                startsAt,
                service.getDurationMinutes(),
                AppointmentStatus.CONFIRMED,
                blankToNull(request.notes()),
                service.getPrice(),
                source
        );
        appointmentRepository.save(appointment);
        return getAppointment(tenant, appointment.getId());
    }

    public List<AppointmentResponse> listAppointments(TenantContext tenant, LocalDateTime from, LocalDateTime to) {
        return listAppointments(tenant, from, to, null);
    }

    public List<AppointmentResponse> listAppointments(
            TenantContext tenant, LocalDateTime from, LocalDateTime to, UUID barberId) {
        LocalDateTime start = from == null ? LocalDateTime.now().minusDays(7) : from;
        LocalDateTime end = to == null ? LocalDateTime.now().plusDays(30) : to;
        validateRange(start, end);
        return appointmentRepository.findDetails(tenant.barbershopId(), start, end, barberId, null).stream()
                .map(AppointmentService::toResponse)
                .toList();
    }

    public AppointmentResponse getAppointment(TenantContext tenant, UUID appointmentId) {
        return appointmentRepository.findDetailsById(tenant.barbershopId(), appointmentId)
                .map(AppointmentService::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment was not found in this tenant."));
    }

    public List<AppointmentResponse> listForCustomer(TenantContext tenant, UUID customerId) {
        customerRepository.findByIdAndBarbershopId(customerId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer was not found in this tenant."));
        return appointmentRepository.findDetailsForCustomer(tenant.barbershopId(), customerId, CUSTOMER_HISTORY_LIMIT)
                .stream().map(AppointmentService::toResponse).toList();
    }

    @Transactional
    public AppointmentResponse updateAppointment(
            TenantContext tenant, UUID appointmentId, CreateAppointmentRequest request) {
        Appointment appointment = appointmentRepository.findByIdAndBarbershopId(appointmentId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Appointment was not found in this tenant."));
        if (appointment.getStatus() == AppointmentStatus.COMPLETED
                || appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ConflictException("APPOINTMENT_CLOSED", "Completed or cancelled appointments cannot be changed.");
        }
        if (request.serviceId() == null || request.startsAt() == null) {
            throw new IllegalArgumentException("Service and start time are required.");
        }
        ServiceOffering service = requireActiveService(tenant, request.serviceId());
        Customer customer = resolveCustomer(tenant, request.customerId(), request.customerName(), appointment);
        if (request.startsAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Appointments cannot be scheduled in the past.");
        }
        Barber barber = lockAvailableBarber(
                tenant, request.barberId(), request.startsAt(), service.getDurationMinutes(), appointmentId);

        if (!service.getId().equals(appointment.getServiceId())) {
            appointment.setPrice(service.getPrice());
        }
        appointment.setServiceId(service.getId());
        appointment.setBarberId(barber.getId());
        appointment.setCustomerId(customer.getId());
        appointment.setCustomerName(customer.getName());
        appointment.setStartsAt(request.startsAt());
        appointment.setDurationMinutes(service.getDurationMinutes());
        appointment.setNotes(blankToNull(request.notes()));
        appointmentRepository.save(appointment);
        return getAppointment(tenant, appointmentId);
    }

    public List<AppointmentResponse> listAppointmentsForBarber(
            TenantContext tenant, UUID barberId, LocalDateTime from, LocalDateTime to) {
        barberService.requireBarberInTenant(tenant, barberId);
        return listAppointments(tenant, from, to, barberId);
    }

    /**
     * Free start times per active barber for one service on one date, within business hours,
     * skipping existing appointments, barber blocks and times already in the past.
     * Data for the whole day is loaded once and checked in memory.
     */
    public List<BarberAvailabilityResponse> getAvailability(TenantContext tenant, LocalDate date, UUID serviceId) {
        return getAvailability(tenant, date, serviceId, null);
    }

    public List<BarberAvailabilityResponse> getAvailability(TenantContext tenant, LocalDate date, UUID serviceId,
                                                            UUID barberId) {
        ServiceOffering service = requireActiveService(tenant, serviceId);
        Barbershop shop = requireShop(tenant);
        List<Barber> barbers = barberRepository.findAllByBarbershopId(tenant.barbershopId()).stream()
                .filter(Barber::isActive)
                .filter(barber -> barberId == null || barber.getId().equals(barberId))
                .toList();

        LocalDateTime dayStart = date.atTime(shop.getOpeningTime());
        LocalDateTime dayEnd = date.atTime(shop.getClosingTime());
        Map<UUID, List<Appointment>> appointmentsByBarber = appointmentRepository
                .findActiveOverlapping(tenant.barbershopId(), dayStart, dayEnd).stream()
                .collect(Collectors.groupingBy(Appointment::getBarberId));
        Map<UUID, List<ScheduleBlock>> blocksByBarber = scheduleBlockRepository
                .findOverlapping(tenant.barbershopId(), dayStart, dayEnd).stream()
                .collect(Collectors.groupingBy(ScheduleBlock::barberId));
        LocalDateTime now = LocalDateTime.now();

        List<BarberAvailabilityResponse> responses = new ArrayList<>();
        for (Barber barber : barbers) {
            List<Appointment> taken = appointmentsByBarber.getOrDefault(barber.getId(), List.of());
            List<ScheduleBlock> blocks = blocksByBarber.getOrDefault(barber.getId(), List.of());
            List<LocalDateTime> availableSlots = new ArrayList<>();
            LocalDateTime current = dayStart;
            while (!current.plusMinutes(service.getDurationMinutes()).isAfter(dayEnd)) {
                LocalDateTime slotStart = current;
                LocalDateTime slotEnd = current.plusMinutes(service.getDurationMinutes());
                boolean free = slotStart.isAfter(now)
                        && taken.stream().noneMatch(appointment -> appointment.overlaps(slotStart, slotEnd))
                        && blocks.stream().noneMatch(block -> block.overlaps(slotStart, slotEnd));
                if (free) {
                    availableSlots.add(slotStart);
                }
                current = current.plusMinutes(shop.getSlotIntervalMinutes());
            }
            responses.add(new BarberAvailabilityResponse(barber.getId(), barber.getName(),
                    !availableSlots.isEmpty(), availableSlots));
        }
        return responses;
    }

    @Transactional
    public AppointmentResponse updateStatus(TenantContext tenant, UUID appointmentId, AppointmentStatus status) {
        Appointment appointment = appointmentRepository.findByIdAndBarbershopId(appointmentId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Appointment was not found in this tenant."));
        applyStatus(appointment, status);
        return getAppointment(tenant, appointmentId);
    }

    /** Status change requested by a barber: only appointments in their own schedule are visible. */
    @Transactional
    public AppointmentResponse updateStatusForBarber(TenantContext tenant, UUID barberId, UUID appointmentId,
                                                     AppointmentStatus status) {
        Appointment appointment = appointmentRepository.findByIdAndBarbershopId(appointmentId, tenant.barbershopId())
                .filter(found -> found.getBarberId().equals(barberId))
                .orElseThrow(() -> new ResourceNotFoundException("Appointment was not found in this schedule."));
        applyStatus(appointment, status);
        return getAppointment(tenant, appointmentId);
    }

    private void applyStatus(Appointment appointment, AppointmentStatus status) {
        if (!appointment.canTransitionTo(status)) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "The requested appointment status transition is not allowed.");
        }
        if ((status == AppointmentStatus.IN_PROGRESS || status == AppointmentStatus.COMPLETED)
                && appointment.getStartsAt().isAfter(LocalDateTime.now().plus(EARLY_START_TOLERANCE))) {
            throw new BusinessRuleException("APPOINTMENT_NOT_STARTED",
                    "An appointment can only be started or completed close to its scheduled time.");
        }
        appointment.setStatus(status);
        appointmentRepository.save(appointment);
    }

    private ServiceOffering requireActiveService(TenantContext tenant, UUID serviceId) {
        ServiceOffering service = serviceCatalogService.requireServiceInTenant(tenant, serviceId);
        if (!service.isActive()) {
            throw new ConflictException("SERVICE_INACTIVE", "The selected service is inactive.");
        }
        return service;
    }

    private Barbershop requireShop(TenantContext tenant) {
        return barbershopRepository.findById(tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Tenant was not found."));
    }

    private void requireWithinBusinessHours(TenantContext tenant, LocalDateTime startsAt, int durationMinutes) {
        Barbershop shop = requireShop(tenant);
        if (!shop.fitsBusinessHours(startsAt.toLocalTime(), durationMinutes)) {
            throw new BusinessRuleException("OUTSIDE_BUSINESS_HOURS",
                    "The requested time is outside the barbershop's business hours.");
        }
    }

    private Customer resolveCustomer(
            TenantContext tenant, UUID customerId, String customerName, Appointment existingAppointment) {
        if (customerId != null) {
            return customerRepository.findByIdAndBarbershopId(customerId, tenant.barbershopId())
                    .orElseThrow(() -> new ResourceNotFoundException("Customer was not found in this tenant."));
        }
        if ((customerName == null || customerName.isBlank()) && existingAppointment != null) {
            return customerRepository.findByIdAndBarbershopId(existingAppointment.getCustomerId(), tenant.barbershopId())
                    .orElseThrow(() -> new ResourceNotFoundException("Customer was not found in this tenant."));
        }
        if (customerName == null || customerName.isBlank()) {
            throw new IllegalArgumentException("A customer ID or customer name is required.");
        }
        Customer customer = new Customer(UUID.randomUUID(), tenant.barbershopId(), customerName.trim(), null, null);
        return customerRepository.save(customer);
    }

    private Barber lockAvailableBarber(TenantContext tenant, UUID barberId, LocalDateTime startsAt, int durationMinutes,
                                       UUID excludedAppointmentId) {
        LocalDateTime endsAt = startsAt.plusMinutes(durationMinutes);
        if (barberId != null) {
            Barber barber = barberRepository.lockByIdAndBarbershopId(barberId, tenant.barbershopId())
                    .orElseThrow(() -> new ResourceNotFoundException("Barber was not found in this tenant."));
            if (!barber.isActive()) {
                throw new ConflictException("BARBER_INACTIVE", "The selected barber is inactive.");
            }
            if (isBusy(tenant, barber.getId(), startsAt, endsAt, excludedAppointmentId)) {
                throw new ConflictException("SLOT_UNAVAILABLE",
                        "The selected barber has a conflicting appointment at the requested time.");
            }
            return barber;
        }

        for (Barber candidate : barberRepository.findAllByBarbershopId(tenant.barbershopId())) {
            if (!candidate.isActive()) {
                continue;
            }
            Barber barber = barberRepository.lockByIdAndBarbershopId(candidate.getId(), tenant.barbershopId())
                    .orElseThrow(() -> new ResourceNotFoundException("Barber was not found in this tenant."));
            if (barber.isActive() && !isBusy(tenant, barber.getId(), startsAt, endsAt, excludedAppointmentId)) {
                return barber;
            }
        }
        throw new ConflictException("SLOT_UNAVAILABLE", "No barber is available at the requested time.");
    }

    private boolean isBusy(TenantContext tenant, UUID barberId, LocalDateTime startsAt, LocalDateTime endsAt,
                           UUID excludedAppointmentId) {
        return appointmentRepository.hasOverlap(tenant.barbershopId(), barberId, startsAt, endsAt, excludedAppointmentId)
                || scheduleBlockRepository.hasOverlap(tenant.barbershopId(), barberId, startsAt, endsAt);
    }

    private void validateRange(LocalDateTime from, LocalDateTime to) {
        if (!from.isBefore(to)) {
            throw new IllegalArgumentException("The start of the requested range must be before its end.");
        }
        if (Duration.between(from, to).compareTo(MAX_LIST_RANGE) > 0) {
            throw new IllegalArgumentException("The requested range is too long.");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static AppointmentResponse toResponse(AppointmentDetails details) {
        return new AppointmentResponse(
                details.id(),
                details.tenantId(),
                details.serviceId(),
                details.serviceName(),
                details.barberId(),
                details.barberName(),
                details.customerId(),
                details.customerName(),
                details.customerPhone(),
                details.startsAt(),
                details.endsAt(),
                details.durationMinutes(),
                details.price(),
                details.status(),
                details.source(),
                details.notes()
        );
    }

    public record CreateAppointmentRequest(
            UUID serviceId,
            UUID barberId,
            UUID customerId,
            String customerName,
            LocalDateTime startsAt,
            String notes
    ) {
    }

    public record AppointmentResponse(
            UUID id,
            UUID barbershopId,
            UUID serviceId,
            String serviceName,
            UUID barberId,
            String barberName,
            UUID customerId,
            String customerName,
            String customerPhone,
            LocalDateTime startsAt,
            LocalDateTime endsAt,
            int durationMinutes,
            BigDecimal price,
            AppointmentStatus status,
            AppointmentSource source,
            String notes
    ) {
    }

    public record BarberAvailabilityResponse(
            UUID barberId,
            String barberName,
            boolean available,
            List<LocalDateTime> slots
    ) {
    }
}
