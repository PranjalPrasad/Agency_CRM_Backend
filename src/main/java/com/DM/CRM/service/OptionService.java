package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.OptionResponse;

import java.util.List;

/** Short id + name lists for dropdowns. */
public interface OptionService {

    List<OptionResponse> users(String q);

    List<OptionResponse> clients(String q);
}