package com.controladores;

import com.DTOs.EliminarDTO;
import com.DTOs.ModificarDTO;
import com.DTOs.RegistroDTO;
import com.service.CustomUserDetails;
import com.service.UsuarioService;

import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
public class AuthController {

    private final UsuarioService usuarioService;

    public AuthController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping("/pagPrincipalJuego")
    public String pagPrincipalJuego() {
        return "pagPrincipalJuego";
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/pagPrincipalJuego";
    }

    @GetMapping("/registro-login")
    public String showLoginForm(
            @RequestParam(value = "error", required = false) String error,
            Model model,
            Principal principal) {

        model.addAttribute("registroDTO", new RegistroDTO());
        if (principal != null) {
            model.addAttribute("usuarioNombre", principal.getName());
        }

        // Error de acceso
        if (error != null) {
            model.addAttribute("errorDeAcceso", "Usuario o contraseña incorrectos");
        }

        return "registro-login";
    }

    @GetMapping("/registro")
    public String registrarse(Model model) {

        model.addAttribute("showRegister", true);
        model.addAttribute("registroDTO", new RegistroDTO());

        return "registro-login"; // página pública
    }

    @PostMapping("/guardar")
    public String registerUser(
            @ModelAttribute RegistroDTO registroDTO,
            RedirectAttributes redirectAttributes,
            Model model) {

        try {
            usuarioService.registrar(registroDTO);
            redirectAttributes.addFlashAttribute(
                    "mensajeRegistro", "Usuario registrado exitosamente.");

            return "redirect:/registro-login";
        } catch (RuntimeException e) {
            model.addAttribute("showRegister", true);
            model.addAttribute("error", e.getMessage());
            model.addAttribute("registroDTO", registroDTO);
            return "registro-login";
        }
    }

    @PostMapping("/modificar")
    public String modificar(
            @ModelAttribute ModificarDTO modificarDTO,
            @AuthenticationPrincipal CustomUserDetails userDetails,
            RedirectAttributes redirectAttributes,
            HttpSession session) {

        try {
            usuarioService.modificar(userDetails.getUsername(), modificarDTO);

            session.invalidate();

            redirectAttributes.addFlashAttribute(
                    "mensaje",
                    "Perfil actualizado correctamente. Por seguridad, inicia sesión de nuevo.");

            return "redirect:/registro-login";

        } catch (RuntimeException e) {

            redirectAttributes.addFlashAttribute("errorModificar", e.getMessage());
            return "redirect:/perfil";
        }
    }

    @PostMapping("/eliminar")
    public String eliminar(
            @ModelAttribute EliminarDTO eliminarDTO,
            @AuthenticationPrincipal CustomUserDetails userDetails,
            RedirectAttributes redirectAttributes,
            HttpSession session) {

        try {
            usuarioService.eliminarUsuario(eliminarDTO, userDetails.getUsername());

            session.invalidate();

            redirectAttributes.addFlashAttribute(
                    "mensajeEliminacion", "Tu cuenta ha sido eliminada correctamente.");

            return "redirect:/registro-login";

        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorEliminar", e.getMessage());
            return "redirect:/perfil";
        }
    }

    @GetMapping("/reset-password")
    public String mostrarFormularioReset(@RequestParam("token") String token, Model model) {

        model.addAttribute("token", token);
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String procesarReset(
            @RequestParam("token") String token,
            @RequestParam("password") String password,
            @RequestParam("password2") String password2,
            RedirectAttributes redirectAttributes) {

        try {
            if (!password.equals(password2)) {
                redirectAttributes.addFlashAttribute("errorReset", "Las contraseñas no coinciden.");
                redirectAttributes.addAttribute("token", token);
                return "redirect:/reset-password";
            }

            usuarioService.restablecerContrasena(token, password);

            redirectAttributes.addFlashAttribute(
                    "mensajeExito", "Tu contraseña ha sido actualizada correctamente.");
            return "redirect:/registro-login";

        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorReset", e.getMessage());
            redirectAttributes.addAttribute("token", token);
            return "redirect:/reset-password";
        }
    }

    @GetMapping("/forgot-password")
    public String mostrarFormularioForgotPassword() {
        return "forgot-password"; // tu página HTML con el form
    }

    @PostMapping("/forgot-password")
    public String forgotPassword(
            @RequestParam("correo") String correo, RedirectAttributes redirectAttributes) {
        try {
            usuarioService.enviarCorreoRecuperacion(correo);
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(AuthController.class)
                    .error(
                            "No se pudo tramitar la recuperación. Tipo {}",
                            e.getClass().getSimpleName());
        }
        redirectAttributes.addFlashAttribute(
                "mensajeCorreo",
                "Si existe una cuenta con ese correo, recibirás un enlace de recuperación.");
        return "redirect:/registro-login";
    }
}
