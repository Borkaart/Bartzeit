package br.com.bartzeit.appointments.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Read model of an appointment joined with the names staff screens need. */
public record AppointmentDetails(
        UUID id,
        UUID tenantId,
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
