package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.entity.Agency;
import com.DM.CRM.repository.AgencyRepository;
import com.DM.CRM.repository.AgencyLogoRepository;
import java.util.Map;
import com.DM.CRM.config.SecurityProperties;
import com.DM.CRM.dto.requestDto.*;
import com.DM.CRM.dto.responseDto.LoginResponse;
import com.DM.CRM.dto.responseDto.MfaSecretResponse;
import com.DM.CRM.dto.responseDto.RefreshTokenResponse;
import com.DM.CRM.dto.responseDto.UserResponse;
import com.DM.CRM.entity.MfaSecret;
import com.DM.CRM.entity.RefreshToken;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.UnauthorizedException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.UserMapper;
import com.DM.CRM.repository.MfaSecretRepository;
import com.DM.CRM.repository.RefreshTokenRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.security.JwtPayload;
import com.DM.CRM.security.JwtService;
import com.DM.CRM.security.TokenCryptoService;
import com.DM.CRM.security.TotpService;
import com.DM.CRM.service.AccountEmailService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.AuthService;
import com.DM.CRM.service.LoginAttemptService;
import com.DM.CRM.util.HashUtil;
import com.DM.CRM.util.PasswordPolicy;
import com.DM.CRM.util.TokenGenerator;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Login, two-step login (TOTP), refresh tokens, lock after failed attempts.
 * Login, MFA verify and refresh use noRollbackFor so that failed-attempt counters and the
 * login_attempts rows are saved even though the method ends with an exception.
 * Security events (account locked, two-step login turned on) are written to the audit log.
 */
