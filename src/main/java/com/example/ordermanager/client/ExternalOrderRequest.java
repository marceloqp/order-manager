package com.example.ordermanager.client;

import java.math.BigDecimal;
import java.util.List;

public record ExternalOrderRequest(
        Long orderId,
        String customerName,
        String customerEmail,
        List<ExternalOrderItem> items,
        BigDecimal totalAmount
) {
    public record ExternalOrderItem(
            String productName,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal subtotal
    ) {}
}
