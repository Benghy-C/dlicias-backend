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

    public boolean generarYEnviarOtp(String correoCliente) {
        Optional<Cliente> clienteOpt = clienteRepository.findByCorreo(correoCliente);

        if (clienteOpt.isEmpty()) {
            return false;
        }
        Cliente cliente = clienteOpt.get();

        String token = String.format("%06d", RANDOM.nextInt(1_000_000));
        try {
            emailService.enviar(cliente.getCorreo(), CorreoPlantilla.codigoRecuperacion(cliente.getNombre(), token, 15));
            OtpToken otpToken = new OtpToken(token, cliente, 15);
            otpTokenRepository.save(otpToken);

            return true;
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el código de recuperación: {}", e.getClass().getSimpleName());
            throw new IllegalStateException("No se pudo enviar el correo de recuperación.", e);
        }
    }

    public boolean validarOtp(String tokenIngresado) {
        Optional<OtpToken> otpOpt = otpTokenRepository.findByToken(tokenIngresado);

        if (otpOpt.isPresent()) {
            OtpToken otp = otpOpt.get();
            if (otp.esValido()) {

                return true;
            }
        }
        return false;
    }

    public boolean restablecerContrasena(String token, String nuevaContrasena) {
        Optional<OtpToken> otpOpt = otpTokenRepository.findByToken(token);

        if (otpOpt.isPresent()) {
            OtpToken otp = otpOpt.get();
            if (otp.esValido()) {
                Cliente cliente = otp.getCliente();

                String contrasenaEncriptada = passwordEncoder.encode(nuevaContrasena);

                cliente.setContrasena(contrasenaEncriptada);

                clienteRepository.save(cliente);

                otp.setUsado(true);
                otpTokenRepository.save(otp);

                return true;
            }
        }
        return false;
    }
}
