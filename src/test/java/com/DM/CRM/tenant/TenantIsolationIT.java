package com.DM.CRM.tenant;

import com.DM.CRM.enums.Role;
import com.DM.CRM.security.JwtService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Run only against a throw-away database: -Dit.db=true */
@SpringBootTest
@EnabledIfSystemProperty(named = "it.db", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TenantIsolationIT {

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtService jwtService;

    MockMvc mvc;
    long agencyA, agencyB, userA, userB;

    @BeforeAll
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        agencyA = agency("it-a");
        agencyB = agency("it-b");
        userA = user(agencyA, "a@it.test");
        userB = user(agencyB, "secret-b@it.test");
    }

    @AfterAll
    void cleanUp() {
        jdbc.update("delete from users where id in (?, ?)", userA, userB);
        jdbc.update("delete from agencies where id in (?, ?)", agencyA, agencyB);
    }

    long agency(String slug) {
        jdbc.update("insert into agencies (name, slug, status, created_at, updated_at) "
                + "values (?, ?, 'ACTIVE', now(6), now(6))", slug, slug);
        return jdbc.queryForObject("select id from agencies where slug = ?", Long.class, slug);
    }

    long user(long agencyId, String email) {
        jdbc.update("insert into users (agency_id, email, password_hash, full_name, role, status, created_at, updated_at) "
                + "values (?, ?, 'x', ?, 'AGENCY_ADMIN', 'ACTIVE', now(6), now(6))", agencyId, email, email);
        return jdbc.queryForObject("select id from users where email = ?", Long.class, email);
    }

    String bearerA() {
        return "Bearer " + jwtService.generateAccessToken(userA, Role.AGENCY_ADMIN, null, agencyA);
    }

    @Test
    void agencyACannotReadUserOfAgencyB() throws Exception {
        mvc.perform(get("/api/users/" + userB).header("Authorization", bearerA()))
                .andExpect(status().isNotFound());
    }

    @Test
    void listsAndOptionsHideAgencyB() throws Exception {
        for (String url : new String[]{"/api/users?size=100", "/api/users/options"}) {
            String body = mvc.perform(get(url).header("Authorization", bearerA()))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertFalse(body.contains("secret-b@it.test"), url);
        }
    }
}