package br.com.bartzeit.schedule.domain;

import java.time.LocalDateTime;
import java.util.UUID;

/** A period in which a barber does not take appointments (break, day off, personal commitment). */
public record ScheduleBlock(UUID id, UUID tenantId, UUID barberId, LocalDateTime startsAt, LocalDateTime endsAt,
                            String reason) {

    public boolean overlaps(LocalDateTime start, LocalDateTime end) {
        return startsAt.isBefore(end) && endsAt.isAfter(start);
    }
}
