package br.com.bartzeit.dashboard.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** Tenant-scoped aggregate queries for the owner dashboard. Every query filters by tenant_id. */
@Repository
public class DashboardQueries {
    private final JdbcTemplate jdbcTemplate;

    public DashboardQueries(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Totals totals(UUID tenantId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.queryForObject("""
                SELECT
                    COUNT(*) AS total,
                    COALESCE(SUM(CASE WHEN status <> 'CANCELLED' THEN 1 ELSE 0 END), 0) AS active,
                    COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed,
                    COALESCE(SUM(CASE WHEN status = 'CANCELLED' THEN 1 ELSE 0 END), 0) AS cancelled,
                    COALESCE(SUM(CASE WHEN status <> 'CANCELLED' AND source = 'ONLINE' THEN 1 ELSE 0 END), 0) AS online,
                    COALESCE(SUM(CASE WHEN status <> 'CANCELLED' THEN price ELSE 0 END), 0) AS expected_revenue,
                    COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN price ELSE 0 END), 0) AS completed_revenue
                FROM appointments
                WHERE tenant_id = ? AND starts_at >= ? AND starts_at < ?
                """, (rs, rowNum) -> new Totals(
                rs.getInt("total"), rs.getInt("active"), rs.getInt("completed"), rs.getInt("cancelled"),
                rs.getInt("online"), rs.getBigDecimal("expected_revenue"), rs.getBigDecimal("completed_revenue")),
                tenantId, from, to);
    }

    public int newCustomers(UUID tenantId, LocalDate since) {
        OffsetDateTime start = since.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customers WHERE tenant_id = ? AND created_at >= ?", Integer.class, tenantId, start);
        return count == null ? 0 : count;
    }

    public List<ServiceRanking> topServices(UUID tenantId, LocalDateTime from, LocalDateTime to, int limit) {
        return jdbcTemplate.query("""
                SELECT s.id, s.name, COUNT(*) AS appointments, COALESCE(SUM(a.price), 0) AS revenue
                FROM appointments a JOIN services s ON s.id = a.service_id AND s.tenant_id = a.tenant_id
                WHERE a.tenant_id = ? AND a.starts_at >= ? AND a.starts_at < ? AND a.status <> 'CANCELLED'
                GROUP BY s.id, s.name
                ORDER BY appointments DESC, revenue DESC
                LIMIT ?
                """, (rs, rowNum) -> new ServiceRanking(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getInt("appointments"), rs.getBigDecimal("revenue")), tenantId, from, to, limit);
    }

    public List<BarberLoad> barberLoad(UUID tenantId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.query("""
                SELECT b.id, b.name,
                    COALESCE(SUM(CASE WHEN a.id IS NOT NULL THEN 1 ELSE 0 END), 0) AS appointments,
                    COALESCE(SUM(a.duration_minutes), 0) AS booked_minutes,
                    COALESCE(SUM(CASE WHEN a.status = 'COMPLETED' THEN a.price ELSE 0 END), 0) AS revenue
                FROM barbers b
                LEFT JOIN appointments a ON a.barber_id = b.id AND a.tenant_id = b.tenant_id
                    AND a.starts_at >= ? AND a.starts_at < ? AND a.status <> 'CANCELLED'
                WHERE b.tenant_id = ? AND b.active = TRUE
                GROUP BY b.id, b.name
                ORDER BY b.name
                """, (rs, rowNum) -> new BarberLoad(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getInt("appointments"), rs.getInt("booked_minutes"), rs.getBigDecimal("revenue")),
                from, to, tenantId);
    }

    /** Completed revenue and active appointment count per day, for days that have any. */
    public List<DailyFigure> daily(UUID tenantId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.query("""
                SELECT CAST(starts_at AS DATE) AS appointment_day,
                    COALESCE(SUM(CASE WHEN status <> 'CANCELLED' THEN 1 ELSE 0 END), 0) AS appointments,
                    COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN price ELSE 0 END), 0) AS revenue
                FROM appointments
                WHERE tenant_id = ? AND starts_at >= ? AND starts_at < ?
                GROUP BY CAST(starts_at AS DATE)
                ORDER BY appointment_day
                """, (rs, rowNum) -> new DailyFigure(rs.getObject("appointment_day", LocalDate.class),
                rs.getInt("appointments"), rs.getBigDecimal("revenue")), tenantId, from, to);
    }

    public record Totals(int total, int active, int completed, int cancelled, int online,
                         BigDecimal expectedRevenue, BigDecimal completedRevenue) {
    }

    public record ServiceRanking(UUID serviceId, String name, int appointments, BigDecimal revenue) {
    }

    public record BarberLoad(UUID barberId, String name, int appointments, int bookedMinutes, BigDecimal revenue) {
    }

    public record DailyFigure(LocalDate day, int appointments, BigDecimal revenue) {
    }
}
