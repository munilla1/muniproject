package com.controladores;

import com.DTOs.RegistroDTO;
import com.DTOs.EliminarDTO;
import com.DTOs.ModificarDTO;
import com.model.Usuario;
import com.model.Producto;
import com.model.ValoracionInicial;
import com.repository.ProductoRepository;
import com.repository.ValoracionInicialRepository;
import com.service.CustomUserDetails;
import com.service.AzureBlobService;
import com.service.UsuarioService;
import jakarta.servlet.http.HttpSession;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping
public class AuthController {

    private final UsuarioService usuarioService;
    private final ProductoRepository productoRepository;
    private final ValoracionInicialRepository valoracionInicialRepository;
    private final AzureBlobService azureBlobService;

    @Autowired
    public AuthController(UsuarioService usuarioService,
                          ProductoRepository productoRepository,
                          ValoracionInicialRepository valoracionInicialRepository,
                          AzureBlobService azureBlobService) {
        this.usuarioService = usuarioService;
        this.productoRepository = productoRepository;
        this.valoracionInicialRepository = valoracionInicialRepository;
        this.azureBlobService = azureBlobService;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/registro-login";
    }

    @GetMapping("/registro-login")
    public String showLoginForm(
            @RequestParam(value = "error", required = false) String error,
            Model model,
            HttpSession session) {

        model.addAttribute("registroDTO", new RegistroDTO());

        // Nombre de usuario en sesión
        Object usuarioNombre = session.getAttribute("usuarioNombre");
        model.addAttribute("usuarioNombre", usuarioNombre);

        // Error de acceso
        if (error != null) {
            model.addAttribute("errorDeAcceso", "Usuario o contraseña incorrectos");
        }

        return "registro-login";
    }
    
    @GetMapping("/registro")
    public String registrarse(Model model) {

        // Esto es indispensable para que el formulario no cause error 500.
        model.addAttribute("registroDTO", new RegistroDTO());

        return "registro-login";  // página pública
    }
    
    @GetMapping("/infografias")
    public String verInfografias(HttpSession session, Model model) {
    	Object usuarioNombre = session.getAttribute("usuarioNombre");
        model.addAttribute("usuarioNombre", usuarioNombre);
        List<Producto> productos = productoRepository.findAll().stream()
                .map(this::construirProductoParaVista)
                .collect(Collectors.toList());

        model.addAttribute("productos", productos);

        return "infografias";
    }

    private Producto construirProductoParaVista(Producto producto) {
        Producto vista = new Producto();
        vista.setId(producto.getId());
        vista.setNombre(producto.getNombre());
        vista.setDescripcion(producto.getDescripcion());
        vista.setPrecio(producto.getPrecio());
        vista.setDisponible(producto.isDisponible());

        if (producto.getRutaArchivo() != null && !producto.getRutaArchivo().isBlank()) {
            vista.setRutaArchivo(generarSasDesdeUrl(producto.getRutaArchivo()));
        }

        if (producto.getRutaImagen() != null && !producto.getRutaImagen().isBlank()) {
            vista.setRutaImagen(generarSasVisualizacionDesdeUrl(producto.getRutaImagen()));
        }

        return vista;
    }

    private String generarSasDesdeUrl(String blobUrl) {
        String containerName = obtenerNombreContenedor(blobUrl);
        String fileName = obtenerNombreArchivo(blobUrl);

        if (containerName == null || fileName == null) {
            return blobUrl;
        }

        return azureBlobService.generarSasUrl(containerName, fileName, fileName);
    }

    private String generarSasVisualizacionDesdeUrl(String blobUrl) {
        String containerName = obtenerNombreContenedor(blobUrl);
        String fileName = obtenerNombreArchivo(blobUrl);

        if (containerName == null || fileName == null) {
            return blobUrl;
        }

        return azureBlobService.generarSasUrlVisualizacion(containerName, fileName);
    }

    private String obtenerNombreArchivo(String blobUrl) {
        String path = URI.create(blobUrl).getPath();
        int index = path.lastIndexOf('/');
        if (index < 0 || index == path.length() - 1) {
            return null;
        }

        String encodedName = path.substring(index + 1);
        return URLDecoder.decode(encodedName, StandardCharsets.UTF_8);
    }

