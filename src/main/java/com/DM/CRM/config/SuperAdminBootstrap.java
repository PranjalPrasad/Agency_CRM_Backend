package com.DM.CRM.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first Super Admin from SUPERADMIN_EMAIL and SUPERADMIN_PASSWORD, only while there is none. */
@Component
public class SuperAdminBootstrap implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final Environment env;

    public SuperAdminBootstrap(JdbcTemplate jdbc, PasswordEncoder encoder, Environment env) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.env = env;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = env.getProperty("SUPERADMIN_EMAIL");
        String password = env.getProperty("SUPERADMIN_PASSWORD");
        if (email == null || password == null
                || jdbc.queryForObject("select count(*) from users where role = 'SUPER_ADMIN'", Integer.class) > 0) {
            return;
        }
        if (password.length() < 12) {
            throw new IllegalStateException("SUPERADMIN_PASSWORD needs at least 12 characters");
        }
        jdbc.update("insert into users (agency_id, email, password_hash, full_name, role, status, created_at, updated_at) "
                        + "select id, ?, ?, 'Super Admin', 'SUPER_ADMIN', 'ACTIVE', utc_timestamp(6), utc_timestamp(6) "
                        + "from agencies where platform_owner = 1 limit 1",
                email.trim().toLowerCase(), encoder.encode(password));
    }
}