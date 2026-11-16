package com.dliciasfastfood.integration;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.dliciasfastfood.services.FacturaService;
import com.dliciasfastfood.integrations.NiubizClient;
import com.dliciasfastfood.services.CoberturaEntregaService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.payments.niubiz-enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("local")
@ExtendWith(OutputCaptureExtension.class)
class FlujosBackendIntegrationTest {
    private static final String CLAVE_DEMO = "integration-demo-only";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        String url = System.getenv("DLICIAS_TEST_DATABASE_URL");
        if (url == null || !url.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost):\\d+/dlicias_(?:ci|test)")) {
            throw new IllegalStateException("Usa DLICIAS_TEST_DATABASE_URL con una base local exclusiva dlicias_ci o dlicias_test");
        }
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.username", () -> System.getenv().getOrDefault("DLICIAS_TEST_DATABASE_USER", "dlicias"));
        properties.add("spring.datasource.password", () -> System.getenv().getOrDefault("DLICIAS_TEST_DATABASE_PASSWORD", "dlicias-local-only"));
        properties.add("DLICIAS_DEMO_PASSWORD", () -> CLAVE_DEMO);
    }

    @Autowired MockMvc http;
    @Autowired JdbcTemplate jdbc;
    @Autowired tools.jackson.databind.ObjectMapper json;
    @MockitoBean FacturaService factura;
    @MockitoBean NiubizClient niubiz;
    @MockitoBean CoberturaEntregaService cobertura;
    @Autowired com.dliciasfastfood.security.TokenUtils tokens;

    @BeforeEach
    void simularCobertura() {
        when(cobertura.consultar(any(), any())).thenReturn(new CoberturaEntregaService.Resultado(true, 1000));
    }

    @Test
    void pedidoDeMostradorPasaPorCocinaYCajaSinDuplicarElCobro() throws Exception {
        int stock = stock();
        http.perform(get("/ready")).andExpect(status().isOk());
        http.perform(options("/productos").header("Origin", "https://otra-app.vercel.app")
                .header("Access-Control-Request-Method", "GET")).andExpect(status().isForbidden());
        http.perform(options("/productos").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "GET")).andExpect(status().isOk());
        http.perform(options("/api/auth/validar-codigo").header("Origin", "https://otra-app.vercel.app")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
        http.perform(options("/api/auth/validar-codigo").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isOk());
        http.perform(post("/api/auth/recuperar-contrasena").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").isString());
        http.perform(post("/api/auth/recuperar-contrasena").contentType("application/json")
                .content("{\"correo\":\"sin-cuenta@test.invalid\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.mensaje").isString());

        String login = http.perform(post("/empleados/login").contentType("application/json")
                .content("""
                        {"usuarioLogin":"gerente-demo","contrasenaHash":"%s"}
                        """.formatted(CLAVE_DEMO)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        http.perform(get("/empleados").header("Authorization", "Bearer " + json.readTree(login).get("token").asString("")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].contrasenaHash").doesNotExist());

        http.perform(get("/pedidos/chef")).andExpect(status().isUnauthorized());
        http.perform(delete("/productos/borrar/1")).andExpect(status().isUnauthorized());
        String gerente = "Bearer " + json.readTree(login).get("token").asString("");
        int pedido = crearPedido(1, 1, gerente);
        http.perform(get("/pedidos/buscar/{pedido}", pedido).header("Authorization", gerente))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detalles[0].cantidad").value(2));
        http.perform(get("/pedidos/chef").header("Authorization", gerente)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + pedido + ")]").isNotEmpty());
        http.perform(put("/pedidos/cambiarEstado/{pedido}/2", pedido).header("Authorization", gerente)).andExpect(status().isOk());
        http.perform(put("/pedidos/cambiarEstado/{pedido}/3", pedido).header("Authorization", gerente)).andExpect(status().isOk());

        String pago = """
                {"pedido":{"id":%d},"tipoPago":{"id":1},"tipoComprobante":{"id":1}}
                """.formatted(pedido);
        for (int i = 0; i < 2; i++) {
            http.perform(post("/pagos/crear").header("Authorization", gerente).contentType("application/json").content(pago))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.monto").value(20));
        }
        http.perform(put("/pedidos/completar/{pedido}", pedido).header("Authorization", gerente)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado.id").value(5));
        assertThat(pagos(pedido)).isEqualTo(1);
        http.perform(get("/pagos/porPedido/{pedido}", pedido).header("Authorization", gerente))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].pedido.detalles[0].cantidad").value(2));
        assertThat(stock()).isEqualTo(stock - 2);
        String fecha = LocalDate.now(ZoneId.systemDefault()).toString();
        for (String ruta : List.of("/pedidos/ProMV", "/pedidos/ProMenV")) {
            http.perform(get(ruta).header("Authorization", gerente)
                    .param("fechaInicio", fecha).param("fechaFin", fecha))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].cantidad").value(2));
        }
    }

    @Test
    void directorioDeEmpleadosEsAdministrativoYCadaEmpleadoCierraSuSesion() throws Exception {
        var gerenteId = jdbc.queryForObject(
                "select id_empleado from empleado where usuario_login = 'gerente-demo'", Integer.class);
        var chefId = jdbc.queryForObject(
                "select id_empleado from empleado where usuario_login = 'chef-demo'", Integer.class);
        String chef = "Bearer " + tokens.generarToken("Chef", "chef-demo", "Chef", chefId);

        http.perform(get("/empleados")).andExpect(status().isUnauthorized());
        http.perform(get("/empleados").header("Authorization", chef)).andExpect(status().isForbidden());
        http.perform(get("/roles/codigorol/4").header("Authorization", chef)).andExpect(status().isForbidden());
        http.perform(post("/empleados/logout/{id}", gerenteId).header("Authorization", chef))
                .andExpect(status().isForbidden());
        http.perform(post("/empleados/logout/{id}", chefId)
                .cookie(new Cookie("JSESSIONID", "sesion-ajena")).header("Authorization", chef))
                .andExpect(status().isOk());
    }

    @Test
    void exigeCsrfParaEscriturasConCookiesSinBearerValidado() throws Exception {
        Cookie cookie = new Cookie("JSESSIONID", "sesion-ajena");
        http.perform(delete("/productos/borrar/1")).andExpect(status().isUnauthorized());
        http.perform(delete("/productos/borrar/1").cookie(cookie)).andExpect(status().isForbidden());
        http.perform(delete("/productos/borrar/1").cookie(cookie).header("Authorization", "Bearer invalido"))
                .andExpect(status().isForbidden());
        http.perform(post("/api/auth/recuperar-contrasena").cookie(cookie).header("Origin", "http://localhost:4200")
                .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").isString());
        http.perform(post("/api/auth/recuperar-contrasena").cookie(cookie).header("Origin", "https://otra-app.vercel.app")
                .contentType("text/plain").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void guardaSoloLosCamposPermitidosDelEmpleado() throws Exception {
        String gerente = "Bearer " + tokens.generarToken("Gerente", "gerente-demo", "Administrador", 2);
        String creado = http.perform(post("/empleados/crear").header("Authorization", gerente)
                .contentType("application/json").content("""
                        {"idEmpleado":1,"nombre":"Control","apellido":"DTO","usuarioLogin":"empleado-dto",
                         "contrasenaHash":"PruebaLocal1234","rol":{"idRol":4,"nombreRol":"Administrador"},
                         "estado":{"idEstadoEmpleado":1}}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol.nombreRol").value("Chef"))
                .andExpect(jsonPath("$.estado.idEstadoEmpleado").value(2))
                .andExpect(jsonPath("$.contrasenaHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        int id = json.readTree(creado).get("idEmpleado").asInt();
        assertThat(id).isNotEqualTo(1);

        http.perform(put("/empleados/actualizarempleado/{id}", id).header("Authorization", gerente)
                .contentType("application/json").content("""
                        {"idEmpleado":1,"nombre":"Control actualizado","apellido":"DTO","usuarioLogin":"empleado-dto",
                         "contrasenaHash":"","rol":{"idRol":5},"estado":{"idEstadoEmpleado":1}}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idEmpleado").value(id))
                .andExpect(jsonPath("$.rol.nombreRol").value("Cajero"))
                .andExpect(jsonPath("$.estado.idEstadoEmpleado").value(2));

        http.perform(post("/empleados/login").contentType("application/json").content("""
                {"usuarioLogin":"empleado-dto","contrasenaHash":"PruebaLocal1234"}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("Cajero"));
    }

    @Test
    void reintentarConfirmacionNiubizConElMismoTokenNoReemiteComprobante(CapturedOutput logs) throws Exception {
        int cliente = jdbc.queryForObject("""
                INSERT INTO cliente (nombre, apellido, direccion, telefono, numero_documento, correo, contrasena, id_tipodocumento)
                VALUES ('Cliente', 'Prueba', 'Prueba', 0, '99999999', 'integration-' || gen_random_uuid() || '@test.invalid', '!', 1)
                RETURNING id_cliente
                """, Integer.class);
        int stock = stock();
        String token = "Bearer " + tokens.generarToken("Cliente", "integration@test.invalid", "CLIENTE", cliente);
        when(niubiz.disponible()).thenReturn(true);
        int pedido = crearPedido(cliente, 2, token);
        assertThat(jdbc.queryForObject("SELECT latitud_entrega FROM pedido WHERE id_pedido=?",
                Double.class, pedido)).isEqualTo(-9.93);
        assertThat(jdbc.queryForObject("SELECT longitud_entrega FROM pedido WHERE id_pedido=?",
                Double.class, pedido)).isEqualTo(-76.24);
        http.perform(get("/pedidos/historial/1").header("Authorization", token))
                .andExpect(status().isForbidden());
        String confirmacion = """
                {"idPedido":%d,"transactionToken":"token-simulado"}
                """.formatted(pedido);
        var monto = new java.math.BigDecimal("20.00");
        when(niubiz.autorizar(pedido, monto, "token-rechazado"))
                .thenThrow(new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.BAD_GATEWAY));
        http.perform(post("/pagos/niubiz/finalizar").cookie(new Cookie("JSESSIONID", "sesion-ajena"))
                        .param("idPedidoPropio", String.valueOf(pedido))
                        .param("transactionToken", "token-rechazado"))
                .andExpect(redirectedUrl("http://localhost:4200/carrito?error=niubiz"));
        assertThat(jdbc.queryForObject("SELECT código_autorizacion FROM pago WHERE id_pedido=?",
                String.class, pedido)).isEqualTo("PENDIENTE_NIUBIZ");

        when(niubiz.autorizar(pedido, monto, "token-simulado")).thenReturn("transaccion-proveedor");
        for (int i = 0; i < 2; i++) {
            http.perform(post("/pagos/niubiz/confirmar").header("Authorization", token).contentType("application/json").content(confirmacion))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.codigoAutorizacion").value("APROBADO"))
                    .andExpect(jsonPath("$.numeroSeguimiento").value("transaccion-proveedor"));
        }
        verify(niubiz).autorizar(pedido, monto, "token-simulado");
        verify(factura).generarComprobante(any(), anyList(), eq(1), eq("Niubiz"));
        http.perform(get("/pedidos/historial/{cliente}", cliente).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].detalles[0].cantidad").value(2));
        assertThat(logs.getOut()).contains("pedido_creado", "pago_no_confirmado", "pedido_id=\"" + pedido + "\"")
                .doesNotContain("token-rechazado", "token-simulado", "transaccion-proveedor");
        assertThat(pagos(pedido)).isEqualTo(1);
        assertThat(stock()).isEqualTo(stock - 2);
    }

    private int crearPedido(int cliente, int tipoPago, String token) throws Exception {
        String body = """
                {"idCliente":%d,"idTipoPago":%d,"idTipoComprobante":1,"items":[{"idProducto":1,"cantidad":2}]}
                """.formatted(cliente, tipoPago);
        if (cliente != 1) {
            body = ((tools.jackson.databind.node.ObjectNode) json.readTree(body))
                    .put("direccionEntrega", "Jr. Prueba 100")
                    .put("referenciaEntrega", "Portón azul")
                    .put("latitudEntrega", -9.93)
                    .put("longitudEntrega", -76.24)
                    .toString();
        }
        String response = http.perform(post(cliente == 1 ? "/pedidos/crearMesero" : "/pedidos/crear").header("Authorization", token).contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asInt();
    }

    private int stock() {
        return jdbc.queryForObject("SELECT stock FROM producto WHERE id_producto=1", Integer.class);
    }

    private int pagos(int pedido) {
        return jdbc.queryForObject("SELECT count(*) FROM pago WHERE id_pedido=?", Integer.class, pedido);
    }
}
