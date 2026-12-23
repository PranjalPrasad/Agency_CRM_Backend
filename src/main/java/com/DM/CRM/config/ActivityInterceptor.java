package com.DM.CRM.config;

import com.DM.CRM.repository.ActivityRepository;
import com.DM.CRM.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Records every successful write and export by a signed-in user. Request bodies are never stored. */
@Configuration
public class ActivityInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private static final Logger log = LoggerFactory.getLogger(ActivityInterceptor.class);

    private final ActivityRepository repository;

    public ActivityInterceptor(ActivityRepository repository) {
        this.repository = repository;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/auth/login", "/api/auth/mfa/**",
                "/api/auth/refresh");
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        String method = request.getMethod();
        String path = request.getRequestURI();
        boolean write = !method.equals("GET") && !method.equals("HEAD") && !method.equals("OPTIONS");
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (ex != null || response.getStatus() >= 400 || !(write || path.contains("export"))
                || auth == null || !(auth.getPrincipal() instanceof AuthUser user)) {
            return;
        }
        try {
            repository.save(user.getUserId(), method, path, request.getRemoteAddr(), request.getHeader("User-Agent"));
        } catch (RuntimeException e) {
            log.warn("Activity not recorded for {} {}", method, path, e);
        }
    }
}