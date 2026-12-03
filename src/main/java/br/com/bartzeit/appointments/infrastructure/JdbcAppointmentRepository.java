package br.com.bartzeit.appointments.infrastructure;

import br.com.bartzeit.appointments.domain.Appointment;
import br.com.bartzeit.appointments.domain.AppointmentDetails;
import br.com.bartzeit.appointments.domain.AppointmentSource;
import br.com.bartzeit.appointments.domain.AppointmentStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcAppointmentRepository implements AppointmentRepository {
    private static final String DETAILS_SELECT = """
            SELECT a.*, s.name AS service_name, b.name AS barber_name, c.phone AS customer_phone
            FROM appointments a
            JOIN services s ON s.id = a.service_id AND s.tenant_id = a.tenant_id
            JOIN barbers b ON b.id = a.barber_id AND b.tenant_id = a.tenant_id
            JOIN customers c ON c.id = a.customer_id AND c.tenant_id = a.tenant_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcAppointmentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Appointment save(Appointment appointment) {
        int updated = jdbcTemplate.update("""
                UPDATE appointments SET service_id = ?, barber_id = ?, customer_id = ?, customer_name = ?,
                    starts_at = ?, ends_at = ?, duration_minutes = ?, status = ?, notes = ?, price = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND tenant_id = ?
                """, appointment.getServiceId(), appointment.getBarberId(), appointment.getCustomerId(),
                appointment.getCustomerName(), appointment.getStartsAt(), appointment.getEndsAt(),
                appointment.getDurationMinutes(), appointment.getStatus().name(), appointment.getNotes(),
                appointment.getPrice(), appointment.getId(), appointment.getBarbershopId());
        if (updated == 0) {
            jdbcTemplate.update("""
                    INSERT INTO appointments (id, tenant_id, service_id, barber_id, customer_id, customer_name,
                        starts_at, ends_at, duration_minutes, status, notes, price, source)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, appointment.getId(), appointment.getBarbershopId(), appointment.getServiceId(),
                    appointment.getBarberId(), appointment.getCustomerId(), appointment.getCustomerName(),
                    appointment.getStartsAt(), appointment.getEndsAt(), appointment.getDurationMinutes(),
                    appointment.getStatus().name(), appointment.getNotes(), appointment.getPrice(),
                    appointment.getSource().name());
        }
        return appointment;
    }

    @Override
    public Optional<Appointment> findByIdAndBarbershopId(UUID id, UUID barbershopId) {
        return jdbcTemplate.query("SELECT * FROM appointments WHERE id = ? AND tenant_id = ?", this::mapOne, id, barbershopId)
                .stream().findFirst();
    }

    @Override
    public List<Appointment> findBetween(UUID barbershopId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.query("""
                SELECT * FROM appointments
                WHERE tenant_id = ? AND starts_at >= ? AND starts_at < ?
                ORDER BY starts_at
                """, this::mapOne, barbershopId, from, to);
    }

    @Override
    public List<Appointment> findByBarberBetween(UUID barbershopId, UUID barberId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.query("""
                SELECT * FROM appointments
                WHERE tenant_id = ? AND barber_id = ? AND starts_at >= ? AND starts_at < ?
                ORDER BY starts_at
                """, this::mapOne, barbershopId, barberId, from, to);
    }

    @Override
    public boolean hasOverlap(UUID barbershopId, UUID barberId, LocalDateTime startsAt, LocalDateTime endsAt,
                              UUID excludedAppointmentId) {
        String sql = """
                SELECT COUNT(*) FROM appointments
                WHERE tenant_id = ? AND barber_id = ? AND status <> ?
                    AND starts_at < ? AND ends_at > ?
                """ + (excludedAppointmentId == null ? "" : " AND id <> ?");
        Integer matches;
        if (excludedAppointmentId == null) {
            matches = jdbcTemplate.queryForObject(sql, Integer.class, barbershopId, barberId,
                    AppointmentStatus.CANCELLED.name(), endsAt, startsAt);
        } else {
            matches = jdbcTemplate.queryForObject(sql, Integer.class, barbershopId, barberId,
                    AppointmentStatus.CANCELLED.name(), endsAt, startsAt, excludedAppointmentId);
        }
        return matches != null && matches > 0;
    }

    @Override
    public List<Appointment> findActiveOverlapping(UUID barbershopId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.query("""
                SELECT * FROM appointments
                WHERE tenant_id = ? AND status <> ? AND starts_at < ? AND ends_at > ?
                ORDER BY starts_at
                """, this::mapOne, barbershopId, AppointmentStatus.CANCELLED.name(), to, from);
    }

    @Override
    public Optional<AppointmentDetails> findDetailsById(UUID barbershopId, UUID id) {
        return jdbcTemplate.query(DETAILS_SELECT + " WHERE a.tenant_id = ? AND a.id = ?",
                JdbcAppointmentRepository::mapDetails, barbershopId, id).stream().findFirst();
    }

    @Override
    public List<AppointmentDetails> findDetails(UUID barbershopId, LocalDateTime from, LocalDateTime to,
                                                UUID barberId, UUID customerId) {
        StringBuilder sql = new StringBuilder(DETAILS_SELECT)
                .append(" WHERE a.tenant_id = ? AND a.starts_at >= ? AND a.starts_at < ?");
        List<Object> args = new ArrayList<>(List.of(barbershopId, from, to));
        if (barberId != null) {
            sql.append(" AND a.barber_id = ?");
            args.add(barberId);
        }
        if (customerId != null) {
            sql.append(" AND a.customer_id = ?");
            args.add(customerId);
        }
        sql.append(" ORDER BY a.starts_at");
        return jdbcTemplate.query(sql.toString(), JdbcAppointmentRepository::mapDetails, args.toArray());
    }

    @Override
    public List<AppointmentDetails> findDetailsForCustomer(UUID barbershopId, UUID customerId, int limit) {
        return jdbcTemplate.query(DETAILS_SELECT + """
                 WHERE a.tenant_id = ? AND a.customer_id = ?
                ORDER BY a.starts_at DESC
                LIMIT ?
                """, JdbcAppointmentRepository::mapDetails, barbershopId, customerId, limit);
    }

    @Override
    public int countActiveUpcomingForCustomer(UUID barbershopId, UUID customerId, LocalDateTime now) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM appointments
                WHERE tenant_id = ? AND customer_id = ? AND starts_at >= ? AND status IN (?, ?)
                """, Integer.class, barbershopId, customerId, now,
                AppointmentStatus.CONFIRMED.name(), AppointmentStatus.IN_PROGRESS.name());
        return count == null ? 0 : count;
    }

    private Appointment mapOne(ResultSet rs, int rowNum) throws SQLException {
        return new Appointment(
                rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getObject("service_id", UUID.class),
                rs.getObject("barber_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getString("customer_name"),
                rs.getObject("starts_at", LocalDateTime.class),
                rs.getInt("duration_minutes"),
                AppointmentStatus.valueOf(rs.getString("status")),
                rs.getString("notes"),
                rs.getBigDecimal("price"),
                AppointmentSource.valueOf(rs.getString("source"))
        );
    }

    private static AppointmentDetails mapDetails(ResultSet rs, int rowNum) throws SQLException {
        return new AppointmentDetails(
                rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getObject("service_id", UUID.class),
                rs.getString("service_name"),
                rs.getObject("barber_id", UUID.class),
                rs.getString("barber_name"),
                rs.getObject("customer_id", UUID.class),
                rs.getString("customer_name"),
                rs.getString("customer_phone"),
                rs.getObject("starts_at", LocalDateTime.class),
                rs.getObject("ends_at", LocalDateTime.class),
                rs.getInt("duration_minutes"),
                rs.getBigDecimal("price"),
                AppointmentStatus.valueOf(rs.getString("status")),
                AppointmentSource.valueOf(rs.getString("source")),
                rs.getString("notes")
        );
    }
}
