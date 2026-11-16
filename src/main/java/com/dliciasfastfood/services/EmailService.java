package com.dliciasfastfood.services;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.dliciasfastfood.services.CorreoPlantilla.Correo;

import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Envía los correos de la aplicación.
 *
 * Con una clave de Resend (empieza con "re_") usa su API web por HTTPS. Así funciona también en Railway,
 * que bloquea el SMTP (puertos 25, 465, 587 y 2525) en sus planes Free, Trial y Hobby.
 * Con cualquier otra configuración usa SMTP como antes.
 */
@Service
public class EmailService {

    private static final Logger LOG = LoggerFactory.getLogger(EmailService.class);
    private static final ClassPathResource LOGO = new ClassPathResource("email/logo.png");
    private static final URI API_RESEND = URI.create("https://api.resend.com/emails");

    private final JavaMailSender mailSender;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    // Debe ser una dirección de un dominio verificado en Resend, por ejemplo: D'licias Fast Food <pedidos@tudominio.pe>
    @Value("${app.mail.from}")
    private String remitente;

    @Value("${spring.mail.host:}")
    private String servidorSmtp;

    @Value("${spring.mail.username:}")
    private String usuarioSmtp;

    // La misma clave sirve para SMTP y para la API de Resend. RESEND_API_KEY permite darla por separado.
    @Value("${RESEND_API_KEY:${spring.mail.password:}}")
    private String clave;

    private String logoBase64;

    // Muestra al arrancar qué configuración de correo se cargó, sin revelar la clave completa.
    @PostConstruct
    void registrarConfiguracion() {
        String claveVisible = clave == null || clave.isBlank()
                ? "(vacía)"
                : clave.substring(0, Math.min(3, clave.length())) + "…(" + clave.length() + " caracteres)";
        if (usaApiResend()) {
            LOG.info("Correo por la API de Resend (HTTPS): clave={}, remitente={}", claveVisible, remitente);
        } else {
            LOG.info("Correo SMTP: servidor={}, usuario={}, clave={}, remitente={}", servidorSmtp, usuarioSmtp, claveVisible, remitente);
        }
        if (LOGO.exists()) {
            try (InputStream entrada = LOGO.getInputStream()) {
                logoBase64 = Base64.getEncoder().encodeToString(entrada.readAllBytes());
            } catch (IOException e) {
                LOG.warn("No se pudo leer el logo de los correos ({}).", e.getMessage());
            }
        }
    }

    /** Envía el correo en este mismo hilo. Lanza una excepción si no se pudo enviar. */
    public void enviar(String destinatario, Correo correo) {
        despachar(destinatario, correo, null, null);
    }

    /** Envía el correo en segundo plano, sin hacer esperar al usuario. Un fallo solo queda registrado en el log. */
    @Async
    public void enviarEnSegundoPlano(String destinatario, Correo correo) {
        try {
            despachar(destinatario, correo, null, null);
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el correo ({}: {}).", e.getClass().getSimpleName(), e.getMessage());
        }
    }

    /** Envía el correo con un adjunto en segundo plano. Un fallo solo queda registrado en el log. */
    @Async
    public void enviarConAdjunto(String destinatario, Correo correo, byte[] adjunto, String nombreAdjunto) {
        try {
            despachar(destinatario, correo, adjunto, nombreAdjunto);
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el correo con adjunto ({}: {}).", e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private boolean usaApiResend() {
        return clave != null && clave.startsWith("re_");
    }

    private void despachar(String destinatario, Correo correo, byte[] adjunto, String nombreAdjunto) {
        if (usaApiResend()) {
            enviarPorApi(destinatario, correo, adjunto, nombreAdjunto);
        } else {
            mailSender.send(construir(destinatario, correo, adjunto, nombreAdjunto));
        }
    }

    // === API de Resend (HTTPS) ===

    private void enviarPorApi(String destinatario, Correo correo, byte[] adjunto, String nombreAdjunto) {
        List<String> adjuntos = new ArrayList<>();
        if (logoBase64 != null) {
            // content_id hace que el logo se muestre dentro del correo (src="cid:logo-dlicias").
            adjuntos.add("{\"filename\":\"logo.png\",\"content\":\"" + logoBase64 + "\",\"content_id\":"
                    + json(CorreoPlantilla.ID_LOGO) + "}");
        }
        if (adjunto != null && nombreAdjunto != null) {
            adjuntos.add("{\"filename\":" + json(nombreAdjunto) + ",\"content\":\""
                    + Base64.getEncoder().encodeToString(adjunto) + "\"}");
        }

        String cuerpo = "{\"from\":" + json(remitente)
                + ",\"to\":[" + json(destinatario) + "]"
                + ",\"subject\":" + json(correo.asunto())
                + ",\"html\":" + json(correo.html())
                + ",\"text\":" + json(correo.texto())
                + (adjuntos.isEmpty() ? "" : ",\"attachments\":[" + String.join(",", adjuntos) + "]")
                + "}";

        HttpRequest solicitud = HttpRequest.newBuilder(API_RESEND)
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + clave)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> respuesta = http.send(solicitud, HttpResponse.BodyHandlers.ofString());
            if (respuesta.statusCode() / 100 != 2) {
                throw new MailSendException("Resend respondió " + respuesta.statusCode() + ": " + respuesta.body());
            }
        } catch (IOException e) {
            throw new MailSendException("No se pudo conectar con Resend: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MailSendException("Envío de correo interrumpido.", e);
        }
    }

    /** Texto como cadena JSON, con las comillas y caracteres especiales escapados. */
    private static String json(String texto) {
        if (texto == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(texto.length() + 16).append('"');
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    // === SMTP (cuando no hay clave de Resend) ===

    private MimeMessage construir(String destinatario, Correo correo, byte[] adjunto, String nombreAdjunto) {
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8");
            helper.setFrom(remitente);
            helper.setTo(destinatario);
            helper.setSubject(correo.asunto());
            // Texto plano y HTML en el mismo correo: cada programa muestra la versión que soporta.
            helper.setText(correo.texto(), correo.html());
            if (LOGO.exists()) {
                helper.addInline(CorreoPlantilla.ID_LOGO, LOGO, "image/png");
            }
            if (adjunto != null && nombreAdjunto != null) {
                helper.addAttachment(nombreAdjunto, new ByteArrayResource(adjunto), "application/pdf");
            }
            return mensaje;
        } catch (MessagingException e) {
            throw new MailPreparationException("No se pudo preparar el correo.", e);
        }
    }
}
