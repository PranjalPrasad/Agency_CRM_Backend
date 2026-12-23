package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.NotificationCountResponse;
import com.DM.CRM.dto.responseDto.NotificationResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.Notification;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.mapper.NotificationMapper;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.NotificationRepository;
import com.DM.CRM.repository.UserClientAccessRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.sender.NotificationChannelSender;
import com.DM.CRM.sender.NotificationMessage;
import com.DM.CRM.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Step 7: notifications.
 * Bell-icon methods work only on the signed-in user's own rows, so no client access check is needed
 * (a row that is not yours is simply "not found").
 * The notifyXxx methods are called by other modules inside THEIR transaction (listeners, schedulers),
 * so the notification is saved together with the change that caused it.
 */
@Service
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationServiceImpl.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final int TITLE_MAX = 150;
    private static final int MESSAGE_MAX = 500;
    private static final int LINK_MAX = 255;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final UserClientAccessRepository userClientAccessRepository;
    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;
    private final NotificationMapper notificationMapper;
    private final List<NotificationChannelSender> senders;

    public NotificationServiceImpl(NotificationRepository notificationRepository,
                                   UserRepository userRepository,
                                   UserClientAccessRepository userClientAccessRepository,
                                   ClientRepository clientRepository,
                                   CurrentUserService currentUserService,
                                   NotificationMapper notificationMapper,
                                   List<NotificationChannelSender> senders) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.userClientAccessRepository = userClientAccessRepository;
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
        this.notificationMapper = notificationMapper;
        this.senders = senders;
    }

    // ------------------------------------------------------------------ bell icon

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(boolean unreadOnly, NotificationType type, int page, int size) {
        Long userId = currentUserService.getUserId();

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<Notification> result = notificationRepository.search(userId, unreadOnly, type, pageable);
        return PageResponse.of(notificationMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationCountResponse unreadCount() {
        Long userId = currentUserService.getUserId();

        return new NotificationCountResponse(notificationRepository.countUnread(userId));
    }

    @Override
    public NotificationResponse markRead(Long id) {
        Long userId = currentUserService.getUserId();

        Notification n = notificationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Notification not found"));
        if (!n.isRead()) {
            n.setRead(true);
            n.setReadAt(Instant.now());
            n = notificationRepository.save(n);
        }
        return notificationMapper.toResponse(n);
    }

    @Override
    public NotificationCountResponse markAllRead() {
        Long userId = currentUserService.getUserId();

        int updated = notificationRepository.markAllRead(userId, Instant.now());
        return new NotificationCountResponse(updated);
    }

    @Override
    public NotificationCountResponse sendTest() {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        Long userId = currentUserService.getUserId();
        NotificationRequest request = new NotificationRequest(NotificationType.GENERAL,
                "Test notification", "If you can see this, notifications are working.", null, null);
        notifyUser(userId, null, request);
        return new NotificationCountResponse(notificationRepository.countUnread(userId));
    }

    // ------------------------------------------------------------------ for other modules

    @Override
    public void notifyUser(Long userId, Long clientId, NotificationRequest request) {
        if (userId == null) {
            return;
        }
        dispatch(userId, clientId, request);
    }

    @Override
    public void notifyClient(Long clientId, NotificationRequest request) {
        List<Long> ids = userRepository.findIdsByClientIdAndRoleInAndStatus(clientId,
                List.of(Role.CLIENT_ADMIN, Role.CLIENT_VIEWER), EntityStatus.ACTIVE);
        dispatchAll(new LinkedHashSet<>(ids), clientId, request);
    }

    @Override
    public void notifyAgencyTeam(Long clientId, NotificationRequest request) {
        Set<Long> candidates = new LinkedHashSet<>(
                userRepository.findIdsByRoleAndStatus(Role.AGENCY_ADMIN, EntityStatus.ACTIVE));
        clientRepository.findById(clientId).ifPresent(client -> {
            if (client.getManagerUserId() != null) {
                candidates.add(client.getManagerUserId());
            }
        });
        candidates.addAll(userClientAccessRepository.findUserIdsByClientId(clientId));

        // Only active users get a message (a disabled manager or ex-staff is skipped).
        Set<Long> receivers = new LinkedHashSet<>();
        if (!candidates.isEmpty()) {
            receivers.addAll(userRepository.findIdsByIdInAndStatus(candidates, EntityStatus.ACTIVE));
        }
        dispatchAll(receivers, clientId, request);
    }

    // ------------------------------------------------------------------ helpers

    private void dispatchAll(Set<Long> userIds, Long clientId, NotificationRequest request) {
        for (Long userId : userIds) {
            dispatch(userId, clientId, request);
        }
    }

    /** Builds the message once per receiver and hands it to every channel that is switched on. */
    private void dispatch(Long userId, Long clientId, NotificationRequest request) {
        NotificationMessage message = new NotificationMessage(
                userId,
                clientId,
                request.type(),
                cut(request.title(), TITLE_MAX),
                cut(request.message(), MESSAGE_MAX),
                request.targetId(),
                cut(request.linkUrl(), LINK_MAX));

        for (NotificationChannelSender sender : senders) {
            if (!sender.supports(message.type())) {
                continue;
            }
            if (NotificationChannelSender.IN_APP.equals(sender.channelKey())) {
                // The in-app copy is part of the caller's transaction: if it fails, everything rolls back.
                sender.send(message);
            } else {
                // Email / WhatsApp problems must never undo a price change, approval or payment.
                try {
                    sender.send(message);
                } catch (RuntimeException ex) {
                    LOG.warn("Could not send {} notification to user {} by {}: {}",
                            message.type(), userId, sender.channelKey(), ex.getMessage());
                }
            }
        }
    }

    private String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}