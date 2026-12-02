package com.controladores;

import java.net.URI;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

@RestController
public class DescargaController {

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

        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Usuario usuario = userDetails.getUsuario();

        Optional<PaymentEntity> pagoOpt = paymentRepository.findByPaymentIntentId(paymentIntentId);
        if (pagoOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        PaymentEntity pago = pagoOpt.get();
        if (pago.getUsuario() == null || pago.getProducto() == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        boolean esDelUsuario = pago.getUsuario().getId() != null
                && pago.getUsuario().getId().equals(usuario.getId());
        boolean esDelProducto = pago.getProducto().getId() != null
                && pago.getProducto().getId().equals(productoId);
        boolean pagoExitoso = "succeeded".equalsIgnoreCase(pago.getStatus());

        if (!esDelUsuario || !esDelProducto || !pagoExitoso) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        // 1️⃣ Obtener el producto
        Producto producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new RuntimeException("Producto no encontrado"));

        // 2️⃣ Obtener nombre del archivo
        String fileName = producto.getRutaArchivo();
        if (fileName == null || fileName.isBlank()) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }

        // 3️⃣ Generar SAS temporal
        String sasUrl = azureBlobService.generarSasUrl("productos", fileName);

        // 4️⃣ Redirigir al blob
        return ResponseEntity
                .status(HttpStatus.FOUND)
                .location(URI.create(sasUrl))
                .build();
    }
}
