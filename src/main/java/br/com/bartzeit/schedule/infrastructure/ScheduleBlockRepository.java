package br.com.bartzeit.schedule.infrastructure;

import br.com.bartzeit.schedule.domain.ScheduleBlock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ScheduleBlockRepository {
    private final JdbcTemplate jdbcTemplate;

    public ScheduleBlockRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ScheduleBlock insert(ScheduleBlock block) {
        jdbcTemplate.update("""
                INSERT INTO schedule_blocks (id, tenant_id, barber_id, starts_at, ends_at, reason)
                VALUES (?, ?, ?, ?, ?, ?)
                """, block.id(), block.tenantId(), block.barberId(), block.startsAt(), block.endsAt(), block.reason());
        return block;
    }

    public Optional<ScheduleBlock> findById(UUID tenantId, UUID id) {
        return jdbcTemplate.query("SELECT * FROM schedule_blocks WHERE tenant_id = ? AND id = ?",
                this::mapOne, tenantId, id).stream().findFirst();
    }

    public void delete(UUID tenantId, UUID id) {
        jdbcTemplate.update("DELETE FROM schedule_blocks WHERE tenant_id = ? AND id = ?", tenantId, id);
    }

    /** Blocks of every barber in the tenant that intersect [from, to). */
    public List<ScheduleBlock> findOverlapping(UUID tenantId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.query("""
                SELECT * FROM schedule_blocks
                WHERE tenant_id = ? AND starts_at < ? AND ends_at > ?
                ORDER BY starts_at
                """, this::mapOne, tenantId, to, from);
    }

    public List<ScheduleBlock> findOverlappingForBarber(UUID tenantId, UUID barberId, LocalDateTime from, LocalDateTime to) {
        return jdbcTemplate.query("""
                SELECT * FROM schedule_blocks
                WHERE tenant_id = ? AND barber_id = ? AND starts_at < ? AND ends_at > ?
                ORDER BY starts_at
                """, this::mapOne, tenantId, barberId, to, from);
    }

    public boolean hasOverlap(UUID tenantId, UUID barberId, LocalDateTime from, LocalDateTime to) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM schedule_blocks
                WHERE tenant_id = ? AND barber_id = ? AND starts_at < ? AND ends_at > ?
                """, Integer.class, tenantId, barberId, to, from);
        return count != null && count > 0;
    }

    private ScheduleBlock mapOne(ResultSet rs, int rowNum) throws SQLException {
        return new ScheduleBlock(
                rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getObject("barber_id", UUID.class),
                rs.getObject("starts_at", LocalDateTime.class),
                rs.getObject("ends_at", LocalDateTime.class),
                rs.getString("reason"));
    }
}
