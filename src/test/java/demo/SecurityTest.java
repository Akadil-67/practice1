package demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "DEMO_USER1_PASSWORD=DemoUser1!",
    "DEMO_USER2_PASSWORD=DemoUser2!",
    "DEMO_ADMIN_PASSWORD=DemoAdmin!"
})
@AutoConfigureMockMvc
class SecurityTest {
    @Autowired MockMvc mvc;
    @Autowired UserDetailsService users;
    @Autowired PasswordEncoder encoder;

    @Test // SR-1, SR-5
    void registerStoresBcryptAndAlwaysAssignsUser() throws Exception {
        String body = """
            {"username":"student","password":"Student123!","role":"ADMIN"}
            """;
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.username").value("student"))
            .andExpect(jsonPath("$.role").value("USER"))
            .andExpect(jsonPath("$.hash").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.password").doesNotExist());
        String stored = users.loadUserByUsername("student").getPassword();
        assertTrue(stored.startsWith("$2"));
        assertTrue(encoder.matches("Student123!", stored));
        mvc.perform(get("/api/me").with(httpBasic("student", "Student123!")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict());
    }

    @Test // SR-2, SR-5
    void publicSiteAndProtectedApi() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/api/notes")).andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("{\"status\":401,\"error\":\"Unauthorized\"}", true));
        mvc.perform(get("/api/me").with(httpBasic("user1", "wrong")))
            .andExpect(status().isUnauthorized())
            .andExpect(content().json("{\"status\":401,\"error\":\"Unauthorized\"}", true));
    }

    @Test // SR-3, SR-5
    void adminRoleIsRequired() throws Exception {
        mvc.perform(get("/api/admin").with(httpBasic("user1", "DemoUser1!")))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("{\"status\":403,\"error\":\"Forbidden\"}", true));
        mvc.perform(get("/api/admin").with(httpBasic("admin", "DemoAdmin!")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test // SR-4
    void ownerCanReadWhileOtherUserCannot() throws Exception {
        mvc.perform(get("/api/notes/1").with(httpBasic("user1", "DemoUser1!")))
            .andExpect(status().isOk());
        mvc.perform(get("/api/notes/1").with(httpBasic("user2", "DemoUser2!")))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/notes/1").with(httpBasic("admin", "DemoAdmin!")))
            .andExpect(status().isOk());
        mvc.perform(get("/api/notes").with(httpBasic("user2", "DemoUser2!")))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(2))
            .andExpect(jsonPath("$[1]").doesNotExist());
    }

    @Test // SR-4
    void newNoteOwnerComesFromAuthentication() throws Exception {
        String result = mvc.perform(post("/api/notes").with(httpBasic("user1", "DemoUser1!"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"Test note\",\"owner\":\"user2\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.owner").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        Number id = com.jayway.jsonpath.JsonPath.read(result, "$.id");
        mvc.perform(get("/api/notes/{id}", id).with(httpBasic("user1", "DemoUser1!")))
            .andExpect(status().isOk());
        mvc.perform(get("/api/notes/{id}", id).with(httpBasic("user2", "DemoUser2!")))
            .andExpect(status().isForbidden());
    }

    @Test
    void summaryCountsOnlyNotesVisibleToCurrentUser() throws Exception {
        mvc.perform(get("/api/notes/summary")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/notes/summary").with(httpBasic("user2", "DemoUser2!")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.visibleCount").value(1));
    }

    @Test // SR-6
    void invalidRegistrationIsRejected() throws Exception {
        for (String body : new String[]{
                "{\"username\":\"\",\"password\":\"ValidPass123!\"}",
                "{\"username\":\"testuser\",\"password\":\"short\"}",
                "{\"username\":\"bad user\",\"password\":\"ValidPass123!\"}"
        }) {
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
    }

    @Test // SR-7
    void onlyHealthAndInfoAreExposed() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/info")).andExpect(status().isOk());
        mvc.perform(get("/actuator/env").with(httpBasic("admin", "DemoAdmin!")))
            .andExpect(status().isForbidden());
        assertTrue(encoder.matches("DemoAdmin!", users.loadUserByUsername("admin").getPassword()));
    }
}