    private String obtenerNombreContenedor(String blobUrl) {
        String path = URI.create(blobUrl).getPath();
        if (path == null || path.isBlank()) {
            return null;
        }

        String normalizado = path.startsWith("/") ? path.substring(1) : path;
        int index = normalizado.indexOf('/');
        if (index <= 0) {
            return null;
        }

        return normalizado.substring(0, index);
    }

    @PostMapping("/guardar")
    public String registerUser(@ModelAttribute RegistroDTO registroDTO, RedirectAttributes redirectAttributes, Model model) {
        
        System.out.println("ENTRA EN /GUARDAR");
        
        try {
            usuarioService.registrar(registroDTO);
            redirectAttributes.addFlashAttribute("mensajeRegistro", "Usuario registrado exitosamente.");
            model.addAttribute("registroDTO", new RegistroDTO()); // Limpiar formulario
            System.out.println("REGISTRO CORRECTO");
            return "redirect:/registro-login";
        } catch (RuntimeException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("registroDTO", registroDTO);
            e.printStackTrace();
            System.out.println("ERROR: " + e.getMessage());
            return "registro-login";
        }
    }
    
    @GetMapping("/pagPrincipalJuego")
    public String pagPrincipalJuego(HttpSession session, Model model) {
        Object usuarioNombre = session.getAttribute("usuarioNombre");
        model.addAttribute("usuarioNombre", usuarioNombre);
        return "pagPrincipalJuego";
    }

    @GetMapping("/valoracion-inicial")
    public String valoracionInicial(HttpSession session, Model model) {
        model.addAttribute("usuarioNombre", session.getAttribute("usuarioNombre"));
        return "valoracion-inicial";
    }

    @PostMapping("/valoracion-inicial")
    public String procesarValoracionInicial(@RequestParam String nombre,
                                           @RequestParam String lesion,
                                           @RequestParam String fechaLesion,
                                           @RequestParam String nivelDolor,
                                           @RequestParam String deporte,
                                           @RequestParam String objetivo,
                                           @RequestParam(required = false) String observaciones,
                                           HttpSession session,
                                           Model model) {

        ValoracionInicial valoracion = new ValoracionInicial();
        valoracion.setNombre(nombre);
        valoracion.setLesion(lesion);
        valoracion.setFechaLesion(java.time.LocalDate.parse(fechaLesion));
        valoracion.setNivelDolor(nivelDolor);
        valoracion.setDeporte(deporte);
        valoracion.setObjetivo(objetivo);
        valoracion.setObservaciones(observaciones);

        Object usuarioNombre = session.getAttribute("usuarioNombre");
        if (usuarioNombre != null) {
            Usuario usuario = usuarioService.findByUsername(usuarioNombre.toString());
            valoracion.setUsuario(usuario);
        }

        valoracionInicialRepository.save(valoracion);

        model.addAttribute("usuarioNombre", usuarioNombre);
        model.addAttribute("nombre", nombre);
        model.addAttribute("lesion", lesion);
        model.addAttribute("fechaLesion", fechaLesion);
        model.addAttribute("nivelDolor", nivelDolor);
        model.addAttribute("deporte", deporte);
        model.addAttribute("objetivo", objetivo);
        model.addAttribute("observaciones", observaciones);
        model.addAttribute("valoracionResumen",
                "Valoración guardada correctamente. En esta fase se recomienda revisar dolor, tolerancia a la carga y objetivos de retorno antes de avanzar al plan por fases.");

        return "valoracion-inicial";
    }

    @GetMapping("/plan-fases")
    public String planFases(HttpSession session, Model model) {
        model.addAttribute("usuarioNombre", session.getAttribute("usuarioNombre"));
        return "plan-fases";
    }

