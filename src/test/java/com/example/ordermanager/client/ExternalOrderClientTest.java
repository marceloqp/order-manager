package com.example.ordermanager.client;

import com.example.ordermanager.model.Order;
import com.example.ordermanager.model.OrderItem;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ExternalOrderClientTest {

    private MockWebServer mockWebServer;
    private ExternalOrderClient externalOrderClient;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() throws IOException {
        mockWebServer = new MockWebServer();
        mockWebServer.start();

        WebClient webClient = WebClient.builder()
                .baseUrl(mockWebServer.url("/").toString())
                .build();

        externalOrderClient = new ExternalOrderClient(webClient, "/api/orders");
        objectMapper = new ObjectMapper();
    }

    @AfterEach
    void tearDown() throws IOException {
        mockWebServer.shutdown();
    }

    @Test
    @DisplayName("Should forward order successfully and return response")
    void forwardOrder_Success() throws Exception {
        Order order = createTestOrder();
        ExternalOrderResponse expectedResponse = new ExternalOrderResponse(
                "EXT-12345",
                "RECEIVED",
                "Order received successfully"
        );

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(objectMapper.writeValueAsString(expectedResponse)));


        Optional<ExternalOrderResponse> result = externalOrderClient.forwardOrder(order);

        assertThat(result).isPresent();
        assertThat(result.get().externalId()).isEqualTo("EXT-12345");
        assertThat(result.get().status()).isEqualTo("RECEIVED");
        assertThat(result.get().message()).isEqualTo("Order received successfully");

        RecordedRequest request = mockWebServer.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/api/orders");
    }

    @Test
    @DisplayName("Should send correct payload with calculated total amount")
    void forwardOrder_CorrectPayload() throws Exception {

        Order order = createTestOrder();
        ExternalOrderResponse response = new ExternalOrderResponse("EXT-1", "OK", "Success");

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(objectMapper.writeValueAsString(response)));


        externalOrderClient.forwardOrder(order);

        RecordedRequest request = mockWebServer.takeRequest();
        String requestBody = request.getBody().readUtf8();
        ExternalOrderRequest sentRequest = objectMapper.readValue(requestBody, ExternalOrderRequest.class);

        assertThat(sentRequest.orderId()).isEqualTo(1L);
        assertThat(sentRequest.customerName()).isEqualTo("Test Customer");
        assertThat(sentRequest.customerEmail()).isEqualTo("test@example.com");
        assertThat(sentRequest.totalAmount()).isEqualByComparingTo(new BigDecimal("8500.00"));
        assertThat(sentRequest.items()).hasSize(2);

        var firstItem = sentRequest.items().get(0);
        assertThat(firstItem.productName()).isEqualTo("Notebook");
        assertThat(firstItem.quantity()).isEqualTo(2);
        assertThat(firstItem.unitPrice()).isEqualByComparingTo(new BigDecimal("3500.00"));
        assertThat(firstItem.subtotal()).isEqualByComparingTo(new BigDecimal("7000.00"));

        var secondItem = sentRequest.items().get(1);
        assertThat(secondItem.productName()).isEqualTo("Mouse");
        assertThat(secondItem.quantity()).isEqualTo(3);
        assertThat(secondItem.unitPrice()).isEqualByComparingTo(new BigDecimal("500.00"));
        assertThat(secondItem.subtotal()).isEqualByComparingTo(new BigDecimal("1500.00"));
    }

    @Test
    @DisplayName("Should return empty when external API returns 4xx error")
    void forwardOrder_ClientError() {

        Order order = createTestOrder();

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(400)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody("{\"error\": \"Bad request\"}"));

        Optional<ExternalOrderResponse> result = externalOrderClient.forwardOrder(order);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Should return empty when external API returns 5xx error")
    void forwardOrder_ServerError() {

        Order order = createTestOrder();

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(500)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody("{\"error\": \"Internal server error\"}"));

        Optional<ExternalOrderResponse> result = externalOrderClient.forwardOrder(order);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Should return empty when external API returns 404")
    void forwardOrder_NotFound() {

        Order order = createTestOrder();

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(404)
                .setBody("Not Found"));

        Optional<ExternalOrderResponse> result = externalOrderClient.forwardOrder(order);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Should return empty when connection times out")
    void forwardOrder_Timeout() throws IOException {

        Order order = createTestOrder();
        mockWebServer.shutdown(); // Simulate connection failure

        Optional<ExternalOrderResponse> result = externalOrderClient.forwardOrder(order);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Should handle order with single item")
    void forwardOrder_SingleItem() throws Exception {

        Order order = createSingleItemOrder();
        ExternalOrderResponse response = new ExternalOrderResponse("EXT-1", "OK", "Success");

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(objectMapper.writeValueAsString(response)));

        Optional<ExternalOrderResponse> result = externalOrderClient.forwardOrder(order);

        assertThat(result).isPresent();

        RecordedRequest request = mockWebServer.takeRequest();
        String requestBody = request.getBody().readUtf8();
        ExternalOrderRequest sentRequest = objectMapper.readValue(requestBody, ExternalOrderRequest.class);

        assertThat(sentRequest.items()).hasSize(1);
        assertThat(sentRequest.totalAmount()).isEqualByComparingTo(new BigDecimal("1500.00"));
    }

    @Test
    @DisplayName("Should set correct Content-Type header")
    void forwardOrder_CorrectContentType() throws Exception {

        Order order = createTestOrder();
        ExternalOrderResponse response = new ExternalOrderResponse("EXT-1", "OK", "Success");

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .setBody(objectMapper.writeValueAsString(response)));

        externalOrderClient.forwardOrder(order);

        RecordedRequest request = mockWebServer.takeRequest();
        assertThat(request.getHeader(HttpHeaders.CONTENT_TYPE))
                .contains(MediaType.APPLICATION_JSON_VALUE);
    }

    private Order createTestOrder() {
        Order order = new Order();
        order.setId(1L);
        order.setCustomerName("Test Customer");
        order.setCustomerEmail("test@example.com");

        OrderItem item1 = new OrderItem();
        item1.setId(1L);
        item1.setProductName("Notebook");
        item1.setQuantity(2);
        item1.setUnitPrice(new BigDecimal("3500.00"));
        order.addItem(item1);

        OrderItem item2 = new OrderItem();
        item2.setId(2L);
        item2.setProductName("Mouse");
        item2.setQuantity(3);
        item2.setUnitPrice(new BigDecimal("500.00"));
        order.addItem(item2);

        order.calculateTotalAmount();
        return order;
    }

    private Order createSingleItemOrder() {
        Order order = new Order();
        order.setId(2L);
        order.setCustomerName("Single Item Customer");
        order.setCustomerEmail("single@example.com");

        OrderItem item = new OrderItem();
        item.setId(1L);
        item.setProductName("Keyboard");
        item.setQuantity(3);
        item.setUnitPrice(new BigDecimal("500.00"));
        order.addItem(item);

        order.calculateTotalAmount();
        return order;
    }
}
