package com.model;

public record PaymentRequest(
        Long productoId, String currency, String stripeEmail, String paymentMethodId) {}
