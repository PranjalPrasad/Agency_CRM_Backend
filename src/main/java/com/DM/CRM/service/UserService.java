package com.DM.CRM.service;


import com.DM.CRM.dto.requestDto.UserClientAccessRequest;
import com.DM.CRM.dto.requestDto.UserRequest;
import com.DM.CRM.dto.requestDto.UserStatusRequest;
import com.DM.CRM.dto.responseDto.InviteResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.UserClientAccessResponse;
import com.DM.CRM.dto.responseDto.UserResponse;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;

public interface UserService {

    PageResponse<UserResponse> list(String q, Role role, EntityStatus status, int page, int size);

    UserResponse get(Long id);

    /** password blank = invite flow: user is created as INVITED and gets an email link to set the password. */
    UserResponse create(UserRequest request);

    UserResponse update(Long id, UserRequest request);

    UserClientAccessResponse assignClients(Long id, UserClientAccessRequest request);

    /** ACTIVE or DISABLED only. Disabling signs the user out everywhere. */
    UserResponse changeStatus(Long id, UserStatusRequest request);

    /** Sends (or sends again) the invite email to a user who is still INVITED. */
    InviteResponse invite(Long id);
}
