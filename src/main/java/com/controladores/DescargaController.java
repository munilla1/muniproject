package com.controladores;

import java.net.URI;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.model.PaymentEntity;
import com.model.Producto;
import com.model.Usuario;
import com.repository.PaymentRepository;
import com.repository.ProductoRepository;
import com.service.AzureBlobService;
import com.service.CustomUserDetails;
import com.service.PaymentService;
import com.stripe.exception.StripeException;

@RestController
public class DescargaController {

    @Autowired
    private PaymentService paymentService;

    private final AzureBlobService azureBlobService;
    private final ProductoRepository productoRepository;
    private final PaymentRepository paymentRepository;

    public DescargaController(
            AzureBlobService azureBlobService,
            ProductoRepository productoRepository,
            PaymentRepository paymentRepository) {

        this.azureBlobService = azureBlobService;
        this.productoRepository = productoRepository;
        this.paymentRepository = paymentRepository;
    }

    @GetMapping("/descargar/{productoId}")
    public ResponseEntity<Void> descargar(
            @PathVariable Long productoId,
            @RequestParam String paymentIntentId,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        // 1. Comprobar que el usuario está autenticado
        if (userDetails == null) {

            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .build();
        }

        // 2. Validar identificadores
        if (productoId == null || productoId <= 0 ||
                paymentIntentId == null ||
                paymentIntentId.isBlank() ||
                !paymentIntentId.startsWith("pi_")) {

            return ResponseEntity
                    .badRequest()
                    .build();
        }

        try {

            // 3. Verificar la compra directamente con Stripe
            boolean autorizado = paymentService.puedeDescargar(
                    paymentIntentId,
                    productoId
            );

            if (!autorizado) {

                return ResponseEntity
                        .status(HttpStatus.FORBIDDEN)
                        .build();
            }

            // 4. Obtener el producto
            Optional<Producto> productoOpt =
                    productoRepository.findById(productoId);

            if (productoOpt.isEmpty()) {

                return ResponseEntity
                        .notFound()
                        .build();
            }

            Producto producto = productoOpt.get();

            // 5. Obtener la ruta del archivo desde la base de datos
            String fileName = producto.getRutaArchivo();

            if (fileName == null || fileName.isBlank()) {

                return ResponseEntity
                        .status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .build();
            }

            // 6. Generar SAS temporal
            String sasUrl = azureBlobService.generarSasUrl(
                    "productos",
                    fileName
            );

            // 7. Redirigir al archivo protegido
            return ResponseEntity
                    .status(HttpStatus.FOUND)
                    .cacheControl(CacheControl.noStore())
                    .header("Referrer-Policy", "no-referrer")
                    .location(URI.create(sasUrl))
                    .build();

        } catch (AccessDeniedException e) {

            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .build();

        } catch (StripeException e) {

            // No permitir la descarga si Stripe no está disponible
            return ResponseEntity
                    .status(HttpStatus.SERVICE_UNAVAILABLE)
                    .build();

        } catch (Exception e) {

            return ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .build();
        }
    }
}
