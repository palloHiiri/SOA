package com.fuzis.railbooking.payments.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentCommand {
    private UUID eventId;
    private String eventType;
    private String workflowInstanceId;
    private String correlationId;
    private PaymentCommandPayload payload;
}
