package com.service;

import com.DTOs.EliminarDTO;
import com.DTOs.ModificarDTO;
import com.DTOs.RegistroDTO;
import com.model.ERole;
import com.model.PasswordResetToken;
import com.model.Role;
import com.model.Usuario;
import com.repository.PasswordResetTokenRepository;
import com.repository.RoleRepository;
import com.repository.UsuarioRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.url.base}")
    private String baseUrl;

    @Autowired private PasswordResetTokenRepository tokenRepository;

    @Autowired private EmailService emailService;

    @Autowired
    public UsuarioService(
            UsuarioRepository usuarioRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Usuario registrar(RegistroDTO dto) {
        if (usuarioRepository.existsByCorreo(dto.getCorreo())) {
            throw new RuntimeException("El correo ya está registrado");
        }
        if (usuarioRepository.existsByUsername(dto.getUsername())) {
            throw new RuntimeException("El nombre de usuario ya existe");
        }
        if (!isPasswordStrong(dto.getPassword())) {
            throw new RuntimeException(
                    "La contraseña debe tener al menos 8 caracteres, una mayúscula, una minúscula,"
                        + " un número y un carácter especial");
        }

        Role rolUsuario =
                roleRepository
                        .findByName(ERole.USER)
                        .orElseThrow(() -> new RuntimeException("Rol USER no encontrado"));

        Usuario u =
                Usuario.builder()
                        .username(dto.getUsername())
                        .correo(dto.getCorreo())
                        .password(passwordEncoder.encode(dto.getPassword()))
                        .roles(new java.util.HashSet<>(java.util.List.of(rolUsuario))) // mutable
                        .build();

        return usuarioRepository.save(u);
    }

    @Transactional
    public void modificar(String usernameActual, ModificarDTO dto) {

        Usuario usuario =
                usuarioRepository
                        .findByUsername(usernameActual)
                        .orElseThrow(() -> new RuntimeException("Usuario no encontrado."));

        // Validar username si lo cambia
        if (!usuario.getUsername().equals(dto.getUsername())
                && usuarioRepository.existsByUsername(dto.getUsername())) {
            throw new RuntimeException("El nombre de usuario ya existe.");
        }

        // Validar correo si lo cambia
        if (!usuario.getCorreo().equals(dto.getCorreo())
                && usuarioRepository.existsByCorreo(dto.getCorreo())) {
            throw new RuntimeException("El correo ya está registrado.");
        }

        // Validar contraseña actual
        if (!passwordEncoder.matches(dto.getPasswordActual(), usuario.getPassword())) {
            throw new RuntimeException("La contraseña actual es incorrecta.");
        }

        // Validar coincidencia de nueva contraseña
        if (!dto.getPasswordNueva().equals(dto.getPasswordNueva2())) {
            throw new RuntimeException("Las nuevas contraseñas no coinciden.");
        }

        // Validar fortaleza de la nueva contraseña
        if (!isPasswordStrong(dto.getPasswordNueva())) {
            throw new RuntimeException("La nueva contraseña no cumple los requisitos.");
        }

        // Aplicar cambios
        usuario.setUsername(dto.getUsername());
        usuario.setCorreo(dto.getCorreo());
        usuario.setPassword(passwordEncoder.encode(dto.getPasswordNueva()));
        tokenRepository.deleteByUsuario(usuario);
    }

    @Transactional
    public void eliminarUsuario(EliminarDTO dto, String usernameAutenticado) {

        // Verificar que el usuario autenticado está intentando borrarse a sí mismo
        if (!dto.getUsername().equals(usernameAutenticado)) {
            throw new RuntimeException("No puedes eliminar otro usuario.");
        }

        Usuario usuario =
                usuarioRepository
                        .findByUsername(usernameAutenticado)
                        .orElseThrow(() -> new RuntimeException("Usuario no encontrado."));

        // Verificar contraseña
        if (!passwordEncoder.matches(dto.getContrasenaIngresada(), usuario.getPassword())) {
            throw new RuntimeException("Contraseña incorrecta.");
        }

        tokenRepository.deleteByUsuario(usuario);
        usuarioRepository.delete(usuario);
    }

    private boolean isPasswordStrong(String password) {
        return password.matches(
                "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{8,}$");
    }

    public void enviarCorreoRecuperacion(String correo) {

        Optional<Usuario> usuarioOpt = usuarioRepository.findByCorreo(correo.trim());

        // Evitar revelar si el correo está registrado
        if (usuarioOpt.isEmpty()) {
            return;
        }

        Usuario usuario = usuarioOpt.get();

        // Eliminar el token anterior
        tokenRepository.findByUsuario(usuario).ifPresent(tokenRepository::delete);

        // Generar nuevo token
        String token = UUID.randomUUID().toString();

        PasswordResetToken resetToken =
                PasswordResetToken.builder()
                        .token(token)
                        .usuario(usuario)
                        .expiresAt(LocalDateTime.now().plusMinutes(30))
                        .build();

        tokenRepository.save(resetToken);

        // Generar enlace de recuperación
        String enlace =
                UriComponentsBuilder.fromUriString(baseUrl.trim())
                        .pathSegment("reset-password")
                        .queryParam("token", "{token}")
                        .encode()
                        .buildAndExpand(token)
                        .toUriString();

        // Personalizar el correo
        String nombreUsuario = HtmlUtils.htmlEscape(usuario.getUsername());

        String enlaceSeguro = HtmlUtils.htmlEscape(enlace);

        // Plantilla HTML MuniTech
        String html =
                """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport"
                        content="width=device-width, initial-scale=1.0">
                    <title>Recuperación de contraseña</title>
                </head>

                <body style="margin:0;
                            padding:30px 12px;
                            background-color:#0b0b0f;
                            font-family:Arial,sans-serif;">

                    <div style="max-width:560px;
                                margin:0 auto;
                                background-color:#19191d;
                                border:1px solid #59451f;
                                border-radius:22px;
                                padding:32px;">

                        <!-- CABECERA -->
                        <div style="text-align:center;
                                    margin-bottom:28px;">

                            <h1 style="color:#ffbe45;
                                    font-size:30px;
                                    letter-spacing:2px;
                                    margin:0;">
                                MuniTech
                            </h1>

                            <p style="color:#aaaaaa;
                                    font-size:13px;
                                    margin-top:8px;">
                                Tecnología · Informática · Aprendizaje
                            </p>

                        </div>

                        <div style="height:1px;
                                    background-color:#59451f;
                                    margin-bottom:28px;">
                        </div>

                        <!-- TÍTULO -->
                        <h2 style="color:#ffffff;
                                font-size:23px;
                                text-align:center;
                                margin-bottom:25px;">
                            🔐 Recupera tu contraseña
                        </h2>

                        <!-- MENSAJE -->
                        <p style="color:#e4e4e4;
                                font-size:16px;
                                line-height:1.7;">
                            Hola, <strong style="color:#ffcf71;">%s</strong>.
                        </p>

                        <p style="color:#d0d0d0;
                                font-size:15px;
                                line-height:1.7;">

                            Hemos recibido una solicitud para restablecer
                            la contraseña de tu cuenta de MuniTech.

                            Pulsa el siguiente botón para crear
                            una nueva contraseña.

                        </p>

                        <!-- BOTÓN -->
                        <div style="text-align:center;
                                    margin:32px 0;">

                            <a href="%s"
                            style="display:inline-block;
                                    background-color:#ffbe45;
                                    color:#111111;
                                    padding:16px 26px;
                                    border-radius:12px;
                                    text-decoration:none;
                                    font-size:16px;
                                    font-weight:bold;">

                                Restablecer contraseña

                            </a>

                        </div>

                        <!-- CADUCIDAD -->
                        <div style="background-color:#302718;
                                    border:1px solid #70531e;
                                    border-radius:12px;
                                    padding:15px;
                                    text-align:center;">

                            <p style="color:#ffcf71;
                                    font-size:14px;
                                    margin:0;">

                                ⏳ Este enlace caduca en 30 minutos
                                y solo puede utilizarse una vez.

                            </p>

                        </div>

                        <!-- SEGURIDAD -->
                        <p style="color:#b5b5b5;
                                font-size:14px;
                                line-height:1.7;
                                margin-top:25px;">

                            Si no has solicitado este cambio,
                            puedes ignorar este correo.
                            Tu contraseña seguirá siendo la misma.

                        </p>

                        <div style="height:1px;
                                    background-color:#383838;
                                    margin:25px 0;">
                        </div>

                        <!-- PIE DE CORREO -->
                        <div style="text-align:center;">

                            <p style="color:#ffbe45;
                                    font-size:15px;
                                    font-weight:bold;
                                    margin:0;">
                                MuniTech
                            </p>

                            <p style="color:#999999;
                                    font-size:12px;
                                    line-height:1.6;">

                                Aprende tecnología a tu ritmo.
                                <br>
                                Plataforma desarrollada por A. Munilla.

                            </p>

                        </div>

                    </div>

                </body>
                </html>
                """
                        .formatted(nombreUsuario, enlaceSeguro);

        // Enviar correo mediante Brevo
        emailService.enviarCorreo(
                usuario.getCorreo(), "MuniTech | Recuperación de contraseña", html);
    }

    @Transactional
    public void restablecerContrasena(String token, String nuevaPassword) {

        PasswordResetToken resetToken =
                tokenRepository
                        .findByToken(token)
                        .orElseThrow(() -> new RuntimeException("Token inválido"));

        if (resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("Token expirado");
        }

        // ✔ Validar fortaleza de la nueva contraseña
        if (!isPasswordStrong(nuevaPassword)) {
            throw new RuntimeException(
                    "La contraseña debe tener al menos 8 caracteres, una mayúscula, "
                            + "una minúscula, un número y un carácter especial.");
        }

        Usuario usuario = resetToken.getUsuario();
        usuario.setPassword(passwordEncoder.encode(nuevaPassword));

        usuarioRepository.save(usuario);
        tokenRepository.delete(resetToken);
    }
}
