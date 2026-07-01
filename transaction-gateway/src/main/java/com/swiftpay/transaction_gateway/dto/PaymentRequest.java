package com.swiftpay.transaction_gateway.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentRequest {

    @NotBlank(message = "Transaction ID is mandatory")
    private String transactionId;

    @NotBlank(message = "Sender ID is mandatory")
    private String senderId;

    @NotBlank(message = "Receiver ID is mandatory")
    private String receiverId;

    @NotNull(message = "Amount is mandatory")
    @DecimalMin(value = "0.01", message = "Amount must be greater than or equal to 0.01")
    private BigDecimal amount;

    @NotBlank(message = "Currency is mandatory")
    private String currency;
}
