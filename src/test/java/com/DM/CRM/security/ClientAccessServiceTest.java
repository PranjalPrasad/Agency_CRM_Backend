package com.DM.CRM.security;

import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ForbiddenException;
import com.DM.CRM.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Client data separation, the most important rule: who may open which client.
 */
@ExtendWith(MockitoExtension.class)
class ClientAccessServiceTest {

    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private ClientAccessService clientAccessService;

    @Test
    void ownerCanOpenEveryClient() {
        when(currentUserService.getRole()).thenReturn(Role.AGENCY_ADMIN);

        assertThat(clientAccessService.canAccess(1L)).isTrue();
        assertThat(clientAccessService.canAccess(999L)).isTrue();
        assertThat(clientAccessService.hasAllClientAccess()).isTrue();
    }

    @Test
    void staffCanOpenOnlyAssignedClients() {
        when(currentUserService.getRole()).thenReturn(Role.EXECUTIVE);
        when(currentUserService.getAssignedClientIds()).thenReturn(Set.of(1L, 2L));

        assertThat(clientAccessService.canAccess(1L)).isTrue();
        assertThat(clientAccessService.canAccess(2L)).isTrue();
        assertThat(clientAccessService.canAccess(3L)).isFalse();
        assertThat(clientAccessService.hasAllClientAccess()).isFalse();
    }

    @Test
    void clientUserCanOpenOnlyTheirOwnClient() {
        when(currentUserService.getRole()).thenReturn(Role.CLIENT_ADMIN);
        when(currentUserService.getAssignedClientIds()).thenReturn(Set.of(7L));

        assertThat(clientAccessService.canAccess(7L)).isTrue();
        assertThat(clientAccessService.canAccess(8L)).isFalse();
    }

    @Test
    void assertCanAccessGivesForbiddenForAnotherClient() {
        when(currentUserService.getRole()).thenReturn(Role.CLIENT_VIEWER);
        when(currentUserService.getAssignedClientIds()).thenReturn(Set.of(7L));

        assertThatThrownBy(() -> clientAccessService.assertCanAccess(8L)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void missingClientIdIsRefused() {
        assertThatThrownBy(() -> clientAccessService.canAccess(null)).isInstanceOf(ValidationException.class);
    }
}