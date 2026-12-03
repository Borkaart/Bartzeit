package br.com.bartzeit.tenants.infrastructure;

import br.com.bartzeit.tenants.domain.Barbershop;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcBarbershopRepository implements BarbershopRepository {
    private final JdbcTemplate jdbcTemplate;

    public JdbcBarbershopRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Barbershop save(Barbershop barbershop) {
        jdbcTemplate.update("""
                INSERT INTO tenants (id, name, slug, city, address, phone, active, description,
                    opening_time, closing_time, slot_interval_minutes, public_listing)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, barbershop.getId(), barbershop.getName(), barbershop.getSlug(),
                barbershop.getCity(), barbershop.getAddress(), barbershop.getPhone(), barbershop.isActive(),
                barbershop.getDescription(), barbershop.getOpeningTime(), barbershop.getClosingTime(),
                barbershop.getSlotIntervalMinutes(), barbershop.isPublicListing());
        return barbershop;
    }

    @Override
    public void updateSettings(Barbershop barbershop) {
        jdbcTemplate.update("""
                UPDATE tenants SET name = ?, city = ?, address = ?, phone = ?, description = ?,
                    opening_time = ?, closing_time = ?, slot_interval_minutes = ?, public_listing = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, barbershop.getName(), barbershop.getCity(), barbershop.getAddress(), barbershop.getPhone(),
                barbershop.getDescription(), barbershop.getOpeningTime(), barbershop.getClosingTime(),
                barbershop.getSlotIntervalMinutes(), barbershop.isPublicListing(), barbershop.getId());
    }

    @Override
    public Optional<Barbershop> findById(UUID id) {
        return jdbcTemplate.query("SELECT * FROM tenants WHERE id = ?", JdbcBarbershopRepository::mapOne, id)
                .stream().findFirst();
    }

    @Override
    public Optional<Barbershop> findBySlug(String slug) {
        return jdbcTemplate.query("SELECT * FROM tenants WHERE slug = ?", JdbcBarbershopRepository::mapOne, slug)
                .stream().findFirst();
    }

    public static Barbershop mapOne(ResultSet rs, int rowNum) throws SQLException {
        Barbershop shop = new Barbershop(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("slug"),
                rs.getString("city"),
                rs.getString("address"),
                rs.getString("phone"),
                rs.getBoolean("active")
        );
        shop.setDescription(rs.getString("description"));
        shop.setOpeningTime(rs.getObject("opening_time", LocalTime.class));
        shop.setClosingTime(rs.getObject("closing_time", LocalTime.class));
        shop.setSlotIntervalMinutes(rs.getInt("slot_interval_minutes"));
        shop.setPublicListing(rs.getBoolean("public_listing"));
        return shop;
    }
}
