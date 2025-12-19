package com.example.ordermanager.client;

public record ExternalOrderResponse(
        String externalId,
        String status,
        String message
) {}
