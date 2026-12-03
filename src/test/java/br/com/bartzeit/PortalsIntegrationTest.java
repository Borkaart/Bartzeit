package br.com.bartzeit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end API flows of the customer, barber and administration areas. */
@SpringBootTest
@AutoConfigureMockMvc
class PortalsIntegrationTest {
    private static final LocalDate BOOKING_DAY = LocalDate.now().plusDays(2);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(mockMvc, objectMapper);
    }

    @Test
    void customerBrowsesPublicCatalogBooksAndCancelsOnline() throws Exception {
        ApiTestClient.Tenant tenant = api.registerTenant();
        String serviceId = api.createService(tenant, 30, "25.00");
        String barberId = api.createBarber(tenant, "Barber One");

        mockMvc.perform(get("/api/public/barbershops").param("q", tenant.slug().substring(5)).param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value(tenant.slug()))
                .andExpect(jsonPath("$[0].startingPrice").value(25.0));
        mockMvc.perform(get("/api/public/barbershops/{slug}/services", tenant.slug()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(serviceId))
                .andExpect(jsonPath("$[0].barbershopId").doesNotExist());
        mockMvc.perform(get("/api/public/barbershops/{slug}/availability", tenant.slug())
                        .param("date", BOOKING_DAY.toString()).param("serviceId", serviceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].barberId").value(barberId))
                .andExpect(jsonPath("$[0].slots[0]").value(BOOKING_DAY.atTime(9, 0) + ":00"));

        ApiTestClient.Customer customer = api.registerCustomer();
        api.call(customer.session(), GET, "/api/auth/session", null)
                .andExpect(jsonPath("$.accountType").value("CUSTOMER"))
                .andExpect(jsonPath("$.customer.email").value(customer.email()));

        String startsAt = BOOKING_DAY.atTime(10, 0).toString();
        JsonNode booked = api.json(api.call(customer.session(), POST, "/api/customer/appointments", """
                {"barbershopSlug":"%s","serviceId":"%s","barberId":"%s","startsAt":"%s","notes":"First visit"}
                """.formatted(tenant.slug(), serviceId, barberId, startsAt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.barbershopName").value("Example Shop"))
                .andExpect(jsonPath("$.price").value(25.0))
                .andExpect(jsonPath("$.cancellable").value(true)));
        String appointmentId = booked.get("id").asString();

        // The front desk sees the online booking and a customer record linked to the account.
        api.call(tenant.owner(), GET, "/api/v1/barbershops/{slug}/appointments/{id}", null, tenant.slug(), appointmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("ONLINE"))
                .andExpect(jsonPath("$.serviceName").value("Example Cut"))
                .andExpect(jsonPath("$.customerPhone").value("555-0101"));
        api.call(tenant.owner(), GET, "/api/v1/barbershops/{slug}/customers", null, tenant.slug())
                .andExpect(jsonPath("$[0].onlineAccount").value(true));

        // Same slot for another customer conflicts; outside business hours is rejected.
        ApiTestClient.Customer other = api.registerCustomer();
        api.call(other.session(), POST, "/api/customer/appointments", """
                {"barbershopSlug":"%s","serviceId":"%s","barberId":"%s","startsAt":"%s"}
                """.formatted(tenant.slug(), serviceId, barberId, startsAt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_UNAVAILABLE"));
        api.call(other.session(), POST, "/api/customer/appointments", """
                {"barbershopSlug":"%s","serviceId":"%s","startsAt":"%s"}
                """.formatted(tenant.slug(), serviceId, BOOKING_DAY.atTime(7, 0)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OUTSIDE_BUSINESS_HOURS"));

        // Accounts and areas do not cross: other customers, staff routes, customer routes.
        api.call(other.session(), POST, "/api/customer/appointments/{id}/cancel", null, appointmentId)
                .andExpect(status().isNotFound());
        api.call(customer.session(), GET, "/api/v1/barbershops/{slug}/appointments", null, tenant.slug())
                .andExpect(status().isForbidden());
        api.call(tenant.owner(), GET, "/api/customer/appointments", null)
                .andExpect(status().isForbidden());

        api.call(customer.session(), GET, "/api/customer/appointments", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].barberName").value("Barber One"));
        api.call(customer.session(), POST, "/api/customer/appointments/{id}/cancel", null, appointmentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellable").value(false));
    }

    @Test
    void customerUpcomingBookingsPerShopAreLimited() throws Exception {
        ApiTestClient.Tenant tenant = api.registerTenant();
        String serviceId = api.createService(tenant, 30, "25.00");
        api.createBarber(tenant, "Barber One");
        ApiTestClient.Customer customer = api.registerCustomer();

        for (int hour = 9; hour < 12; hour++) {
            api.call(customer.session(), POST, "/api/customer/appointments", """
                    {"barbershopSlug":"%s","serviceId":"%s","startsAt":"%s"}
                    """.formatted(tenant.slug(), serviceId, BOOKING_DAY.atTime(hour, 0)))
                    .andExpect(status().isCreated());
        }
        api.call(customer.session(), POST, "/api/customer/appointments", """
                {"barbershopSlug":"%s","serviceId":"%s","startsAt":"%s"}
                """.formatted(tenant.slug(), serviceId, BOOKING_DAY.atTime(14, 0)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BOOKING_LIMIT_REACHED"));
    }

    @Test
    void barberAreaIsScopedToTheLinkedProfile() throws Exception {
        ApiTestClient.Tenant tenant = api.registerTenant();
        String serviceId = api.createService(tenant, 30, "40.00");
        String barberEmail = "barber-" + UUID.randomUUID() + "@example.test";
        JsonNode barberUser = api.json(api.call(tenant.owner(), POST, "/api/v1/barbershops/{slug}/users", """
                {"name":"Linked Barber","email":"%s","password":"%s","role":"BARBER"}
                """.formatted(barberEmail, ApiTestClient.PASSWORD), tenant.slug())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("BARBER")));
        String linkedBarberId = barberUser.get("barberId").asString();
        String otherBarberId = api.createBarber(tenant, "Other Barber");

        String mine = createStaffAppointment(tenant, serviceId, linkedBarberId, BOOKING_DAY.atTime(10, 0));
        String theirs = createStaffAppointment(tenant, serviceId, otherBarberId, BOOKING_DAY.atTime(10, 0));

        MockHttpSession barber = api.staffLogin(barberEmail);
        api.call(barber, GET, "/api/auth/session", null)
                .andExpect(jsonPath("$.accountType").value("STAFF"))
                .andExpect(jsonPath("$.staff.role").value("BARBER"))
                .andExpect(jsonPath("$.staff.barberId").value(linkedBarberId));
        api.call(barber, GET, "/api/v1/barbershops/{slug}/me/barber", null, tenant.slug())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Linked Barber"));
        api.call(barber, GET, "/api/v1/barbershops/{slug}/me/appointments", null, tenant.slug())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(mine));

        // Barbers cannot reach the front desk routes or other barbers' appointments.
        api.call(barber, GET, "/api/v1/barbershops/{slug}/appointments", null, tenant.slug())
                .andExpect(status().isForbidden());
        api.call(barber, PATCH, "/api/v1/barbershops/{slug}/me/appointments/{id}/status",
                        "{\"status\":\"CANCELLED\"}", tenant.slug(), theirs)
                .andExpect(status().isNotFound());
        api.call(barber, PATCH, "/api/v1/barbershops/{slug}/me/appointments/{id}/status",
                        "{\"status\":\"IN_PROGRESS\"}", tenant.slug(), mine)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("APPOINTMENT_NOT_STARTED"));

        // Blocks: cannot cover an existing appointment; a valid block removes slots from availability.
        api.call(barber, POST, "/api/v1/barbershops/{slug}/me/blocks", """
                {"startsAt":"%s","endsAt":"%s","reason":"Overlap"}
                """.formatted(BOOKING_DAY.atTime(9, 30), BOOKING_DAY.atTime(10, 30)), tenant.slug())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPOINTMENTS_IN_PERIOD"));
        String blockId = api.json(api.call(barber, POST, "/api/v1/barbershops/{slug}/me/blocks", """
                {"startsAt":"%s","endsAt":"%s","reason":"Lunch"}
                """.formatted(BOOKING_DAY.atTime(12, 0), BOOKING_DAY.atTime(13, 0)), tenant.slug())
                .andExpect(status().isCreated())).get("id").asString();
        JsonNode availability = api.json(mockMvc.perform(get("/api/public/barbershops/{slug}/availability", tenant.slug())
                .param("date", BOOKING_DAY.toString()).param("serviceId", serviceId)
                .param("barberId", linkedBarberId)));
        String slots = availability.get(0).get("slots").toString();
        assertFalse(slots.contains(BOOKING_DAY.atTime(12, 0) + ":00"));
        assertFalse(slots.contains(BOOKING_DAY.atTime(10, 0) + ":00"));
        assertTrue(slots.contains(BOOKING_DAY.atTime(13, 0) + ":00"));

        api.call(barber, PATCH, "/api/v1/barbershops/{slug}/me/appointments/{id}/status",
                        "{\"status\":\"CANCELLED\"}", tenant.slug(), mine)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        api.call(barber, DELETE, "/api/v1/barbershops/{slug}/me/blocks/{id}", null, tenant.slug(), blockId)
                .andExpect(status().isNoContent());
        api.call(barber, GET, "/api/v1/barbershops/{slug}/me/summary", null, tenant.slug())
                .andExpect(status().isOk());

        // The owner has no linked profile until one is assigned.
        api.call(tenant.owner(), GET, "/api/v1/barbershops/{slug}/me/barber", null, tenant.slug())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NO_BARBER_PROFILE"));
        api.call(tenant.owner(), PUT, "/api/v1/barbershops/{slug}/users/{id}/barber-link",
                        "{\"barberId\":\"%s\"}".formatted(linkedBarberId), tenant.slug(), ownerId(tenant))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BARBER_ALREADY_LINKED"));
        api.call(tenant.owner(), PUT, "/api/v1/barbershops/{slug}/users/{id}/barber-link",
                        "{\"barberId\":\"%s\"}".formatted(otherBarberId), tenant.slug(), ownerId(tenant))
                .andExpect(status().isOk());
        api.call(tenant.owner(), GET, "/api/v1/barbershops/{slug}/me/appointments", null, tenant.slug())
                .andExpect(jsonPath("$[0].id").value(theirs));
    }

    @Test
    void ownerManagesSettingsCatalogTeamAndDashboard() throws Exception {
        ApiTestClient.Tenant tenant = api.registerTenant();
        String serviceId = api.createService(tenant, 30, "30.00");
        api.createBarber(tenant, "Barber One");

        api.call(tenant.owner(), PUT, "/api/v1/barbershops/{slug}", """
                {"name":"Renamed Shop","city":"Test City","address":"10 Example Street","phone":"555-0100",
                 "description":"Classic cuts","openingTime":"10:00","closingTime":"12:00",
                 "slotIntervalMinutes":60,"publicListing":false}
                """, tenant.slug())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed Shop"));
        mockMvc.perform(get("/api/public/barbershops/{slug}/availability", tenant.slug())
                        .param("date", BOOKING_DAY.toString()).param("serviceId", serviceId))
                .andExpect(jsonPath("$[0].slots.length()").value(2));
        // Unlisted shops are hidden from search but reachable by link.
        mockMvc.perform(get("/api/public/barbershops").param("q", "Renamed Shop").param("size", "50"))
                .andExpect(jsonPath("$[?(@.slug == '%s')]".formatted(tenant.slug())).isEmpty());
        mockMvc.perform(get("/api/public/barbershops/{slug}", tenant.slug()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Classic cuts"));
        api.call(tenant.owner(), PUT, "/api/v1/barbershops/{slug}", """
                {"name":"Shop","city":"City","address":"Street","openingTime":"12:00","closingTime":"10:00",
                 "slotIntervalMinutes":30,"publicListing":true}
                """, tenant.slug())
                .andExpect(status().isUnprocessableContent());

        api.call(tenant.owner(), PUT, "/api/v1/barbershops/{slug}/services/{id}", """
                {"name":"Premium Cut","durationMinutes":45,"price":55.50}
                """, tenant.slug(), serviceId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(55.5));
        api.call(tenant.owner(), PATCH, "/api/v1/barbershops/{slug}/services/{id}/status",
                        "{\"active\":false}", tenant.slug(), serviceId)
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/public/barbershops/{slug}/services", tenant.slug()))
                .andExpect(jsonPath("$").isEmpty());
        api.call(tenant.owner(), GET, "/api/v1/barbershops/{slug}/services?includeInactive=true", null, tenant.slug())
                .andExpect(jsonPath("$.length()").value(1));

        String staffEmail = "staff-" + UUID.randomUUID() + "@example.test";
        String staffId = api.json(api.call(tenant.owner(), POST, "/api/v1/barbershops/{slug}/users", """
                {"name":"Front Desk","email":"%s","password":"%s","role":"STAFF"}
                """.formatted(staffEmail, ApiTestClient.PASSWORD), tenant.slug())
                .andExpect(status().isCreated())).get("id").asString();
        MockHttpSession staff = api.staffLogin(staffEmail);
        api.call(staff, GET, "/api/v1/barbershops/{slug}/dashboard", null, tenant.slug())
                .andExpect(status().isForbidden());
        api.call(staff, PUT, "/api/v1/barbershops/{slug}", "{}", tenant.slug())
                .andExpect(status().isForbidden());
        api.call(staff, POST, "/api/v1/barbershops/{slug}/customers",
                        "{\"name\":\"Walk In\",\"phone\":\"555-0199\"}", tenant.slug())
                .andExpect(status().isCreated());
        api.call(staff, GET, "/api/v1/barbershops/{slug}/customers?q=walk", null, tenant.slug())
                .andExpect(jsonPath("$.length()").value(1));

        api.call(tenant.owner(), PATCH, "/api/v1/barbershops/{slug}/users/{id}/status",
                        "{\"active\":false}", tenant.slug(), staffId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        api.call(staff, GET, "/api/v1/barbershops/{slug}/customers", null, tenant.slug())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_REVOKED"));
        api.call(tenant.owner(), PATCH, "/api/v1/barbershops/{slug}/users/{id}/status",
                        "{\"active\":false}", tenant.slug(), ownerId(tenant))
                .andExpect(status().isUnprocessableContent());

        api.call(tenant.owner(), GET, "/api/v1/barbershops/{slug}/dashboard", null, tenant.slug())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.today.appointments").value(0))
                .andExpect(jsonPath("$.trend.length()").value(14))
                .andExpect(jsonPath("$.barbersToday[0].name").value("Barber One"));
    }

    private String createStaffAppointment(ApiTestClient.Tenant tenant, String serviceId, String barberId,
                                          LocalDateTime startsAt) throws Exception {
        return api.json(api.call(tenant.owner(), POST, "/api/v1/barbershops/{slug}/appointments", """
                {"serviceId":"%s","barberId":"%s","customerName":"Walk In","startsAt":"%s"}
                """.formatted(serviceId, barberId, startsAt), tenant.slug())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("STAFF"))).get("id").asString();
    }

    private String ownerId(ApiTestClient.Tenant tenant) throws Exception {
        String id = api.json(api.call(tenant.owner(), GET, "/api/auth/me", null)).get("id").asString();
        assertEquals(36, id.length());
        return id;
    }
}
