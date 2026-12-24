package com.DM.CRM.config;

import com.DM.CRM.repository.AgencyRepository;
import com.DM.CRM.service.AgencyService;
import com.DM.CRM.tenant.AgencyResolver;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.JsonAccessDeniedHandler;
import com.DM.CRM.security.JsonAuthenticationEntryPoint;
import com.DM.CRM.security.JwtAuthFilter;
import com.DM.CRM.security.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Open: login, forgot/reset password, webhooks, OAuth callbacks, health. Everything else needs a valid token.
 * @PreAuthorize on controllers does the role check (method security is switched on here).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final JsonAuthenticationEntryPoint authenticationEntryPoint;
    private final JsonAccessDeniedHandler accessDeniedHandler;
    private final AgencyRepository agencyRepository;
    private final AgencyService agencyService;
    private final AgencyResolver agencyResolver;

    public SecurityConfig(JwtService jwtService,
                          UserRepository userRepository,
                          AgencyRepository agencyRepository,
                          AgencyService agencyService,
                          AgencyResolver agencyResolver,
                          JsonAuthenticationEntryPoint authenticationEntryPoint,
                          JsonAccessDeniedHandler accessDeniedHandler) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.agencyRepository = agencyRepository;
        this.agencyService = agencyService;
        this.agencyResolver = agencyResolver;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Login is done by AuthService, not by Spring's form login. This empty bean only stops Spring Boot
     * from creating its default user with a random password at startup.
     */
    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Not used. Login is handled by AuthService.");
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/auth/login", "/api/auth/mfa", "/api/auth/mfa/resend", "/api/auth/mfa/verify", "/api/auth/refresh",
                                "/api/auth/forgot-password", "/api/auth/reset-password",
                                "/api/agencies/signup", "/api/auth/verify-email", "/api/auth/resend-verification", "/api/auth/invite-info", "/api/auth/accept-invite").permitAll()
                        .requestMatchers("/api/webhooks/**").permitAll()
                        .requestMatchers("/api/public/**").permitAll()
                        .requestMatchers("/public/media/**").permitAll()
                        .requestMatchers("/api/integrations/meta/oauth/callback",
                                "/api/integrations/google/oauth/callback").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthFilter(jwtService, userRepository, agencyRepository, agencyService, agencyResolver), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}