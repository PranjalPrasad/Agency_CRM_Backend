package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.LoginAttemptRequest;
import com.DM.CRM.dto.responseDto.LoginAttemptResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.LoginAttempt;
import com.DM.CRM.enums.Role;
import com.DM.CRM.repository.LoginAttemptRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.LoginAttemptService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class LoginAttemptServiceImpl implements LoginAttemptService {

    private final LoginAttemptRepository loginAttemptRepository;
    private final CurrentUserService currentUserService;

    public LoginAttemptServiceImpl(LoginAttemptRepository loginAttemptRepository, CurrentUserService currentUserService) {
        this.loginAttemptRepository = loginAttemptRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    public void record(LoginAttemptRequest request) {
        // no access check here: this runs during login, before anyone is signed in
        LoginAttempt attempt = new LoginAttempt();
        attempt.setEmail(request.email());
        attempt.setUserId(request.userId());
        attempt.setSuccess(request.success());
        attempt.setFailureReason(request.failureReason());
        attempt.setIpAddress(request.ipAddress());
        attempt.setUserAgent(request.userAgent());
        attempt.setAgencyId(com.DM.CRM.tenant.TenantContext.agencyIdOrNull());
        loginAttemptRepository.save(attempt);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LoginAttemptResponse> list(String email, int page, int size) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Long agencyId = com.DM.CRM.tenant.TenantContext.requireAgencyId();
        Page<LoginAttempt> result = (email == null || email.isBlank())
                ? loginAttemptRepository.findByAgencyId(agencyId, pageable)
                : loginAttemptRepository.findByAgencyIdAndEmailIgnoreCase(agencyId, email.trim(), pageable);
        List<LoginAttemptResponse> content = result.getContent().stream().map(this::toResponse).toList();
        return PageResponse.of(content, result);
    }

    private LoginAttemptResponse toResponse(LoginAttempt attempt) {
        return new LoginAttemptResponse(
                attempt.getId(),
                attempt.getEmail(),
                attempt.getUserId(),
                attempt.isSuccess(),
                attempt.getFailureReason(),
                attempt.getIpAddress(),
                attempt.getUserAgent(),
                attempt.getCreatedAt());
    }
}