package br.com.bartzeit.customers.infrastructure;

import br.com.bartzeit.customers.domain.Customer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcCustomerRepository implements CustomerRepository {
    private final JdbcTemplate jdbcTemplate;

    public JdbcCustomerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Customer save(Customer customer) {
        int updated = jdbcTemplate.update("""
                UPDATE customers SET name = ?, email = ?, phone = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND tenant_id = ?
                """, customer.getName(), customer.getEmail(), customer.getPhone(), customer.getId(), customer.getBarbershopId());
        if (updated == 0) {
            jdbcTemplate.update("""
                    INSERT INTO customers (id, tenant_id, name, email, phone, account_id)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, customer.getId(), customer.getBarbershopId(), customer.getName(), customer.getEmail(),
                    customer.getPhone(), customer.getAccountId());
        }
        return customer;
    }

    @Override
    public Optional<Customer> findByIdAndBarbershopId(UUID id, UUID barbershopId) {
        return jdbcTemplate.query("SELECT * FROM customers WHERE id = ? AND tenant_id = ?", this::mapOne, id, barbershopId)
                .stream().findFirst();
    }

    @Override
    public List<Customer> findAllByBarbershopId(UUID barbershopId) {
        return jdbcTemplate.query("SELECT * FROM customers WHERE tenant_id = ? ORDER BY name", this::mapOne, barbershopId);
    }

    @Override
    public List<Customer> search(UUID barbershopId, String query, int limit) {
        String pattern = "%" + escapeLike(query.trim().toLowerCase(Locale.ROOT)) + "%";
        return jdbcTemplate.query("""
                SELECT * FROM customers
                WHERE tenant_id = ?
                    AND (LOWER(name) LIKE ? ESCAPE '\\' OR LOWER(COALESCE(email, '')) LIKE ? ESCAPE '\\'
                         OR COALESCE(phone, '') LIKE ? ESCAPE '\\')
                ORDER BY name
                LIMIT ?
                """, this::mapOne, barbershopId, pattern, pattern, pattern, limit);
    }

    @Override
    public Optional<Customer> findByAccount(UUID barbershopId, UUID accountId) {
        return jdbcTemplate.query("SELECT * FROM customers WHERE tenant_id = ? AND account_id = ?",
                this::mapOne, barbershopId, accountId).stream().findFirst();
    }

    @Override
    public void updateContactForAccount(UUID accountId, String name, String phone) {
        jdbcTemplate.update("""
                UPDATE customers SET name = ?, phone = ?, updated_at = CURRENT_TIMESTAMP WHERE account_id = ?
                """, name, phone, accountId);
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private Customer mapOne(ResultSet rs, int rowNum) throws SQLException {
        return new Customer(
                rs.getObject("id", UUID.class),
                rs.getObject("tenant_id", UUID.class),
                rs.getString("name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getObject("account_id", UUID.class)
        );
    }
}
