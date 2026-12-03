package br.com.bartzeit.customerportal.domain;

import br.com.bartzeit.appointments.domain.AppointmentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** An appointment as the customer sees it, across every barbershop they booked with. */
public record CustomerAppointmentView(
        UUID id,
        UUID tenantId,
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
        String notes
) {
}
