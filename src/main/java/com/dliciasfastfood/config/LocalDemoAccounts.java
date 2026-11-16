package com.dliciasfastfood.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile("local")
public class LocalDemoAccounts {
    @Bean
    ApplicationRunner demoAccounts(JdbcTemplate jdbc, PasswordEncoder encoder,
            @Value("${DLICIAS_DEMO_PASSWORD:}") String password) {
        return args -> {
            if (password.isBlank()) {
                return;
            }
            if (password.length() < 12) {
                throw new IllegalArgumentException("DLICIAS_DEMO_PASSWORD debe tener al menos 12 caracteres");
            }
            String hash = encoder.encode(password);
            for (String[] account : new String[][] {
                    {"gerente", "2"}, {"mesero", "3"}, {"chef", "4"}, {"cajero", "5"}, {"delivery", "6"}
            }) {
                jdbc.update("""
                        INSERT INTO empleado (nombre, apellido, id_rol, usuario_login, contrasena_hash, id_estado)
                        VALUES (?, 'Demo', ?, ?, ?, 2)
                        ON CONFLICT (usuario_login) DO NOTHING
                        """, account[0], Integer.parseInt(account[1]), account[0] + "-demo", hash);
            }
        };
    }
}
