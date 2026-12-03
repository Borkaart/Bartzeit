package br.com.bartzeit.customerportal.infrastructure;

import br.com.bartzeit.appointments.domain.AppointmentStatus;
import br.com.bartzeit.customerportal.domain.CustomerAppointmentView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Cross-tenant reads that are always filtered by the customer account that owns the records. */
@Repository
public class CustomerAppointmentQueries {
    private static final String SELECT = """
            SELECT a.id, a.tenant_id, a.service_id, a.starts_at, a.ends_at, a.duration_minutes, a.price,
                   a.status, a.notes,
                   t.slug AS tenant_slug, t.name AS tenant_name, t.address AS tenant_address, t.phone AS tenant_phone,
                   s.name AS service_name, b.name AS barber_name
            FROM appointments a
            JOIN customers c ON c.id = a.customer_id AND c.tenant_id = a.tenant_id
            JOIN tenants t ON t.id = a.tenant_id
            JOIN services s ON s.id = a.service_id AND s.tenant_id = a.tenant_id
            JOIN barbers b ON b.id = a.barber_id AND b.tenant_id = a.tenant_id
            WHERE c.account_id = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public CustomerAppointmentQueries(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<CustomerAppointmentView> listForAccount(UUID accountId, int limit) {
        return jdbcTemplate.query(SELECT + " ORDER BY a.starts_at DESC LIMIT ?", this::mapOne, accountId, limit);
    }

    public Optional<CustomerAppointmentView> findForAccount(UUID accountId, UUID appointmentId) {
        return jdbcTemplate.query(SELECT + " AND a.id = ?", this::mapOne, accountId, appointmentId)
                .stream().findFirst();
    }

    private CustomerAppointmentView mapOne(ResultSet rs, int rowNum) throws SQLException {
        return new CustomerAppointmentView(
                rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getString("tenant_slug"),
                rs.getString("tenant_name"),
                rs.getString("tenant_address"),
                rs.getString("tenant_phone"),
                rs.getObject("service_id", UUID.class),
                rs.getString("service_name"),
                rs.getString("barber_name"),
                rs.getObject("starts_at", LocalDateTime.class),
                rs.getObject("ends_at", LocalDateTime.class),
                rs.getInt("duration_minutes"),
                rs.getBigDecimal("price"),
                AppointmentStatus.valueOf(rs.getString("status")),
                rs.getString("notes"));
    }
}
