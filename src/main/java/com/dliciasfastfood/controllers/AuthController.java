package com.dliciasfastfood.controllers;

import com.dliciasfastfood.services.OtpService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String MENSAJE = "mensaje";

    private final OtpService otpService;

    public AuthController(OtpService otpService) {
        this.otpService = otpService;
    }

    @PostMapping("/recuperar-contrasena")
    public ResponseEntity<Map<String, String>> forgotPassword(@RequestBody Map<String, String> request) {
        String correo = request.get("correo");
        if (correo == null || correo.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of(MENSAJE, "Ingresa tu correo."));
        }

        try {
            // Misma respuesta exista o no la cuenta: así nadie puede averiguar qué correos están registrados.
            otpService.generarYEnviarOtp(correo);
            return ResponseEntity.ok(Map.of(MENSAJE, "Si el correo está registrado, te enviamos un código de 6 dígitos."));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of(MENSAJE, "No se pudo enviar el correo. Verifica la configuración del servidor."));
        }
    }

    @PostMapping("/validar-codigo")
    public ResponseEntity<Map<String, String>> validateOtp(@RequestBody Map<String, String> request) {
        boolean valido = otpService.validarOtp(request.get("correo"), request.get("token"));

        if (valido) {
            return ResponseEntity.ok(Map.of(MENSAJE, "Código válido. Puede proceder a cambiar la contraseña."));
        }
        return ResponseEntity.badRequest().body(Map.of(MENSAJE, "Código inválido o expirado."));
    }

    @PostMapping("/cambiar-contrasena")
    public ResponseEntity<Map<String, String>> resetPassword(@RequestBody Map<String, String> request) {
        boolean cambiado = otpService.restablecerContrasena(request.get("correo"), request.get("token"),
                request.get("nuevaContrasena"));

        if (cambiado) {
            return ResponseEntity.ok(Map.of(MENSAJE, "Contraseña actualizada exitosamente."));
        }
        return ResponseEntity.badRequest()
                .body(Map.of(MENSAJE, "No se pudo actualizar la contraseña. El código venció o no es válido; pide uno nuevo."));
    }
}
