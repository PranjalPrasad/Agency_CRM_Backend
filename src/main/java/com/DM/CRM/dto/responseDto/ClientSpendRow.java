package com.DM.CRM.dto.responseDto;

import java.math.BigDecimal;

public record ClientSpendRow(Long clientId, BigDecimal total) {
}