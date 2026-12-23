package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.UserClientAccessRequest;
import com.DM.CRM.dto.requestDto.UserRequest;
import com.DM.CRM.dto.requestDto.UserStatusRequest;
import com.DM.CRM.dto.responseDto.InviteResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.UserClientAccessResponse;
import com.DM.CRM.dto.responseDto.UserResponse;
import com.DM.CRM.entity.User;
import com.DM.CRM.entity.UserClientAccess;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.UserMapper;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.RefreshTokenRepository;
import com.DM.CRM.repository.UserClientAccessRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AccountEmailService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.UserService;
import com.DM.CRM.util.HashUtil;
import com.DM.CRM.util.PasswordPolicy;
import com.DM.CRM.util.TokenGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Users: list, get, create (with password, or as an invite), update, assign clients,
 * change status (Active / Disabled) and send the invite email.
 */
@Service
@Transactional
public class UserServiceImpl implements UserService {

    private static final Duration INVITE_LIFETIME = Duration.ofHours(72);

    private final UserRepository userRepository;
    private final UserClientAccessRepository accessRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final CurrentUserService currentUserService;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final AuditService auditService;
    private final ClientRepository clientRepository;
    private final AccountEmailService accountEmailService;
    private final com.DM.CRM.tenant.AgencyResolver agencyResolver;

