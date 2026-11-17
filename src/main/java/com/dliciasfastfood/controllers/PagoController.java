package com.dliciasfastfood.controllers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dliciasfastfood.security.AccesoCliente;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.dliciasfastfood.integrations.NiubizClient;
import java.util.List;
import java.util.Map;

import com.dliciasfastfood.entities.Pago;
import com.dliciasfastfood.contracts.ReferenciaId;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.dliciasfastfood.services.PagoService;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

@RestController
@RequestMapping("/pagos")
public class PagoController {

    private static final Logger LOG = LoggerFactory.getLogger(PagoController.class);
    private final AccesoCliente accesoCliente;
    private final PagoService service;

    @Value("${app.frontend.url}")
    private String frontendUrl;

    private final NiubizClient niubiz;

    public PagoController(AccesoCliente accesoCliente,
        PagoService service,
        NiubizClient niubiz) {
        this.accesoCliente = accesoCliente;
        this.service = service;
        this.niubiz = niubiz;
    }

    @PostMapping("/crear")
    public Pago crearPago(@RequestBody DatosPago solicitud) {
        return service.guardar(solicitud.pedido(), solicitud.tipoPago(), solicitud.tipoComprobante());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DatosPago(ReferenciaId pedido, ReferenciaId tipoPago, ReferenciaId tipoComprobante) {}

    @GetMapping("/niubiz/disponibilidad")
    public Map<String, Boolean> disponibilidadNiubiz() {
        return Map.of("disponible", niubiz.disponible());
    }

    @PostMapping("/niubiz/iniciar/{idPedido}")
    public Map<String, Object> iniciarPagoNiubiz(@PathVariable Integer idPedido,
            jakarta.servlet.http.HttpServletRequest request) {
        accesoCliente.verificarPedido(idPedido);
        return service.crearSesionNiubiz(idPedido, ipCliente(request));
    }

    /** Detrás del proxy de Railway, la IP real del cliente (la que Niubiz usa en su antifraude) va en X-Forwarded-For. */
    private static String ipCliente(jakarta.servlet.http.HttpServletRequest request) {
        String reenviada = request.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) {
            return reenviada.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    @PostMapping("/niubiz/confirmar")
    public ResponseEntity<Map<String, String>> confirmarPagoNiubiz(@RequestBody ConfirmacionNiubiz confirmacion) {
        if (confirmacion.idPedido() == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Falta el pedido");
        }
        accesoCliente.verificarPedido(confirmacion.idPedido());
        try {
            Pago pago = service.confirmarPagoNiubiz(confirmacion.idPedido(), confirmacion.transactionToken(), "Niubiz");
            return ResponseEntity.ok(Map.of("codigoAutorizacion", pago.getCodigoAutorizacion(),
                    "numeroSeguimiento", pago.getNumeroSeguimiento()));
        } catch (org.springframework.web.server.ResponseStatusException error) {
            return ResponseEntity.status(error.getStatusCode()).body(Map.of("mensaje", error.getReason()));
        }
    }

    public record ConfirmacionNiubiz(Integer idPedido, String transactionToken) {}

    @PostMapping("/niubiz/finalizar")
    public void finalizarPagoNiubizForm(
            @RequestParam(required = false) Integer idPedidoPropio,
            @RequestParam(required = false) String transactionToken,
            HttpServletResponse response) throws IOException {
        int fin = frontendUrl.length();
        while (fin > 0 && frontendUrl.charAt(fin - 1) == '/') {
            fin--;
        }
        String baseUrl = frontendUrl.substring(0, fin);
        try {
            if (idPedidoPropio != null) {
                service.confirmarPagoNiubiz(idPedidoPropio, transactionToken, "Niubiz");
                response.sendRedirect(baseUrl + "/mis-pedidos?limpiar=true");
                return;
            }
        } catch (org.springframework.web.server.ResponseStatusException e) {
            // Conservar el carrito si el proveedor no confirma el pago.
        }
        response.sendRedirect(baseUrl + "/carrito?error=niubiz");
    }

    @GetMapping
    public List<Pago> listarPagos() {
        return service.listar();
    }

    @GetMapping("/porPedido/{idPedido}")
    public List<Pago> listarPorPedido(@PathVariable Integer idPedido) {
        return service.listarPorPedido(idPedido);
    }

    @GetMapping("/porCliente/{idCliente}")
    public List<Pago> listarPorCliente(@PathVariable Integer idCliente) {
        accesoCliente.verificarCliente(idCliente);
        return service.listarPorCliente(idCliente);
    }

    /**
     * Cobro en caja: emite la boleta o factura en Nubefact y devuelve {comprobante, pdf}.
     * Errores: 400 {mensaje} por datos inválidos, 502 {mensaje} si Nubefact no lo emitió.
     */
    @GetMapping("/imprimir/{idPedido}/{idTipoComprobante}")
    public ResponseEntity<Map<String, String>> imprimirComprobante(
            @PathVariable Integer idPedido,
            @PathVariable Integer idTipoComprobante,
            @RequestParam(required = false) String ruc,
            @RequestParam(required = false) String razonSocial,
            @RequestParam(required = false) String direccion,
            @RequestParam(required = false) String tipoDocumento,
            @RequestParam(required = false) String documento,
            @RequestParam(required = false) String nombre,
            @RequestParam(required = false) Integer metodoPago,
            java.security.Principal usuario) {
        try {
            var emitido = service.cobrarEnCaja(idPedido, idTipoComprobante, ruc, razonSocial, direccion,
                    tipoDocumento, documento, nombre, metodoPago, usuario == null ? null : usuario.getName());
            return ResponseEntity.ok(Map.of("comprobante", emitido.numero(),
                    "pdf", emitido.pdf() == null ? "" : emitido.pdf(),
                    "yaExistia", String.valueOf(emitido.yaExistia())));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
        } catch (com.dliciasfastfood.services.FacturaService.ComprobanteNoEmitido e) {
            LOG.warn("No se emitió el comprobante del pedido {}: {}", idPedido, e.getMessage());
            return ResponseEntity.status(502).body(Map.of("mensaje", e.getMessage()));
        }
    }
}
