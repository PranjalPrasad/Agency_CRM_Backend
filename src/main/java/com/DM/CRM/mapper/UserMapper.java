package com.DM.CRM.mapper;

import com.DM.CRM.dto.responseDto.UserResponse;
import com.DM.CRM.entity.User;
import com.DM.CRM.entity.UserClientAccess;
import com.DM.CRM.enums.Role;
import com.DM.CRM.repository.UserClientAccessRepository;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Entity to response, written by hand. Keeps the password hash out of every response.
 */
@Component
public class UserMapper {

    private final UserClientAccessRepository accessRepository;

    public UserMapper(UserClientAccessRepository accessRepository) {
        this.accessRepository = accessRepository;
    }

    public UserResponse toResponse(User user) {
        List<Long> clientIds;
        if (user.getRole().isClientRole()) {
            clientIds = user.getClientId() == null ? List.of() : List.of(user.getClientId());
        } else if (user.getRole() == Role.AGENCY_ADMIN) {
            clientIds = List.of();
        } else {
            clientIds = accessRepository.findClientIdsByUserId(user.getId());
        }
        return build(user, clientIds);
    }

    /** One query for all rows instead of one per user. */
    public List<UserResponse> toResponses(List<User> users) {
        if (users.isEmpty()) {
            return List.of();
        }
        List<Long> staffIds = users.stream()
                .filter(u -> u.getRole().isStaff() && u.getRole() != Role.AGENCY_ADMIN)
                .map(User::getId)
                .toList();
        Map<Long, List<Long>> byUser = staffIds.isEmpty()
                ? Collections.emptyMap()
                : accessRepository.findByUserIdIn(staffIds).stream()
                .collect(Collectors.groupingBy(UserClientAccess::getUserId,
                        Collectors.mapping(UserClientAccess::getClientId, Collectors.toList())));
        return users.stream().map(user -> {
            List<Long> clientIds;
            if (user.getRole().isClientRole()) {
                clientIds = user.getClientId() == null ? List.of() : List.of(user.getClientId());
            } else {
                clientIds = byUser.getOrDefault(user.getId(), List.of());
            }
            return build(user, clientIds);
        }).toList();
    }

    private UserResponse build(User user, List<Long> clientIds) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.getRole().getLabel(),
                user.getStatus(),
                user.getClientId(),
                clientIds,
                user.isMfaEnabled(),
                user.getLastLoginAt(),
                user.getCreatedAt());
    }
}