    public UserServiceImpl(UserRepository userRepository,
                           UserClientAccessRepository accessRepository,
                           RefreshTokenRepository refreshTokenRepository,
                           CurrentUserService currentUserService,
                           PasswordEncoder passwordEncoder,
                           UserMapper userMapper,
                           AuditService auditService,
                           ClientRepository clientRepository,
                           AccountEmailService accountEmailService,
                           com.DM.CRM.tenant.AgencyResolver agencyResolver) {
        this.userRepository = userRepository;
        this.accessRepository = accessRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.currentUserService = currentUserService;
        this.passwordEncoder = passwordEncoder;
        this.userMapper = userMapper;
        this.auditService = auditService;
        this.clientRepository = clientRepository;
        this.accountEmailService = accountEmailService;
        this.agencyResolver = agencyResolver;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(String q, Role role, EntityStatus status, int page, int size) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN, Role.EXECUTIVE);

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("fullName").ascending());
        String search = (q == null || q.isBlank()) ? null : q.trim();
        Page<User> result = userRepository.search(search, role, status, pageable);
        return PageResponse.of(userMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN, Role.EXECUTIVE);

        return userMapper.toResponse(findUser(id));
    }

    @Override
    public UserResponse create(UserRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        String email = normalizeEmail(request.email());
        if (agencyResolver.emailExists(email)) { // an email belongs to one agency only, so check all agencies
            throw new ConflictException("A user with this email already exists");
        }
        boolean invite = request.password() == null || request.password().isBlank();
        if (!invite) {
            PasswordPolicy.validate(request.password());
        }
        if (request.role().isClientRole() && request.clientId() == null) {
            throw new ValidationException("Client users must be linked to one client");
        }
        if (request.role().isClientRole() && !clientRepository.existsById(request.clientId())) {
            throw new ValidationException("Client not found");
        }

        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPhone(blankToNull(request.phone()));
        user.setRole(request.role());
        user.setClientId(request.role().isClientRole() ? request.clientId() : null);
        if (invite) {
            // nobody knows this password: the person sets a real one from the invite link
            user.setStatus(EntityStatus.INVITED);
            user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        } else {
            user.setStatus(EntityStatus.ACTIVE);
            user.setPasswordHash(passwordEncoder.encode(request.password()));
            user.setPasswordChangedAt(Instant.now());
        }
        String rawToken = null;
        if (invite) {
            rawToken = TokenGenerator.newToken();
            user.setInviteTokenHash(HashUtil.sha256Hex(rawToken));
            user.setInviteExpiresAt(Instant.now().plus(INVITE_LIFETIME));
        }
        User saved = userRepository.save(user);

        if (invite) {
            accountEmailService.sendInvite(saved, rawToken);
        }
        auditService.record(AuditCategory.USER_ACCESS, null, saved.getId(),
                (invite ? "Invited user " : "Created user ") + email + " as " + saved.getRole().getLabel());
        return userMapper.toResponse(saved);
    }

    @Override
    public UserResponse update(Long id, UserRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        User user = findUser(id);
        Role newRole = request.role();
        if (user.getRole() == Role.AGENCY_ADMIN && newRole != Role.AGENCY_ADMIN
                && user.getStatus() == EntityStatus.ACTIVE
                && userRepository.countByRoleAndStatus(Role.AGENCY_ADMIN, EntityStatus.ACTIVE) < 2) {
            throw new ValidationException("Keep at least one active agency owner");
        }
        if (newRole.isClientRole() && request.clientId() == null) {
            throw new ValidationException("Client users must be linked to one client");
        }
        if (newRole.isClientRole() && !clientRepository.existsById(request.clientId())) {
            throw new ValidationException("Client not found");
        }

        user.setFullName(request.fullName().trim());
        user.setPhone(blankToNull(request.phone()));
        user.setRole(newRole);
        if (newRole.isClientRole()) {
            user.setClientId(request.clientId());
            // a client user uses users.client_id, so staff assignments no longer apply
            accessRepository.deleteAll(accessRepository.findByUserId(user.getId()));
        } else {
            user.setClientId(null);
        }
        if (newRole == Role.AGENCY_ADMIN) {
            accessRepository.deleteAll(accessRepository.findByUserId(user.getId()));
        }
        User saved = userRepository.save(user);

        auditService.record(AuditCategory.USER_ACCESS, null, saved.getId(),
                "Updated user " + saved.getEmail() + ", role " + saved.getRole().getLabel());
        return userMapper.toResponse(saved);
    }

    @Override
    public UserClientAccessResponse assignClients(Long id, UserClientAccessRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        User user = findUser(id);
        if (user.getRole() == Role.AGENCY_ADMIN || user.getRole().isClientRole()) {
            throw new ValidationException("Client assignment is only for Manager, Ads manager, Designer and Accountant");
        }
        for (Long clientId : request.clientIds()) {
            if (clientId != null && !clientRepository.existsById(clientId)) {
                throw new ValidationException("Client " + clientId + " not found");
            }
        }

        Set<Long> wanted = new LinkedHashSet<>();
        for (Long clientId : request.clientIds()) {
            if (clientId != null && clientId > 0) {
                wanted.add(clientId);
            }
        }
        List<UserClientAccess> existing = accessRepository.findByUserId(user.getId());
        Set<Long> existingIds = new LinkedHashSet<>();
        for (UserClientAccess row : existing) {
            existingIds.add(row.getClientId());
        }

        // delete only what was removed and insert only what is new (no clash on the unique key)
        List<UserClientAccess> toRemove = existing.stream().filter(row -> !wanted.contains(row.getClientId())).toList();
        accessRepository.deleteAll(toRemove);
        for (Long clientId : wanted) {
            if (!existingIds.contains(clientId)) {
                accessRepository.save(new UserClientAccess(user.getId(), clientId));
            }
        }

        auditService.record(AuditCategory.USER_ACCESS, null, user.getId(),
                "Changed client access of " + user.getEmail() + " to " + wanted.size() + " client(s)");
        return new UserClientAccessResponse(user.getId(), List.copyOf(new TreeSet<>(wanted)));
    }

    @Override
    public UserResponse changeStatus(Long id, UserStatusRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        User user = findUser(id);
        EntityStatus target = request.status();
        if (target != EntityStatus.ACTIVE && target != EntityStatus.DISABLED) {
            throw new ValidationException("Status can only be set to Active or Disabled");
        }
        if (target == EntityStatus.DISABLED && user.getId().equals(currentUserService.getUserId())) {
            throw new ValidationException("You cannot disable your own account");
        }
        if (target == EntityStatus.ACTIVE && user.getStatus() == EntityStatus.INVITED) {
            throw new ValidationException("An invited user becomes active after setting a password from the invite link");
        }
        if (target == EntityStatus.DISABLED && user.getRole() == Role.AGENCY_ADMIN
                && user.getStatus() == EntityStatus.ACTIVE
                && userRepository.countByRoleAndStatus(Role.AGENCY_ADMIN, EntityStatus.ACTIVE) < 2) {
            throw new ValidationException("Keep at least one active agency owner");
        }

        EntityStatus before = user.getStatus();
        user.setStatus(target);
        if (target == EntityStatus.ACTIVE) {
            user.setFailedLoginCount(0);
            user.setLockedUntil(null);
        }
        User saved = userRepository.save(user);
        if (target == EntityStatus.DISABLED) {
            refreshTokenRepository.revokeAllForUser(saved.getId());
        }

        String reason = blankToNull(request.reason());
        auditService.record(AuditCategory.USER_ACCESS, null, saved.getId(),
                "Status of " + saved.getEmail() + " changed from " + before.getLabel() + " to " + target.getLabel()
                        + (reason == null ? "" : ". Reason: " + reason));
        return userMapper.toResponse(saved);
    }

    @Override
    public InviteResponse invite(Long id) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        User user = findUser(id);
        if (user.getStatus() != EntityStatus.INVITED) {
            throw new ConflictException("This user has already joined. Ask them to use Forgot password instead.");
        }
        String rawToken = TokenGenerator.newToken();
        Instant expiresAt = Instant.now().plus(INVITE_LIFETIME);
        user.setInviteTokenHash(HashUtil.sha256Hex(rawToken));
        user.setInviteExpiresAt(expiresAt);
        userRepository.save(user);

        boolean sent = accountEmailService.sendInvite(user, rawToken);
        auditService.record(AuditCategory.USER_ACCESS, null, user.getId(),
                "Invite email " + (sent ? "sent" : "failed") + " for " + user.getEmail());
        return new InviteResponse(user.getId(), user.getEmail(), expiresAt, sent);
    }

    private User findUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}