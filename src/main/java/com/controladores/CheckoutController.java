package com.controladores;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import java.util.Objects;
import com.stripe.exception.CardException;
import com.model.PaymentEntity;
import com.model.PaymentRequest;
import com.model.PaymentResponse;
import com.model.Producto;
import com.repository.ProductoRepository;
import com.service.PaymentService;
import com.stripe.exception.StripeException;

import jakarta.servlet.http.HttpSession;

@Controller
public class CheckoutController {

    @Value("${stripe.public.key}")
    private String stripePublicKey;

    private final PaymentService paymentService;
    private final ProductoRepository productoRepository;

    public CheckoutController(PaymentService paymentService, ProductoRepository productoRepository) {
        this.paymentService = paymentService;
        this.productoRepository = productoRepository;
    }

    @GetMapping("/checkout")
    public String mostrarCheckout(@RequestParam("productoId") Long productoId, Model model) {
        Producto producto = productoRepository.findById(productoId)
            .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado"));

        model.addAttribute("productoId", producto.getId());
        model.addAttribute("precio", producto.getPrecio());
        model.addAttribute("nombreProducto", producto.getNombre());
        model.addAttribute("stripePublicKey", stripePublicKey);

        return "checkout";
    }
    
    @PostMapping(
        value = "/checkout",
        consumes = MediaType.APPLICATION_JSON_VALUE
    )
    @ResponseBody
    public ResponseEntity<?> procesarPago(
            @RequestBody Map<String, Object> requestBody,
            HttpSession session) {

        try {

            // 1. Obtener el identificador del producto
            Long productoId = Long.parseLong(
                    String.valueOf(requestBody.get("productoId"))
            );

            // 2. Obtener el producto de la base de datos
            Producto producto = productoRepository.findById(productoId)
                    .orElseThrow(() ->
                            new IllegalArgumentException("Producto no encontrado"));

            // 3. Obtener el precio real en céntimos
            Long amount = producto.getPrecio()
                    .movePointRight(2)
                    .longValueExact();

            // 4. Obtener los datos del formulario
            String stripeEmail = Objects.toString(
                    requestBody.get("email"), ""
            ).trim();

            String paymentMethodId = Objects.toString(
                    requestBody.get("paymentMethodId"), ""
            ).trim();

            // 5. Validar el email
            if (stripeEmail.isBlank()) {

                return ResponseEntity.badRequest().body(Map.of(
                        "success", false,
                        "message", "Debes introducir un correo electrónico."
                ));
            }

            // 6. Validar el método de pago
            if (paymentMethodId.isBlank()) {

                return ResponseEntity.badRequest().body(Map.of(
                        "success", false,
                        "message", "Falta el método de pago."
                ));
            }

            // 7. Crear la solicitud de pago
            String description = producto.getNombre();
            String currency = "EUR";

            PaymentRequest request = new PaymentRequest(
                    producto.getId(),
                    description,
                    currency,
                    stripeEmail,
                    paymentMethodId,
                    amount
            );

            // 8. Procesar el pago mediante Stripe
            PaymentResponse response =
                    paymentService.processPayment(request);

            // 9. Guardar los datos en sesión
            session.setAttribute(
                    "paymentIntentId",
                    response.paymentIntentId()
            );

            session.setAttribute(
                    "productoId",
                    request.productoId()
            );

            // 10. Gestionar los estados del pago
            switch (response.status()) {

                // Pago completado correctamente
                case "succeeded":

                    return ResponseEntity.ok(Map.of(
                            "success", true,
                            "paymentId", response.paymentIntentId()
                    ));

                // Autorización bancaria 3D Secure
                case "requires_action":

                    return ResponseEntity.ok(Map.of(
                            "success", false,
                            "requiresAction", true,
                            "clientSecret", response.clientSecret(),
                            "paymentId", response.paymentIntentId()
                    ));

                // Pago en procesamiento
                case "processing":

                    return ResponseEntity.ok(Map.of(
                            "success", false,
                            "processing", true,
                            "paymentId", response.paymentIntentId(),
                            "message", "El pago está siendo procesado."
                    ));

                // Otros estados
                default:

                    return ResponseEntity.badRequest().body(Map.of(
                            "success", false,
                            "message", "No se pudo completar el pago."
                    ));
            }

        } catch (CardException e) {

            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                    .body(Map.of(
                            "success", false,
                            "message", "La tarjeta ha sido rechazada. "
                                    + "Comprueba los datos o utiliza otra tarjeta."
                    ));

        } catch (StripeException e) {

            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of(
                            "success", false,
                            "message", "No se pudo verificar el pago con Stripe."
                    ));

        } catch (IllegalArgumentException e) {

            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Los datos del pago no son válidos."
            ));

        } catch (Exception e) {

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "success", false,
                            "message", "Ocurrió un error inesperado al procesar el pago."
                    ));
        }
    }

    
    @GetMapping("/result")
    public String mostrarResultado(
            @RequestParam(required = false) String paymentId,
            @RequestParam(
                    name = "payment_intent",
                    required = false
            ) String stripePaymentId,
            HttpSession session,
            Model model) {

        try {

            // Obtener el identificador del pago
            String paymentIntentId = paymentId;

            if (paymentIntentId == null ||
                    paymentIntentId.isBlank()) {

                paymentIntentId = stripePaymentId;
            }

            if (paymentIntentId == null ||
                    paymentIntentId.isBlank()) {

                paymentIntentId = (String)
                        session.getAttribute("paymentIntentId");
            }

            // Comprobar que existe un identificador
            if (paymentIntentId == null ||
                    paymentIntentId.isBlank()) {

                model.addAttribute("pagoConfirmado", false);
                model.addAttribute("estadoPago", "error");
                model.addAttribute(
                        "mensaje",
                        "No se ha encontrado el pago."
                );

                return "result";
            }

            // Verificar directamente con Stripe
            PaymentEntity payment =
                    paymentService.verificarPago(paymentIntentId);

            // Obtener el producto asociado al pago verificado
            Long productoId = payment.getProducto().getId();

            Producto producto = productoRepository
                    .findById(productoId)
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "Producto no encontrado."
                            )
                    );

            // Datos para Thymeleaf
            model.addAttribute(
                    "nombreProducto",
                    producto.getNombre()
            );

            model.addAttribute(
                    "precioProducto",
                    payment.getAmount()
            );

            model.addAttribute(
                    "paymentIntentId",
                    payment.getPaymentIntentId()
            );

            model.addAttribute(
                    "estadoPago",
                    payment.getStatus()
            );

            model.addAttribute(
                    "usuario",
                    session.getAttribute("usuario")
            );

            // Gestionar el estado del pago
            switch (payment.getStatus()) {

                case "succeeded":

                    model.addAttribute("pagoConfirmado", true);
                    model.addAttribute("productoId", productoId);

                    model.addAttribute(
                            "mensaje",
                            "Pago realizado correctamente."
                    );

                    break;

                case "processing":
                case "requires_action":

                    model.addAttribute("pagoConfirmado", false);

                    model.addAttribute(
                            "mensaje",
                            "Tu pago está pendiente de confirmación."
                    );

                    break;

                case "requires_payment_method":
                case "canceled":

                    model.addAttribute("pagoConfirmado", false);

                    model.addAttribute(
                            "mensaje",
                            "El pago ha sido rechazado o cancelado."
                    );

                    break;

                default:

                    model.addAttribute("pagoConfirmado", false);

                    model.addAttribute(
                            "mensaje",
                            "El pago no se ha completado."
                    );
            }

            return "result";

        } catch (AccessDeniedException e) {

            throw e;

        } catch (StripeException e) {

            model.addAttribute("pagoConfirmado", false);
            model.addAttribute("estadoPago", "error");

            model.addAttribute(
                    "mensaje",
                    "No se pudo verificar el pago con Stripe. "
                            + "Comprueba su estado antes de volver a pagar."
            );

            return "result";

        } catch (Exception e) {

            model.addAttribute("pagoConfirmado", false);
            model.addAttribute("estadoPago", "error");

            model.addAttribute(
                    "mensaje",
                    "No se pudo verificar el pago."
            );

            return "result";
        }
    }

}