    @GetMapping("/biblioteca-ejercicios")
    public String bibliotecaEjercicios(HttpSession session, Model model) {
        model.addAttribute("usuarioNombre", session.getAttribute("usuarioNombre"));
        return "biblioteca-ejercicios";
    }
    
	
	  @PostMapping("/login-success") 
	  public String loginSuccess(HttpSession session, Principal principal) { 
		  session.setAttribute("usuarioNombre", principal.getName()); 
		  return "redirect:/pagPrincipalJuego"; 
	  }
	 
	
	  @PostMapping("/modificar")
	  public String modificar(@ModelAttribute ModificarDTO modificarDTO,
	                          @AuthenticationPrincipal CustomUserDetails userDetails,
	                          RedirectAttributes redirectAttributes,
	                          HttpSession session) {
	
	      try {
	          usuarioService.modificar(userDetails.getUsername(), modificarDTO);
	
	          session.invalidate();
	
	          redirectAttributes.addFlashAttribute("mensaje",
	              "Perfil actualizado correctamente. Por seguridad, inicia sesión de nuevo.");
	
	          return "redirect:/registro-login";
	
	      } catch (RuntimeException e) {
	
	          redirectAttributes.addFlashAttribute("errorModificar", e.getMessage());
	          return "redirect:/perfil";
	      }
	  }

    
    @PostMapping("/eliminar")
    public String eliminar(@ModelAttribute EliminarDTO eliminarDTO,
                           @AuthenticationPrincipal CustomUserDetails userDetails,
                           RedirectAttributes redirectAttributes,
                           HttpSession session) {

        try {
            usuarioService.eliminarUsuario(eliminarDTO, userDetails.getUsername());

            session.invalidate();

            redirectAttributes.addFlashAttribute("mensajeEliminacion",
                    "Tu cuenta ha sido eliminada correctamente.");

            return "redirect:/registro-login";

        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorEliminar", e.getMessage());
            return "redirect:/perfil";
        }
    }
    
    @GetMapping("/reset-password")
    public String mostrarFormularioReset(@RequestParam("token") String tokenRaw, Model model) {

        // Si accidentalmente llega "/reset-password?token=xxxx"
        String token = tokenRaw;

        if (tokenRaw.contains("token=")) {
            token = tokenRaw.substring(tokenRaw.indexOf("token=") + 6);
        }

        System.out.println("TOKEN LIMPIO EN GET: " + token);

        model.addAttribute("token", token);
        return "reset-password";
    }
    
    @PostMapping("/reset-password")
    public String procesarReset(@RequestParam("token") String token,
                                @RequestParam("password") String password,
                                @RequestParam("password2") String password2,
                                RedirectAttributes redirectAttributes) {

    	System.out.println(">>> SE EJECUTÓ POST /reset-password");
        System.out.println(">>> TOKEN RECIBIDO: [" + token + "]");
        
        if (token.contains("token=")) {
            token = token.substring(token.indexOf("token=") + 6);
        }
        try {
            if (!password.equals(password2)) {
                redirectAttributes.addFlashAttribute("errorReset", "Las contraseñas no coinciden.");
                return "redirect:/reset-password?token=" + token;
            }

            usuarioService.restablecerContrasena(token, password);

            redirectAttributes.addFlashAttribute("mensajeExito",
                    "Tu contraseña ha sido actualizada correctamente.");
            return "redirect:/registro-login";

        } catch (RuntimeException e) {
        	e.printStackTrace();
            redirectAttributes.addFlashAttribute("errorReset", e.getMessage());
            return "redirect:/reset-password?token=" + token;
        }
    }
    
    @GetMapping("/forgot-password")
    public String mostrarFormularioForgotPassword() {
        return "forgot-password"; // tu página HTML con el form
    }
    
    @PostMapping("/forgot-password")
    public String forgotPassword(@RequestParam("correo") String correo,
                                 RedirectAttributes redirectAttributes) {
    	System.out.println(">>> ENTRO EN forgot-password con correo: " + correo);
        try {
            usuarioService.enviarCorreoRecuperacion(correo);
            redirectAttributes.addFlashAttribute("mensajeCorreo",
                    "Se ha enviado un enlace de recuperación a tu correo.");
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorCorreo", e.getMessage());
        }
        return "redirect:/registro-login";
    }
    
    @GetMapping("/admin/subir-producto")
    public String subirProducto(HttpSession session, Model model) {
        Object usuarioNombre = session.getAttribute("usuarioNombre");
        model.addAttribute("usuarioNombre", usuarioNombre);
        return "admin/subir-producto";
    }

}
