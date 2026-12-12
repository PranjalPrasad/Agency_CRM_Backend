package com.DM.CRM.security;

import com.DM.CRM.exception.ForbiddenException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The scope that every list query uses. The ids set must NEVER be empty (an empty "in ()" breaks the SQL),
 * and one client must never get the rows of another.
 */
@ExtendWith(MockitoExtension.class)
class ClientScopeResolverTest {

    @Mock
    private ClientAccessService clientAccessService;

    @InjectMocks
    private ClientScopeResolver resolver;

    @Test
    void askedClientIsCheckedAndUsed() {
        ClientScope scope = resolver.resolve(5L);

        verify(clientAccessService).assertCanAccess(5L);
        assertThat(scope.allClients()).isFalse();
        assertThat(scope.ids()).containsExactly(5L);
    }

    @Test
    void askedClientThatIsNotAllowedIsRefused() {
        doThrow(new ForbiddenException("no access")).when(clientAccessService).assertCanAccess(9L);

        assertThatThrownBy(() -> resolver.resolve(9L)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void ownerWithoutClientSeesAllClients() {
        when(clientAccessService.hasAllClientAccess()).thenReturn(true);

        ClientScope scope = resolver.resolve(null);

        assertThat(scope.allClients()).isTrue();
        assertThat(scope.ids()).isNotEmpty();
    }

    @Test
    void staffWithoutClientSeesOnlyAssignedClients() {
        when(clientAccessService.hasAllClientAccess()).thenReturn(false);
        when(clientAccessService.accessibleClientIds()).thenReturn(Set.of(1L, 2L));

        ClientScope scope = resolver.resolve(null);

        assertThat(scope.allClients()).isFalse();
        assertThat(scope.ids()).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void staffWithNoAssignmentGetsAnIdThatMatchesNothing() {
        when(clientAccessService.hasAllClientAccess()).thenReturn(false);
        when(clientAccessService.accessibleClientIds()).thenReturn(Set.of());

        ClientScope scope = resolver.resolve(null);

        assertThat(scope.allClients()).isFalse();
        assertThat(scope.ids()).containsExactly(-1L);
    }
}
