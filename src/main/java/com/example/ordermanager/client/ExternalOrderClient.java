package com.example.ordermanager.client;

import com.example.ordermanager.model.Order;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Optional;

@Component
public class ExternalOrderClient {

    private static final Logger log = LoggerFactory.getLogger(ExternalOrderClient.class);

    private final WebClient webClient;
    private final String ordersEndpoint;

    public ExternalOrderClient(
            WebClient externalApiWebClient,
            @Value("${external.api.orders-endpoint:/api/orders}") String ordersEndpoint) {
        this.webClient = externalApiWebClient;
        this.ordersEndpoint = ordersEndpoint;
    }

    public Optional<ExternalOrderResponse> forwardOrder(Order order) {
        ExternalOrderRequest request = mapToExternalRequest(order);

        log.info("Forwarding order {} to external API. Total amount: {}",
                order.getId(), order.getTotalAmount());

        try {
            ExternalOrderResponse response = webClient.post()
                    .uri(ordersEndpoint)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(ExternalOrderResponse.class)
                    .block();

            log.info("Order {} forwarded successfully. External ID: {}",
                    order.getId(), response != null ? response.externalId() : "N/A");

            return Optional.ofNullable(response);

        } catch (WebClientResponseException e) {
            log.error("Failed to forward order {}. Status: {}, Body: {}",
                    order.getId(), e.getStatusCode(), e.getResponseBodyAsString());
            return Optional.empty();

        } catch (Exception e) {
            log.error("Unexpected error forwarding order {}: {}", order.getId(), e.getMessage());
            return Optional.empty();
        }
    }

    private ExternalOrderRequest mapToExternalRequest(Order order) {
        var items = order.getItems().stream()
                .map(item -> new ExternalOrderRequest.ExternalOrderItem(
                        item.getProductName(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getSubtotal()
                ))
                .toList();

        return new ExternalOrderRequest(
                order.getId(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                items,
                order.getTotalAmount()
        );
    }
}
