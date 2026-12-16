package com.fuzis.railbooking.payments.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentCommandPayload {
    private UUID orderId;
    private Long clientId;
    private String clientSubject;
    private BigDecimal amount;
    private String currencyCode;
    private String taskRefName;
    private String paymentTaskRefName;
}