@Service
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final String BAD_CREDENTIALS = "Invalid email or password";
    private static final String BAD_TOKEN = "Invalid or expired token";
    private static final String BAD_LINK = "This link is invalid or has expired. Ask for a new one.";
    private static final Duration RESET_LIFETIME = Duration.ofMinutes(60);
    private static final Duration INVITE_LIFETIME = Duration.ofHours(72);

    private final UserRepository userRepository;
    private final MfaSecretRepository mfaSecretRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginAttemptService loginAttemptService;
    private final JwtService jwtService;
    private final TotpService totpService;
    private final TokenCryptoService tokenCryptoService;
    private final CurrentUserService currentUserService;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final SecurityProperties properties;
    private final AuditService auditService;
    private final AccountEmailService accountEmailService;

    private final AgencyRepository agencyRepository;
    private final AgencyLogoRepository agencyLogoRepository;

    private final SecureRandom secureRandom = new SecureRandom();
    /** Compared against when the email is unknown, so unknown and known emails take the same time. */
    private final String dummyHash;

    public AuthServiceImpl(UserRepository userRepository,
                           MfaSecretRepository mfaSecretRepository,
                           RefreshTokenRepository refreshTokenRepository,
                           LoginAttemptService loginAttemptService,
                           JwtService jwtService,
                           TotpService totpService,
                           TokenCryptoService tokenCryptoService,
                           CurrentUserService currentUserService,
                           PasswordEncoder passwordEncoder,
                           UserMapper userMapper,
                           SecurityProperties properties,
                           AuditService auditService,
                           AccountEmailService accountEmailService,
                           AgencyRepository agencyRepository,
                           AgencyLogoRepository agencyLogoRepository) {
        this.agencyRepository = agencyRepository;
        this.agencyLogoRepository = agencyLogoRepository;
        this.userRepository = userRepository;
        this.mfaSecretRepository = mfaSecretRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.loginAttemptService = loginAttemptService;
        this.jwtService = jwtService;
        this.totpService = totpService;
        this.tokenCryptoService = tokenCryptoService;
        this.currentUserService = currentUserService;
        this.passwordEncoder = passwordEncoder;
        this.userMapper = userMapper;
        this.properties = properties;
        this.auditService = auditService;
        this.accountEmailService = accountEmailService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional(noRollbackFor = AppException.class)
    public LoginResponse login(LoginRequest request, String ipAddress, String userAgent) {
        String email = request.email().trim().toLowerCase();
        Optional<User> found = userRepository.findByEmailIgnoreCase(email);
        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyHash);
            recordAttempt(email, null, false, "UNKNOWN_USER", ipAddress, userAgent);
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }

        User user = found.get();
        Instant now = Instant.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            recordAttempt(email, user.getId(), false, "LOCKED", ipAddress, userAgent);
            throw lockedException(user.getLockedUntil(), now);
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            boolean lockedNow = registerFailure(user, now);
            recordAttempt(email, user.getId(), false, "BAD_PASSWORD", ipAddress, userAgent);
            if (lockedNow) {
                throw lockedException(user.getLockedUntil(), now);
            }
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }

        if (user.getStatus() != EntityStatus.ACTIVE) {
            recordAttempt(email, user.getId(), false, "NOT_ACTIVE", ipAddress, userAgent);
            throw new AppException("ACCOUNT_INACTIVE",
                    "This account is not active. Please contact your agency owner.", HttpStatus.FORBIDDEN);
        }

        user.setFailedLoginCount(0);
        user.setLockedUntil(null);

        if (user.isMfaEnabled()) {
            userRepository.save(user);
            recordAttempt(email, user.getId(), false, "MFA_PENDING", ipAddress, userAgent);
            return new LoginResponse(true, jwtService.generateMfaToken(user.getId(), user.getAgencyId()), null, null, 0, null, null, null);
        }
        return completeLogin(user, ipAddress, userAgent);
    }

    @Override
    @Transactional(noRollbackFor = AppException.class)
    public LoginResponse verifyMfa(MfaVerifyRequest request, String ipAddress, String userAgent) {
        JwtPayload payload = jwtService.parseMfaToken(request.mfaToken());
        User user = userRepository.findById(payload.userId()).orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        if (user.getStatus() != EntityStatus.ACTIVE || !user.isMfaEnabled()) {
            throw new UnauthorizedException(BAD_TOKEN);
        }

        Instant now = Instant.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            recordAttempt(user.getEmail(), user.getId(), false, "LOCKED", ipAddress, userAgent);
            throw lockedException(user.getLockedUntil(), now);
        }

        MfaSecret mfaSecret = mfaSecretRepository.findByUserId(user.getId())
                .filter(MfaSecret::isVerified)
                .orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        String secret = tokenCryptoService.decrypt(mfaSecret.getSecretEncrypted());

        if (!totpService.verify(secret, request.code())) {
            boolean lockedNow = registerFailure(user, now);
            recordAttempt(user.getEmail(), user.getId(), false, "BAD_MFA_CODE", ipAddress, userAgent);
            if (lockedNow) {
                throw lockedException(user.getLockedUntil(), now);
            }
            throw new UnauthorizedException("Invalid authentication code");
        }

        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        return completeLogin(user, ipAddress, userAgent);
    }

    @Override
    @Transactional(noRollbackFor = AppException.class)
    public RefreshTokenResponse refresh(RefreshTokenRequest request, String ipAddress, String userAgent) {
        RefreshToken token = refreshTokenRepository.findByTokenHash(HashUtil.sha256Hex(request.refreshToken()))
                .orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        Instant now = Instant.now();
        if (token.isRevoked() || token.getExpiresAt().isBefore(now) || token.getAbsoluteExpiresAt().isBefore(now)) {
            throw new UnauthorizedException(BAD_TOKEN);
        }
        User user = userRepository.findById(token.getUserId()).orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        if (user.getStatus() != EntityStatus.ACTIVE) {
            throw new UnauthorizedException(BAD_TOKEN);
        }

        // rotation: the old token is used up, a new one is issued with the same hard limit
        token.setRevoked(true);
        refreshTokenRepository.save(token);
        return issueTokens(user, token.getAbsoluteExpiresAt(), ipAddress, userAgent);
    }

    @Override
    public void logout(RefreshTokenRequest request) {
        Long userId = currentUserService.getUserId();

        refreshTokenRepository.findByTokenHash(HashUtil.sha256Hex(request.refreshToken()))
                .filter(token -> token.getUserId().equals(userId))
                .ifPresent(token -> {
                    token.setRevoked(true);
                    refreshTokenRepository.save(token);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse me() {
        Long userId = currentUserService.getUserId();

        User user = userRepository.findById(userId).orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        return userMapper.toResponse(user);
    }

    @Override
    public MfaSecretResponse setupMfa() {
        Long userId = currentUserService.getUserId();

        User user = userRepository.findById(userId).orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        if (user.isMfaEnabled()) {
            throw new ConflictException("Two-step login is already on");
        }

        String secret = totpService.generateSecret();
        MfaSecret row = mfaSecretRepository.findByUserId(userId).orElseGet(MfaSecret::new);
        row.setUserId(userId);
        row.setSecretEncrypted(tokenCryptoService.encrypt(secret));
        row.setVerified(false);
        row.setVerifiedAt(null);
        mfaSecretRepository.save(row);

        return new MfaSecretResponse(secret,
                totpService.otpAuthUri(user.getEmail(), secret),
                totpService.qrCodeDataUri(user.getEmail(), secret),
                false);
    }

    @Override
    public MfaSecretResponse enableMfa(MfaSecretRequest request) {
        Long userId = currentUserService.getUserId();

        User user = userRepository.findById(userId).orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        if (user.isMfaEnabled()) {
            throw new ConflictException("Two-step login is already on");
        }
        MfaSecret row = mfaSecretRepository.findByUserId(userId)
                .orElseThrow(() -> new ValidationException("Start the two-step login setup first"));
        String secret = tokenCryptoService.decrypt(row.getSecretEncrypted());
        if (!totpService.verify(secret, request.code())) {
            throw new ValidationException("Invalid authentication code");
        }

        row.setVerified(true);
        row.setVerifiedAt(Instant.now());
        mfaSecretRepository.save(row);
        user.setMfaEnabled(true);
        userRepository.save(user);

        auditService.record(AuditCategory.SECURITY, null, userId, "Two-step login turned on for " + user.getEmail());
        return new MfaSecretResponse(null, null, null, true);
    }

    @Override
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = request.email().trim().toLowerCase();
        Optional<User> found = userRepository.findByEmailIgnoreCase(email);
        if (found.isEmpty()) {
            return;
        }
        User user = found.get();
        String rawToken = TokenGenerator.newToken();
        Instant now = Instant.now();
        if (user.getStatus() == EntityStatus.ACTIVE) {
            user.setResetTokenHash(HashUtil.sha256Hex(rawToken));
            user.setResetExpiresAt(now.plus(RESET_LIFETIME));
            userRepository.save(user);
            accountEmailService.sendPasswordReset(user, rawToken);
        } else if (user.getStatus() == EntityStatus.INVITED) {
            // an invited person who lost the first email gets a fresh invite link
            user.setInviteTokenHash(HashUtil.sha256Hex(rawToken));
            user.setInviteExpiresAt(now.plus(INVITE_LIFETIME));
            userRepository.save(user);
            accountEmailService.sendInvite(user, rawToken);
        }
        // DISABLED or INACTIVE accounts get nothing, and the answer looks the same
    }

    @Override
    public void resetPassword(ResetPasswordRequest request) {
        String hash = HashUtil.sha256Hex(request.token().trim());
        boolean fromInvite = false;
        Optional<User> found = userRepository.findByResetTokenHash(hash);
        if (found.isEmpty()) {
            found = userRepository.findByInviteTokenHash(hash);
            fromInvite = true;
        }
        User user = found.orElseThrow(() -> new ValidationException(BAD_LINK));
        Instant expiry = fromInvite ? user.getInviteExpiresAt() : user.getResetExpiresAt();
        Instant now = Instant.now();
        if (expiry == null || expiry.isBefore(now)) {
            throw new ValidationException(BAD_LINK);
        }
        if (user.getStatus() != EntityStatus.ACTIVE && user.getStatus() != EntityStatus.INVITED) {
            throw new ValidationException(BAD_LINK);
        }
        PasswordPolicy.validate(request.password());

        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setPasswordChangedAt(now);
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.setResetTokenHash(null);
        user.setResetExpiresAt(null);
        user.setInviteTokenHash(null);
        user.setInviteExpiresAt(null);
        if (user.getStatus() == EntityStatus.INVITED) {
            user.setStatus(EntityStatus.ACTIVE);
        }
        userRepository.save(user);
        // anyone signed in with the old password is signed out
        refreshTokenRepository.revokeAllForUser(user.getId());

        auditService.record(AuditCategory.SECURITY, null, user.getId(),
                (fromInvite ? "Invite accepted and password set for " : "Password reset for ") + user.getEmail());
    }

    // ---------- helpers ----------

    private LoginResponse completeLogin(User user, String ipAddress, String userAgent) {
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);
        RefreshTokenResponse tokens = issueTokens(user, null, ipAddress, userAgent);
        recordAttempt(user.getEmail(), user.getId(), true, null, ipAddress, userAgent);
        Agency agency = agencyRepository.findById(user.getAgencyId())
                .orElseThrow(() -> new UnauthorizedException(BAD_TOKEN));
        String logoPath = agencyLogoRepository.count() > 0 ? "/api/agency/logo" : null;
        return new LoginResponse(false, null, tokens.accessToken(), tokens.refreshToken(), tokens.expiresInSeconds(),
                new LoginResponse.LoginUser(user.getId(), user.getFullName(), user.getEmail(), user.getRole(),
                        user.getClientId()),
                new LoginResponse.LoginAgency(agency.getId(), agency.getName(), String.valueOf(agency.getStatus()),
                        agency.getDefaultCurrency(), agency.getTimezone(), agency.getCountry(), logoPath),
                Map.of());
    }

    /** absoluteExpiry is null for a fresh login; a refresh passes the old token's hard limit. */
    private RefreshTokenResponse issueTokens(User user, Instant absoluteExpiry, String ipAddress, String userAgent) {
        Instant now = Instant.now();
        Instant absolute = absoluteExpiry != null
                ? absoluteExpiry
                : now.plus(Duration.ofDays(properties.refreshTokenDays()));
        Instant idle = now.plus(Duration.ofMinutes(properties.idleTimeoutMinutes()));
        Instant expires = idle.isBefore(absolute) ? idle : absolute;

        byte[] random = new byte[48];
        secureRandom.nextBytes(random);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(random);

        RefreshToken row = new RefreshToken();
        row.setUserId(user.getId());
        row.setTokenHash(HashUtil.sha256Hex(rawToken));
        row.setExpiresAt(expires);
        row.setAbsoluteExpiresAt(absolute);
        row.setRevoked(false);
        row.setIpAddress(abbreviate(ipAddress, 45));
        row.setUserAgent(abbreviate(userAgent, 255));
        refreshTokenRepository.save(row);

        String accessToken = jwtService.generateAccessToken(user.getId(), user.getRole(), user.getClientId(), user.getAgencyId());
        return new RefreshTokenResponse(accessToken, rawToken, "Bearer", jwtService.getAccessTokenSeconds());
    }

    /** Counts a failed try. Returns true when this try locked the account. */
    private boolean registerFailure(User user, Instant now) {
        int count = user.getFailedLoginCount() + 1;
        if (count >= properties.maxFailedLogins()) {
            user.setLockedUntil(now.plus(Duration.ofMinutes(properties.lockMinutes())));
            user.setFailedLoginCount(0);
            userRepository.save(user);
            auditService.record(AuditCategory.SECURITY, null, user.getId(),
                    "Account locked after " + properties.maxFailedLogins() + " failed sign-ins: " + user.getEmail());
            return true;
        }
        user.setFailedLoginCount(count);
        userRepository.save(user);
        return false;
    }

    private AppException lockedException(Instant lockedUntil, Instant now) {
        long minutes = Math.max(1, Duration.between(now, lockedUntil).toMinutes() + 1);
        return new AppException("ACCOUNT_LOCKED",
                "Too many failed attempts. Try again in " + minutes + " minute(s).", HttpStatus.LOCKED);
    }

    private void recordAttempt(String email, Long userId, boolean success, String reason, String ipAddress, String userAgent) {
        loginAttemptService.record(new LoginAttemptRequest(email, userId, success, reason,
                abbreviate(ipAddress, 45), abbreviate(userAgent, 255)));
    }

    private static String abbreviate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}