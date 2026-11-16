package com.dliciasfastfood.unit;

import com.dliciasfastfood.services.CoberturaEntregaService;

import static org.junit.jupiter.api.Assertions.*;

import tools.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class CoberturaEntregaServiceTest {
    @Test
    void aplicaLimiteSobreDistanciaPorCalles() throws Exception {
        verificarRespuesta(200, """
                {"code":"Ok","routes":[{"distance":5000}]}
                """, servicio -> assertTrue(servicio.consultar(-11.9593392, -77.0680394).disponible()));
        verificarRespuesta(200, """
                {"code":"Ok","routes":[{"distance":5000.1}]}
                """, servicio -> assertFalse(servicio.consultar(-11.9593392, -77.0680394).disponible()));
    }

    @Test
    void diferenciaRutaInexistenteDeServicioCaido() throws Exception {
        verificarRespuesta(400, """
                {"code":"NoSegment"}
                """, servicio -> assertFalse(servicio.consultar(-11.9593392, -77.0680394).disponible()));
        verificarRespuesta(503, "Fuera de servicio", servicio -> {
            var error = assertThrows(ResponseStatusException.class,
                    () -> servicio.consultar(-11.9593392, -77.0680394));
            assertEquals(503, error.getStatusCode().value());
        });
    }

    private void verificarRespuesta(int estado, String respuesta, java.util.function.Consumer<CoberturaEntregaService> verificar)
            throws Exception {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", solicitud -> {
            try (solicitud) {
                byte[] contenido = respuesta.getBytes(StandardCharsets.UTF_8);
                solicitud.getResponseHeaders().set("Content-Type", "application/json");
                solicitud.sendResponseHeaders(estado, contenido.length);
                solicitud.getResponseBody().write(contenido);
            }
        });
        servidor.start();
        try {
            verificar.accept(new CoberturaEntregaService("http://127.0.0.1:" + servidor.getAddress().getPort() + "/",
                    -11.9380064, -77.0649802, 5000, new ObjectMapper()));
        } finally {
            servidor.stop(0);
        }
    }
}
