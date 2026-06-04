package com.example.security.account;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/accounts")
class AccountController {
    private final Map<String, BigDecimal> balances = new ConcurrentHashMap<>(Map.of("1001", new BigDecimal("5000.00")));

    @GetMapping("/{accountId}/balance")
    @PreAuthorize("hasAuthority('SCOPE_account.read') or hasRole('transaction-reader') or hasRole('transaction-approver')")
    Map<String, Object> balance(@PathVariable String accountId, Authentication authentication) {
        return Map.of(
                "accountId", accountId,
                "balance", balances.getOrDefault(accountId, BigDecimal.ZERO),
                "calledBy", authentication.getName());
    }

    @PostMapping("/{accountId}/debit")
    @PreAuthorize("hasAuthority('SCOPE_account.debit') or hasRole('transaction-approver')")
    Map<String, Object> debit(@PathVariable String accountId, @Valid @RequestBody DebitRequest request, Authentication authentication) {
        balances.compute(accountId, (id, oldBalance) -> {
            BigDecimal current = oldBalance == null ? BigDecimal.ZERO : oldBalance;
            if (current.compareTo(request.amount()) < 0) throw new IllegalArgumentException("Insufficient balance");
            return current.subtract(request.amount());
        });
        return Map.of(
                "status", "DEBITED",
                "accountId", accountId,
                "amount", request.amount(),
                "idempotencyKey", request.idempotencyKey(),
                "calledBy", authentication.getName(),
                "newBalance", balances.get(accountId));
    }

    record DebitRequest(
            @DecimalMin("0.01") BigDecimal amount,
            @NotBlank String idempotencyKey) {}
}
