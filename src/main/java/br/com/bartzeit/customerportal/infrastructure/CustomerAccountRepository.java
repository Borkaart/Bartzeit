package br.com.bartzeit.customerportal.infrastructure;

import br.com.bartzeit.customerportal.domain.CustomerPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CustomerAccountRepository {
    private final JdbcTemplate jdbcTemplate;

    public CustomerAccountRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(CustomerPrincipal account) {
        jdbcTemplate.update("""
                INSERT INTO customer_accounts (id, name, email, phone, password_hash, active)
                VALUES (?, ?, ?, ?, ?, ?)
                """, account.id(), account.name(), account.getUsername(), account.phone(), account.getPassword(),
                account.isEnabled());
    }

    public Optional<CustomerPrincipal> findByEmail(String email) {
        return jdbcTemplate.query("SELECT * FROM customer_accounts WHERE email = ?", this::mapOne, email)
                .stream().findFirst();
    }

    public Optional<CustomerPrincipal> findById(UUID id) {
        return jdbcTemplate.query("SELECT * FROM customer_accounts WHERE id = ?", this::mapOne, id)
                .stream().findFirst();
    }

    /** Locks the account row so concurrent bookings by one customer are serialized. */
    public Optional<CustomerPrincipal> lockById(UUID id) {
        return jdbcTemplate.query("SELECT * FROM customer_accounts WHERE id = ? FOR UPDATE", this::mapOne, id)
                .stream().findFirst();
    }

    public boolean existsByEmail(String email) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM customer_accounts WHERE email = ?",
                Integer.class, email);
        return count != null && count > 0;
    }

    public void updateProfile(UUID id, String name, String phone) {
        jdbcTemplate.update("UPDATE customer_accounts SET name = ?, phone = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                name, phone, id);
    }

    private CustomerPrincipal mapOne(ResultSet rs, int rowNum) throws SQLException {
        return new CustomerPrincipal(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getString("password_hash"),
                rs.getBoolean("active"));
    }
}
