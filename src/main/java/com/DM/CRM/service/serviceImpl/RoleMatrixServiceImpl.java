package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.RoleMatrixResponse;
import com.DM.CRM.dto.responseDto.RoleMatrixRowResponse;
import com.DM.CRM.enums.Role;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.RoleMatrixService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Column order: Agency owner, Agency manager, Ads manager, Designer, Accountant, Client admin, Client viewer.
 * "-" means no access. The real checks are the @PreAuthorize rules on the controllers: this table is for display.
 */
@Service
public class RoleMatrixServiceImpl implements RoleMatrixService {

    private static final List<Role> ROLE_ORDER = List.of(Role.OWNER, Role.MANAGER, Role.ADS_MANAGER, Role.DESIGNER,
            Role.ACCOUNTANT, Role.CLIENT_ADMIN, Role.CLIENT_VIEWER);

    private static final String[][] ROWS = {
            {"Clients and team", "Full", "Assigned", "-", "-", "-", "-", "-"},
            {"Products and prices", "Full", "Edit", "View", "View", "-", "Edit", "View"},
            {"Media library", "Full", "Edit", "View", "Edit", "-", "Edit", "View"},
            {"Creatives", "Full", "Edit", "View", "Edit", "-", "Approve", "-"},
            {"Campaigns", "Full", "Edit", "Edit", "View", "View", "View", "View"},
            {"Ad accounts", "Full", "-", "Edit", "-", "-", "Connect", "-"},
            {"Leads", "Full", "Edit", "View", "-", "-", "Edit", "View"},
            {"Reports", "Full", "Edit", "View", "-", "View", "View", "View"},
            {"Agency billing", "Full", "Edit", "-", "-", "Edit", "-", "-"},
            {"Settings and audit log", "Full", "-", "-", "-", "-", "-", "-"}
    };

    private final CurrentUserService currentUserService;

    public RoleMatrixServiceImpl(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @Override
    public RoleMatrixResponse getMatrix() {
        currentUserService.assertAnyRole(Role.OWNER, Role.MANAGER);

        List<String> roles = new ArrayList<>();
        for (Role role : ROLE_ORDER) {
            roles.add(role.getLabel());
        }
        List<RoleMatrixRowResponse> rows = new ArrayList<>();
        for (String[] row : ROWS) {
            List<String> levels = new ArrayList<>();
            for (int i = 1; i < row.length; i++) {
                levels.add(row[i]);
            }
            rows.add(new RoleMatrixRowResponse(row[0], List.copyOf(levels)));
        }
        return new RoleMatrixResponse(List.copyOf(roles), List.copyOf(rows));
    }
}
