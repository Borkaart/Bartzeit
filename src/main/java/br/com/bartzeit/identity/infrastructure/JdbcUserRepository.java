package br.com.bartzeit.identity.infrastructure;

import br.com.bartzeit.identity.domain.TenantUserPrincipal;
import br.com.bartzeit.identity.domain.UserRole;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcUserRepository implements UserRepository {
    private static final String SELECT_WITH_TENANT = """
            SELECT users.*, tenants.slug AS tenant_slug
            FROM users JOIN tenants ON tenants.id = users.tenant_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public TenantUserPrincipal save(TenantUserPrincipal user) {
        jdbcTemplate.update("""
                INSERT INTO users (id, tenant_id, name, email, password_hash, role, active, barber_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, user.id(), user.tenantId(), user.name(), user.getUsername(), user.getPassword(),
                user.role().name(), user.isEnabled(), user.barberId());
        return user;
    }

    @Override
    public Optional<TenantUserPrincipal> findByEmail(String email) {
        return jdbcTemplate.query(SELECT_WITH_TENANT + " WHERE users.email = ?", this::mapOne, email)
                .stream().findFirst();
    }

    @Override
    public Optional<TenantUserPrincipal> findByIdAndTenantId(UUID id, UUID tenantId) {
        return jdbcTemplate.query(SELECT_WITH_TENANT + " WHERE users.id = ? AND users.tenant_id = ?",
                this::mapOne, id, tenantId).stream().findFirst();
    }

    @Override
    public List<TenantUserPrincipal> findAllByTenantId(UUID tenantId) {
        return jdbcTemplate.query(SELECT_WITH_TENANT + " WHERE users.tenant_id = ? ORDER BY users.created_at",
                this::mapOne, tenantId);
    }

    @Override
    public boolean existsByEmail(String email) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE email = ?", Integer.class, email);
        return count != null && count > 0;
    }

    @Override
    public Optional<UUID> findUserIdByBarberId(UUID tenantId, UUID barberId) {
        return jdbcTemplate.query("SELECT id FROM users WHERE tenant_id = ? AND barber_id = ?",
                (rs, rowNum) -> rs.getObject("id", UUID.class), tenantId, barberId).stream().findFirst();
    }

    @Override
    public void updateActive(UUID id, UUID tenantId, boolean active) {
        jdbcTemplate.update("UPDATE users SET active = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ?",
                active, id, tenantId);
    }

    @Override
    public void updateBarberLink(UUID id, UUID tenantId, UUID barberId) {
        jdbcTemplate.update("UPDATE users SET barber_id = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ? AND tenant_id = ?",
                barberId, id, tenantId);
    }

    @Override
    public boolean isUserAndTenantActive(UUID id, UUID tenantId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM users JOIN tenants ON tenants.id = users.tenant_id
                WHERE users.id = ? AND users.tenant_id = ? AND users.active = TRUE AND tenants.active = TRUE
                """, Integer.class, id, tenantId);
        return count != null && count > 0;
    }

    private TenantUserPrincipal mapOne(ResultSet rs, int rowNum) throws SQLException {
        return new TenantUserPrincipal(
                rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getString("tenant_slug"),
                rs.getString("name"),
                rs.getString("email"),
                rs.getString("password_hash"),
                UserRole.valueOf(rs.getString("role")),
                rs.getBoolean("active"),
                rs.getObject("barber_id", UUID.class)
        );
    }
}
