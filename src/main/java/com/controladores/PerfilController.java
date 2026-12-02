package com.controladores;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.DTOs.EliminarDTO;
import com.DTOs.RegistroDTO;
import com.model.PaymentEntity;
import com.model.Usuario;
import com.repository.PaymentRepository;
import com.service.CustomUserDetails;

@Controller
@RequestMapping("/perfil")
public class PerfilController {

    private record CompraPerfilView(Long productoId, String nombre, String descripcion, String paymentIntentId) {}

    private final PaymentRepository paymentRepository;

    public PerfilController(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @GetMapping
    public String mostrarPerfil(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            Model model) {

        if (userDetails == null) {
            return "redirect:/registro-login";
        }

        Usuario usuario = userDetails.getUsuario();

        List<PaymentEntity> pagos = paymentRepository
                .findByUsuarioIdAndStatus(usuario.getId(), "succeeded");

        if (pagos == null) {
            pagos = List.of();
        }

        List<CompraPerfilView> comprasRealizadas = pagos.stream()
            .filter(pago -> pago.getProducto() != null)
            .map(pago -> new CompraPerfilView(
                pago.getProducto().getId(),
                pago.getProducto().getNombre(),
                pago.getProducto().getDescripcion(),
                pago.getPaymentIntentId()))
                .toList();

        model.addAttribute("usuarioNombre", usuario.getUsername());
        model.addAttribute("usuarioActual", usuario);
        model.addAttribute("registroDTO", new RegistroDTO());
        model.addAttribute("eliminarDTO", new EliminarDTO());
        model.addAttribute("comprasRealizadas", comprasRealizadas);

        return "perfil";
    }
}

