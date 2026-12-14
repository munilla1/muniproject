package com.controladores;

import com.model.PaymentEntity;
import com.model.Usuario;
import com.repository.PaymentRepository;
import com.service.CustomUserDetails;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

@Controller
@RequestMapping("/perfil")
public class PerfilController {

    public record CompraPerfilView(
            Long productoId, String nombre, String descripcion, String paymentIntentId) {}

    private final PaymentRepository paymentRepository;

    public PerfilController(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @GetMapping
    public String mostrarPerfil(
            @AuthenticationPrincipal CustomUserDetails userDetails, Model model) {

        if (userDetails == null) {
            return "redirect:/registro-login";
        }

        Usuario usuario = userDetails.getUsuario();

        List<PaymentEntity> pagos =
                paymentRepository.findByUsuarioIdAndStatus(usuario.getId(), "succeeded");

        List<CompraPerfilView> comprasRealizadas =
                pagos.stream()
                        .filter(pago -> pago.getProducto() != null)
                        .map(
                                pago ->
                                        new CompraPerfilView(
                                                pago.getProducto().getId(),
                                                pago.getProducto().getNombre(),
                                                pago.getProducto().getDescripcion(),
                                                pago.getPaymentIntentId()))
                        .toList();

        model.addAttribute("usuarioActual", usuario);
        model.addAttribute("comprasRealizadas", comprasRealizadas);

        return "perfil";
    }
}
