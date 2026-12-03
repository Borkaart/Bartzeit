package br.com.bartzeit.myschedule.application;

import br.com.bartzeit.appointments.application.AppointmentService;
import br.com.bartzeit.appointments.domain.AppointmentStatus;
import br.com.bartzeit.barbers.application.BarberService;
import br.com.bartzeit.barbers.domain.Barber;
import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.identity.infrastructure.UserRepository;
import br.com.bartzeit.schedule.application.ScheduleBlockService;
import br.com.bartzeit.shared.error.BusinessRuleException;
import br.com.bartzeit.shared.error.SessionRevokedException;
import br.com.bartzeit.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.List;
import java.util.UUID;

/**
 * The signed-in professional's own schedule. The barber profile is resolved from the account link on
 * every request (never from the request body), so a barber can only see and change their own agenda.
 */
@Service
public class MyScheduleService {
    private final UserRepository userRepository;
    private final BarberService barberService;
    private final AppointmentService appointmentService;
    private final ScheduleBlockService blockService;

    public MyScheduleService(UserRepository userRepository, BarberService barberService,
                             AppointmentService appointmentService, ScheduleBlockService blockService) {
        this.userRepository = userRepository;
        this.barberService = barberService;
        this.appointmentService = appointmentService;
        this.blockService = blockService;
    }

    public BarberService.BarberResponse profile(TenantContext tenant, TenantUserPrincipal principal) {
        return barberService.toResponse(requireBarber(tenant, principal));
    }

    public List<AppointmentService.AppointmentResponse> agenda(TenantContext tenant, TenantUserPrincipal principal,
                                                               LocalDateTime from, LocalDateTime to) {
        Barber barber = requireBarber(tenant, principal);
        return appointmentService.listAppointments(tenant, from, to, barber.getId());
    }

    public AppointmentService.AppointmentResponse updateStatus(TenantContext tenant, TenantUserPrincipal principal,
                                                               UUID appointmentId, AppointmentStatus status) {
        Barber barber = requireBarber(tenant, principal);
        return appointmentService.updateStatusForBarber(tenant, barber.getId(), appointmentId, status);
    }

    public List<ScheduleBlockService.BlockResponse> blocks(TenantContext tenant, TenantUserPrincipal principal,
                                                           LocalDateTime from, LocalDateTime to) {
        return blockService.list(tenant, requireBarber(tenant, principal).getId(), from, to);
    }

    public ScheduleBlockService.BlockResponse createBlock(TenantContext tenant, TenantUserPrincipal principal,
                                                          ScheduleBlockService.CreateBlockRequest request) {
        return blockService.create(tenant, requireBarber(tenant, principal).getId(), request);
    }

    public void deleteBlock(TenantContext tenant, TenantUserPrincipal principal, UUID blockId) {
        blockService.delete(tenant, requireBarber(tenant, principal).getId(), blockId);
    }

    /** Day figures for the professional's home screen. Revenue counts completed appointments only. */
    public Summary summary(TenantContext tenant, TenantUserPrincipal principal, LocalDate date) {
        Barber barber = requireBarber(tenant, principal);
        LocalDate day = date == null ? LocalDate.now() : date;
        List<AppointmentService.AppointmentResponse> dayAppointments = appointmentService.listAppointments(
                tenant, day.atStartOfDay(), day.plusDays(1).atStartOfDay(), barber.getId());
        List<AppointmentService.AppointmentResponse> active = dayAppointments.stream()
                .filter(appointment -> appointment.status() != AppointmentStatus.CANCELLED)
                .toList();
        BigDecimal earned = active.stream()
                .filter(appointment -> appointment.status() == AppointmentStatus.COMPLETED)
                .map(AppointmentService.AppointmentResponse::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expected = active.stream()
                .map(AppointmentService.AppointmentResponse::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long completed = active.stream().filter(a -> a.status() == AppointmentStatus.COMPLETED).count();
        LocalDateTime now = LocalDateTime.now();
        AppointmentService.AppointmentResponse next = active.stream()
                .filter(a -> a.status() == AppointmentStatus.CONFIRMED && a.endsAt().isAfter(now))
                .findFirst().orElse(null);

        LocalDate weekStart = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        long weekCount = appointmentService.listAppointments(tenant, weekStart.atStartOfDay(),
                        weekStart.plusDays(7).atStartOfDay(), barber.getId()).stream()
                .filter(appointment -> appointment.status() != AppointmentStatus.CANCELLED)
                .count();
        return new Summary(day, active.size(), (int) completed, active.size() - (int) completed, earned, expected,
                next, (int) weekCount);
    }

    private Barber requireBarber(TenantContext tenant, TenantUserPrincipal principal) {
        UUID barberId = userRepository.findByIdAndTenantId(principal.id(), tenant.barbershopId())
                .orElseThrow(SessionRevokedException::new)
                .barberId();
        if (barberId == null) {
            throw new BusinessRuleException("NO_BARBER_PROFILE", "This account is not linked to a barber profile.");
        }
        return barberService.requireBarberInTenant(tenant, barberId);
    }

    public record Summary(LocalDate date, int appointments, int completed, int remaining, BigDecimal earned,
                          BigDecimal expected, AppointmentService.AppointmentResponse next, int weekAppointments) {
    }
}
