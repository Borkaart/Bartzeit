package br.com.bartzeit.appointments.infrastructure;

import br.com.bartzeit.appointments.domain.Appointment;
import br.com.bartzeit.appointments.domain.AppointmentDetails;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepository {
    Appointment save(Appointment appointment);
    Optional<Appointment> findByIdAndBarbershopId(UUID id, UUID barbershopId);
    List<Appointment> findBetween(UUID barbershopId, LocalDateTime from, LocalDateTime to);
    List<Appointment> findByBarberBetween(UUID barbershopId, UUID barberId, LocalDateTime from, LocalDateTime to);
    boolean hasOverlap(UUID barbershopId, UUID barberId, LocalDateTime startsAt, LocalDateTime endsAt,
                       UUID excludedAppointmentId);

    /** Non-cancelled appointments of every barber that intersect [from, to). */
    List<Appointment> findActiveOverlapping(UUID barbershopId, LocalDateTime from, LocalDateTime to);

    Optional<AppointmentDetails> findDetailsById(UUID barbershopId, UUID id);

    /** Appointments starting in [from, to), optionally filtered by barber and/or customer, oldest first. */
    List<AppointmentDetails> findDetails(UUID barbershopId, LocalDateTime from, LocalDateTime to,
                                         UUID barberId, UUID customerId);

    /** Most recent appointments of one customer, newest first. */
    List<AppointmentDetails> findDetailsForCustomer(UUID barbershopId, UUID customerId, int limit);

    int countActiveUpcomingForCustomer(UUID barbershopId, UUID customerId, LocalDateTime now);
}
