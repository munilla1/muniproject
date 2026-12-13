package com.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

@Service
public class EmailService {

    private static final String BREVO_URL = "https://api.brevo.com/v3/smtp/email";

    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${BREVO_API_KEY}")
    private String apiKey;

    @Value("${email.sender.name:Munitech}")
    private String senderName;

    @Value("${email.sender.address:alvaromunillagamo@gmail.com}")
    private String senderAddress;

    public void enviarCorreo(String destino, String asunto, String htmlContenido) {

        try {
            System.out.println(">>> Enviando correo a: " + destino);

            // Construcción del JSON que Brevo espera
            Map<String, Object> body = new HashMap<>();

            body.put("sender", Map.of(
                    "name", senderName,
                    "email", senderAddress
            ));

            body.put("to", List.of(
                    Map.of("email", destino)
            ));

            body.put("subject", asunto);
            body.put("htmlContent", htmlContenido);

            // Headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("api-key", apiKey);
            headers.setContentType(MediaType.APPLICATION_JSON);

            // Request
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(BREVO_URL, request, String.class);

            System.out.println(">>> CORREO ENVIADO CORRECTAMENTE (Brevo API)");
            System.out.println("Respuesta Brevo: " + response.getBody());

        } catch (HttpStatusCodeException e) {
            System.out.println(">>> ERROR AL ENVIAR CORREO (Brevo API)");
            System.out.println("Status: " + e.getStatusCode());
            System.out.println("Body: " + e.getResponseBodyAsString());
            throw new IllegalStateException("No se pudo enviar el correo. Revisa API key y remitente verificado en Brevo.", e);
        } catch (Exception e) {
            System.out.println(">>> ERROR AL ENVIAR CORREO (Brevo API)");
            e.printStackTrace();
            throw new IllegalStateException("No se pudo enviar el correo por un error inesperado.", e);
        }
    }
}
