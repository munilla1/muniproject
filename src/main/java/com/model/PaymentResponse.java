package com.model;

public record PaymentResponse(String paymentIntentId, String status, String clientSecret) {}
