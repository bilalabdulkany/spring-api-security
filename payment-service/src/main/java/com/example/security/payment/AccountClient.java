package com.example.security.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;

@Component
class AccountClient {
    private final OAuth2AuthorizedClientManager manager;
    private final RestClient restClient;
    private final String accountServiceUrl;

    AccountClient(OAuth2AuthorizedClientManager manager, RestClient restClient,
                  @Value("${services.account-service-url}") String accountServiceUrl) {
        this.manager = manager;
        this.restClient = restClient;
        this.accountServiceUrl = accountServiceUrl;
    }

    Map debit(String accountId, BigDecimal amount, String idempotencyKey) {
        OAuth2AuthorizeRequest authorizeRequest = OAuth2AuthorizeRequest
                .withClientRegistrationId("payment-service")
                .principal(new UsernamePasswordAuthenticationToken("payment-service", "N/A"))
                .build();
        OAuth2AuthorizedClient client = manager.authorize(authorizeRequest);
        if (client == null) throw new IllegalStateException("Unable to authorize payment-service client");
        OAuth2AccessToken token = client.getAccessToken();

        return restClient.post()
                .uri(accountServiceUrl + "/accounts/{accountId}/debit", accountId)
                .headers(h -> h.setBearerAuth(token.getTokenValue()))
                .body(Map.of("amount", amount, "idempotencyKey", idempotencyKey))
                .retrieve()
                .body(Map.class);
    }
}
