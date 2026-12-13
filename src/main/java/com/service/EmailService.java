package com.service;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Service
public class EmailService {

    private static final Logger log =
            LoggerFactory.getLogger(EmailService.class);

    private static final String BREVO_URL =
            "https://api.brevo.com/v3/smtp/email";

    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${brevo.api.key}")
    private String apiKey;

    @Value("${brevo.sender.name}")
    private String senderName;

    @Value("${brevo.sender.email}")
    private String senderEmail;

    public void enviarCorreo(
            String destino,
            String asunto,
            String htmlContenido) {

        try {

            // Construir el contenido del correo
            Map<String, Object> body = Map.of(
                    "sender", Map.of(
                            "name", senderName.trim(),
                            "email", senderEmail.trim()
                    ),
                    "to", List.of(
                            Map.of("email", destino.trim())
                    ),
                    "subject", asunto,
                    "htmlContent", htmlContenido
            );

            // Configurar las cabeceras
            HttpHeaders headers = new HttpHeaders();

            headers.set("api-key", apiKey.trim());
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));

            // Construir la petición
            HttpEntity<Map<String, Object>> request =
                    new HttpEntity<>(body, headers);

            // Enviar a Brevo
            ResponseEntity<String> response =
                    restTemplate.postForEntity(
                            BREVO_URL,
                            request,
                            String.class
                    );

            log.info(
                    "Solicitud de correo aceptada por Brevo. HTTP {}",
                    response.getStatusCode().value()
            );

        } catch (HttpStatusCodeException e) {

            log.error(
                    "Brevo ha rechazado la petición. HTTP {}",
                    e.getStatusCode().value()
            );

            throw new IllegalStateException(
                    "No se pudo enviar el correo electrónico.",
                    e
            );

        } catch (RestClientException e) {

            log.error("Error de comunicación con Brevo.");

            throw new IllegalStateException(
                    "No se pudo conectar con el servicio de correo.",
                    e
            );
        }
    }
}