package com.example.security.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/payments")
class PaymentController {
    private final AccountClient accountClient;
    PaymentController(AccountClient accountClient) { this.accountClient = accountClient; }

    @PostMapping("/debit")
    @PreAuthorize("hasRole('transaction-approver')")
    Map<String, Object> debit(@Valid @RequestBody PaymentRequest request, Authentication user) {
        Map accountResponse = accountClient.debit(request.accountId(), request.amount(), request.idempotencyKey());
        return Map.of(
                "paymentStatus", "COMPLETED",
                "requestedByUser", user.getName(),
                "serviceToServiceCall", accountResponse);
    }

    record PaymentRequest(
            @NotBlank String accountId,
            @DecimalMin("0.01") BigDecimal amount,
            @NotBlank String idempotencyKey) {}
}
