package br.com.bartzeit;

import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Small session-aware helper around MockMvc for the API integration tests. */
final class ApiTestClient {
    static final String PASSWORD = "Example-Password-58!";

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;

    ApiTestClient(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    ResultActions call(MockHttpSession session, HttpMethod method, String path, String json, Object... vars)
            throws Exception {
        var builder = request(method, path, vars).session(session);
        if (method != HttpMethod.GET) {
            builder.header("X-CSRF-TOKEN", csrf(session));
        }
        if (json != null) {
            builder.contentType("application/json").content(json);
        }
        return mockMvc.perform(builder);
    }

    JsonNode json(ResultActions actions) throws Exception {
        return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    MockHttpSession newSession() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    String csrf(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asString();
    }

    Tenant registerTenant() throws Exception {
        String slug = "shop-" + UUID.randomUUID().toString().substring(0, 8);
        String email = "owner-" + UUID.randomUUID() + "@example.test";
        call(newSession(), HttpMethod.POST, "/api/auth/onboarding", """
                {"name":"Example Shop","slug":"%s","city":"Test City","address":"10 Example Street",
                 "ownerName":"Example Owner","email":"%s","password":"%s"}
                """.formatted(slug, email, PASSWORD)).andExpect(status().isCreated());
        return new Tenant(slug, email, staffLogin(email));
    }

    MockHttpSession staffLogin(String email) throws Exception {
        return login("/api/auth/login", email);
    }

    MockHttpSession customerLogin(String email) throws Exception {
        return login("/api/customer/auth/login", email);
    }

    private MockHttpSession login(String path, String email) throws Exception {
        MockHttpSession session = newSession();
        MvcResult result = call(session, HttpMethod.POST, path, """
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD)).andExpect(status().isOk()).andReturn();
        MockHttpSession loggedIn = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(loggedIn);
        return loggedIn;
    }

    Customer registerCustomer() throws Exception {
        String email = "customer-" + UUID.randomUUID() + "@example.test";
        MockHttpSession session = newSession();
        MvcResult result = call(session, HttpMethod.POST, "/api/customer/auth/register", """
                {"name":"Example Customer","email":"%s","phone":"555-0101","password":"%s"}
                """.formatted(email, PASSWORD)).andExpect(status().isCreated()).andReturn();
        return new Customer(email, (MockHttpSession) result.getRequest().getSession(false));
    }

    String createService(Tenant tenant, int durationMinutes, String price) throws Exception {
        return json(call(tenant.owner(), HttpMethod.POST, "/api/v1/barbershops/{slug}/services", """
                {"name":"Example Cut","description":"Example service","durationMinutes":%d,"price":%s}
                """.formatted(durationMinutes, price), tenant.slug()).andExpect(status().isCreated()))
                .get("id").asString();
    }

    String createBarber(Tenant tenant, String name) throws Exception {
        return json(call(tenant.owner(), HttpMethod.POST, "/api/v1/barbershops/{slug}/barbers",
                "{\"name\":\"%s\"}".formatted(name), tenant.slug()).andExpect(status().isCreated()))
                .get("id").asString();
    }

    record Tenant(String slug, String ownerEmail, MockHttpSession owner) {
    }

    record Customer(String email, MockHttpSession session) {
    }
}
