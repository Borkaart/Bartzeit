package br.com.bartzeit.catalog.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public class PublicCatalogQueries {
    private final JdbcTemplate jdbcTemplate;

    public PublicCatalogQueries(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Active, publicly listed barbershops matching name or city, with their active-service summary. */
    public List<ListedBarbershop> search(String query, int limit, int offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.slug, t.name, t.city, t.address, t.phone, t.description,
                       (SELECT COUNT(*) FROM services s WHERE s.tenant_id = t.id AND s.active = TRUE) AS service_count,
                       (SELECT MIN(s.price) FROM services s WHERE s.tenant_id = t.id AND s.active = TRUE) AS starting_price
                FROM tenants t
                WHERE t.active = TRUE AND t.public_listing = TRUE
                """);
        List<Object> args = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            String pattern = "%" + escapeLike(query.trim().toLowerCase(Locale.ROOT)) + "%";
            sql.append(" AND (LOWER(t.name) LIKE ? ESCAPE '\\' OR LOWER(t.city) LIKE ? ESCAPE '\\'"
                    + " OR t.slug LIKE ? ESCAPE '\\')");
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY t.name LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(offset);
        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new ListedBarbershop(
                rs.getString("slug"),
                rs.getString("name"),
                rs.getString("city"),
                rs.getString("address"),
                rs.getString("phone"),
                rs.getString("description"),
                rs.getInt("service_count"),
                rs.getBigDecimal("starting_price")), args.toArray());
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public record ListedBarbershop(String slug, String name, String city, String address, String phone,
                                   String description, int serviceCount, BigDecimal startingPrice) {
    }
}
