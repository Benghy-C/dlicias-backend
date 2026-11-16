package com.dliciasfastfood.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dliciasfastfood.entities.Cliente;
import com.dliciasfastfood.entities.OtpToken;
import com.dliciasfastfood.repositories.ClienteRepository;
import com.dliciasfastfood.repositories.OtpTokenRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.security.SecureRandom;

@Service
public class OtpService {

    private static final Logger LOG = LoggerFactory.getLogger(OtpService.class);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final OtpTokenRepository otpTokenRepository;

    private final ClienteRepository clienteRepository;

    private final EmailService emailService;

    private final PasswordEncoder passwordEncoder;

    public OtpService(OtpTokenRepository otpTokenRepository,
            ClienteRepository clienteRepository,
            EmailService emailService,
            PasswordEncoder passwordEncoder) {
        this.otpTokenRepository = otpTokenRepository;
        this.clienteRepository = clienteRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
    }

    private static final int MAX_INTENTOS = 5;
    private static final int MINUTOS_VALIDEZ = 15;

    /**
     * Envía un código de 6 dígitos al correo. Se guarda cifrado (como una contraseña) y anula los códigos anteriores.
     * Devuelve false si el correo no está registrado (el controlador responde igual en ambos casos).
     */
    public boolean generarYEnviarOtp(String correoCliente) {
        Optional<Cliente> clienteOpt = clienteRepository.findByCorreo(correoCliente == null ? "" : correoCliente.trim());
        if (clienteOpt.isEmpty()) {
            return false;
        }
        Cliente cliente = clienteOpt.get();

        String codigo = String.format("%06d", RANDOM.nextInt(1_000_000));
        try {
            emailService.enviar(cliente.getCorreo(), CorreoPlantilla.codigoRecuperacion(cliente.getNombre(), codigo, MINUTOS_VALIDEZ));
            for (OtpToken anterior : otpTokenRepository.findByCliente(cliente)) {
                if (!Boolean.TRUE.equals(anterior.getUsado())) {
                    anterior.setUsado(true);
                    otpTokenRepository.save(anterior);
                }
            }
            otpTokenRepository.save(new OtpToken(passwordEncoder.encode(codigo), cliente, MINUTOS_VALIDEZ));
            return true;
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el código de recuperación: {}", e.getClass().getSimpleName());
            throw new IllegalStateException("No se pudo enviar el correo de recuperación.", e);
        }
    }

    /** Comprueba el código del correo indicado. Cada error suma un intento; con 5 errores el código se anula. */
    public boolean validarOtp(String correo, String codigo) {
        return codigoVigente(correo, codigo).isPresent();
    }

    public boolean restablecerContrasena(String correo, String codigo, String nuevaContrasena) {
        if (nuevaContrasena == null || nuevaContrasena.length() < 8) {
            return false;
        }
        Optional<OtpToken> otpOpt = codigoVigente(correo, codigo);
        if (otpOpt.isEmpty()) {
            return false;
        }
        OtpToken otp = otpOpt.get();
        Cliente cliente = otp.getCliente();
        cliente.setContrasena(passwordEncoder.encode(nuevaContrasena));
        clienteRepository.save(cliente);
        otp.setUsado(true);
        otpTokenRepository.save(otp);
        return true;
    }

    private Optional<OtpToken> codigoVigente(String correo, String codigo) {
        if (correo == null || codigo == null || !codigo.matches("\\d{6}")) {
            return Optional.empty();
        }
        Optional<Cliente> cliente = clienteRepository.findByCorreo(correo.trim());
        if (cliente.isEmpty()) {
            return Optional.empty();
        }
        Optional<OtpToken> ultimo = otpTokenRepository.findByCliente(cliente.get()).stream()
                .filter(t -> !Boolean.TRUE.equals(t.getUsado()) && t.esValido())
                .max(java.util.Comparator.comparing(OtpToken::getFechaExpiracion));
        if (ultimo.isEmpty()) {
            return Optional.empty();
        }
        OtpToken otp = ultimo.get();
        if (otp.getIntentos() >= MAX_INTENTOS) {
            return Optional.empty();
        }
        if (!passwordEncoder.matches(codigo, otp.getToken())) {
            otp.setIntentos(otp.getIntentos() + 1);
            if (otp.getIntentos() >= MAX_INTENTOS) {
                otp.setUsado(true);
            }
            otpTokenRepository.save(otp);
            return Optional.empty();
        }
        return Optional.of(otp);
    }
}
