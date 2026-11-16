package com.dliciasfastfood.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.dliciasfastfood.services.CorreoPlantilla.Correo;

import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Service
public class EmailService {

    private static final Logger LOG = LoggerFactory.getLogger(EmailService.class);
    private static final ClassPathResource LOGO = new ClassPathResource("email/logo.png");

    private final JavaMailSender mailSender;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    // Con Resend el usuario SMTP es la palabra "resend", así que el remitente se configura aparte.
    // Debe ser una dirección de un dominio verificado en Resend, por ejemplo: D'licias Fast Food <pedidos@tudominio.pe>
    @Value("${app.mail.from}")
    private String remitente;

    @Value("${spring.mail.host:}")
    private String servidorSmtp;

    @Value("${spring.mail.username:}")
    private String usuarioSmtp;

    @Value("${spring.mail.password:}")
    private String claveSmtp;

    // Muestra al arrancar qué configuración de correo se cargó, sin revelar la clave completa.
    @PostConstruct
    void registrarConfiguracion() {
        String clave = claveSmtp == null || claveSmtp.isBlank()
                ? "(vacía)"
                : claveSmtp.substring(0, Math.min(3, claveSmtp.length())) + "…(" + claveSmtp.length() + " caracteres)";
        LOG.info("Correo SMTP: servidor={}, usuario={}, clave={}, remitente={}", servidorSmtp, usuarioSmtp, clave, remitente);
    }

    /** Envía el correo en este mismo hilo. Lanza una excepción si no se pudo enviar. */
    public void enviar(String destinatario, Correo correo) {
        mailSender.send(construir(destinatario, correo, null, null));
    }

    /** Envía el correo en segundo plano, sin hacer esperar al usuario. Un fallo solo queda registrado en el log. */
    @Async
    public void enviarEnSegundoPlano(String destinatario, Correo correo) {
        try {
            mailSender.send(construir(destinatario, correo, null, null));
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el correo ({}: {}).", e.getClass().getSimpleName(), e.getMessage());
        }
    }

    /** Envía el correo con un adjunto en segundo plano. Un fallo solo queda registrado en el log. */
    @Async
    public void enviarConAdjunto(String destinatario, Correo correo, byte[] adjunto, String nombreAdjunto) {
        try {
            mailSender.send(construir(destinatario, correo, adjunto, nombreAdjunto));
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el correo con adjunto ({}: {}).", e.getClass().getSimpleName(), e.getMessage());
        }
    }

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
