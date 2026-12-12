package com.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.model.PaymentEntity;
import com.model.PaymentRequest;
import com.model.PaymentResponse;
import com.model.Producto;
import com.model.Usuario;
import com.repository.PaymentRepository;
import com.repository.ProductoRepository;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Charge;
import com.stripe.model.PaymentIntent;
import com.stripe.param.PaymentIntentCreateParams;

import jakarta.annotation.PostConstruct;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ProductoRepository productoRepository;
    
    @Value("${stripe.secret.key}")
    private String secretKey;
    
    private static final Set<String> SUPPORTED_CURRENCIES = Set.of("usd", "eur");

    @PostConstruct
    public void init() {
        Stripe.apiKey = secretKey;
    }

    public PaymentService(PaymentRepository paymentRepository, ProductoRepository productoRepository) {
        this.paymentRepository = paymentRepository;
        this.productoRepository = productoRepository;
    }

    public PaymentResponse processPayment(PaymentRequest request)
        throws StripeException {

        // 1. Obtener el producto
        Long productoId = Long.valueOf(request.productoId());

        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Producto no válido"));

        // 2. Validar la moneda
        String currency = request.currency().toLowerCase();

        if (!SUPPORTED_CURRENCIES.contains(currency)) {
            throw new IllegalArgumentException(
                    "Moneda no soportada: " + currency
            );
        }

        // 3. Obtener el precio real desde la base de datos
        BigDecimal precioFijado = producto.getPrecio();

        Long amount = precioFijado
                .movePointRight(2)
                .longValueExact();

        if (amount <= 0) {
            throw new IllegalArgumentException("Precio no válido");
        }

        // 4. Comprobar el usuario autenticado
        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                !(authentication.getPrincipal()
                        instanceof CustomUserDetails userDetails)) {

            throw new IllegalStateException(
                    "El usuario debe iniciar sesión para realizar el pago."
            );
        }

        Usuario usuario = userDetails.getUsuario();

        // 5. Generar automáticamente la URL de retorno
        String returnUrl = ServletUriComponentsBuilder
                .fromCurrentContextPath()
                .path("/result")
                .build()
                .toUriString();

        // 6. Configurar el pago en Stripe
        PaymentIntentCreateParams params =
                PaymentIntentCreateParams.builder()
                        .setAmount(amount)
                        .setCurrency(currency)
                        .setPaymentMethod(request.paymentMethodId())
                        .addPaymentMethodType("card")
                        .setConfirmationMethod(
                                PaymentIntentCreateParams
                                        .ConfirmationMethod.AUTOMATIC
                        )
                        .setConfirm(true)
                        .setUseStripeSdk(true)
                        .setReturnUrl(returnUrl)
                        .setDescription(producto.getNombre())
                        .putMetadata(
                                "productoId",
                                producto.getId().toString()
                        )
                        .build();

        // 7. Crear el PaymentIntent
        PaymentIntent paymentIntent = PaymentIntent.create(params);

        // 8. Obtener el estado del pago
        String status = paymentIntent.getStatus();

        // 9. Guardar el pago en la base de datos
        PaymentEntity paymentEntity = new PaymentEntity();

        paymentEntity.setProducto(producto);
        paymentEntity.setAmount(precioFijado);
        paymentEntity.setCurrency(currency);
        paymentEntity.setDescription(producto.getNombre());
        paymentEntity.setStatus(status);
        paymentEntity.setStripeEmail(request.stripeEmail());
        paymentEntity.setStripeToken(request.paymentMethodId());
        paymentEntity.setPaymentIntentId(paymentIntent.getId());
        paymentEntity.setCreatedAt(LocalDateTime.now());
        paymentEntity.setUsuario(usuario);

        paymentRepository.save(paymentEntity);

        // 10. Gestionar los estados de Stripe
        switch (status) {

            case "succeeded":

                return new PaymentResponse(
                        paymentIntent.getId(),
                        paymentIntent.getAmount(),
                        paymentIntent.getCurrency(),
                        status,
                        null
                );

            case "requires_action":

                return new PaymentResponse(
                        paymentIntent.getId(),
                        paymentIntent.getAmount(),
                        paymentIntent.getCurrency(),
                        status,
                        paymentIntent.getClientSecret()
                );

            case "processing":

                return new PaymentResponse(
                        paymentIntent.getId(),
                        paymentIntent.getAmount(),
                        paymentIntent.getCurrency(),
                        status,
                        null
                );

            case "requires_payment_method":

                throw new IllegalStateException(
                        "El método de pago ha sido rechazado."
                );

            case "canceled":

                throw new IllegalStateException(
                        "El pago ha sido cancelado."
                );

            default:

                throw new IllegalStateException(
                        "Estado de pago inesperado: " + status
                );
        }
    }

    @Transactional
    public PaymentEntity verificarPago(String paymentIntentId)
            throws StripeException {

        // 1. Obtener el usuario autenticado
        Authentication authentication = SecurityContextHolder
                .getContext()
                .getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                !(authentication.getPrincipal()
                        instanceof CustomUserDetails userDetails)) {

            throw new AccessDeniedException(
                    "Usuario no autenticado."
            );
        }

        Usuario usuario = userDetails.getUsuario();

        // 2. Buscar el pago perteneciente al usuario
        PaymentEntity payment = paymentRepository
                .findByPaymentIntentIdAndUsuario_Id(
                        paymentIntentId,
                        usuario.getId()
                )
                .orElseThrow(() ->
                        new AccessDeniedException(
                                "Pago no encontrado o no autorizado."
                        )
                );

        // 3. Consultar directamente a Stripe
        PaymentIntent intent =
                PaymentIntent.retrieve(paymentIntentId);

        // 4. Comprobar el importe original
        long importeEsperado = payment.getAmount()
                .movePointRight(2)
                .longValueExact();

        if (intent.getAmount() != importeEsperado) {

            throw new IllegalStateException(
                    "El importe no coincide."
            );
        }

        // 5. Comprobar la moneda
        if (!payment.getCurrency()
                .equalsIgnoreCase(intent.getCurrency())) {

            throw new IllegalStateException(
                    "La moneda no coincide."
            );
        }

        // 6. Comprobar el producto
        String productoIdStripe = intent.getMetadata()
                .get("productoId");

        if (!payment.getProducto().getId().toString()
                .equals(productoIdStripe)) {

            throw new IllegalStateException(
                    "El producto no coincide."
            );
        }

        // 7. Comprobar el importe recibido
        if ("succeeded".equals(intent.getStatus())
                && intent.getAmountReceived() != importeEsperado) {

            throw new IllegalStateException(
                    "El importe recibido no coincide."
            );
        }

        // 8. Actualizar el estado del pago
        if (!intent.getStatus().equals(payment.getStatus())) {

            payment.setStatus(intent.getStatus());

            paymentRepository.save(payment);
        }

        return payment;
    }

    @Transactional
    public boolean puedeDescargar(
            String paymentIntentId,
            Long productoId) throws StripeException {

        // 1. Verificar el pago directamente con Stripe
        PaymentEntity pago = verificarPago(paymentIntentId);

        // 2. Comprobar el estado del pago
        if (!"succeeded".equals(pago.getStatus())) {
            return false;
        }

        // 3. Comprobar que corresponde al producto solicitado
        if (pago.getProducto() == null ||
                !productoId.equals(pago.getProducto().getId())) {

            return false;
        }

        // 4. Obtener el cargo asociado al pago
        PaymentIntent intent =
                PaymentIntent.retrieve(paymentIntentId);

        String chargeId = intent.getLatestCharge();

        if (chargeId == null || chargeId.isBlank()) {
            return false;
        }

        Charge charge = Charge.retrieve(chargeId);

        // 5. Comprobar que el cargo se ha realizado
        if (!Boolean.TRUE.equals(charge.getPaid())
                || !Boolean.TRUE.equals(charge.getCaptured())) {

            return false;
        }

        // 6. Comprobar reembolsos totales o parciales
        if (Boolean.TRUE.equals(charge.getRefunded())
                || charge.getAmountRefunded() == null
                || charge.getAmountRefunded() > 0) {

            return false;
        }

        // 7. Comprobar disputas bancarias
        if (!Boolean.FALSE.equals(charge.getDisputed())) {
            return false;
        }

        return true;
    }
}