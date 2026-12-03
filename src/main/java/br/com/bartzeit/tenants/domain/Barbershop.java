package br.com.bartzeit.tenants.domain;

import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;

public class Barbershop {
    public static final LocalTime DEFAULT_OPENING = LocalTime.of(9, 0);
    public static final LocalTime DEFAULT_CLOSING = LocalTime.of(20, 0);
    public static final int DEFAULT_SLOT_INTERVAL = 30;

    private UUID id;
    private String name;
    private String slug;
    private String city;
    private String address;
    private String phone;
    private boolean active = true;
    private String description;
    private LocalTime openingTime = DEFAULT_OPENING;
    private LocalTime closingTime = DEFAULT_CLOSING;
    private int slotIntervalMinutes = DEFAULT_SLOT_INTERVAL;
    private boolean publicListing = true;

    public Barbershop() {
    }

    public Barbershop(UUID id, String name, String slug, String city, String address, String phone, boolean active) {
        this.id = id;
        this.name = name;
        this.slug = slug;
        this.city = city;
        this.address = address;
        this.phone = phone;
        this.active = active;
    }

    /** True when a service of the given length starting at {@code start} fits inside business hours. */
    public boolean fitsBusinessHours(LocalTime start, int durationMinutes) {
        if (start.isBefore(openingTime)) {
            return false;
        }
        long endMinute = start.toSecondOfDay() / 60 + durationMinutes;
        return endMinute <= closingTime.toSecondOfDay() / 60;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LocalTime getOpeningTime() { return openingTime; }
    public void setOpeningTime(LocalTime openingTime) { this.openingTime = openingTime; }
    public LocalTime getClosingTime() { return closingTime; }
    public void setClosingTime(LocalTime closingTime) { this.closingTime = closingTime; }
    public int getSlotIntervalMinutes() { return slotIntervalMinutes; }
    public void setSlotIntervalMinutes(int slotIntervalMinutes) { this.slotIntervalMinutes = slotIntervalMinutes; }
    public boolean isPublicListing() { return publicListing; }
    public void setPublicListing(boolean publicListing) { this.publicListing = publicListing; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Barbershop that = (Barbershop) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
