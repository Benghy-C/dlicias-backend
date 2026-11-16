package com.dliciasfastfood.controllers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dliciasfastfood.security.AccesoCliente;
import com.dliciasfastfood.contracts.CrearPedidoRequest;
import com.dliciasfastfood.contracts.HistorialPedidoResponse;
import com.dliciasfastfood.entities.Pedido;
import com.dliciasfastfood.repositories.PedidoRepository.GananciaProducto;
import com.dliciasfastfood.repositories.PedidoRepository.ProMasVent;
import com.dliciasfastfood.services.PedidoService;
import com.dliciasfastfood.integrations.NiubizClient;
import com.dliciasfastfood.services.CoberturaEntregaService;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/pedidos")
public class PedidoController {

    private static final Logger LOG = LoggerFactory.getLogger(PedidoController.class);
    private final AccesoCliente accesoCliente;

    private final PedidoService service;

    private final NiubizClient niubiz;
    private final CoberturaEntregaService cobertura;

    private final com.dliciasfastfood.services.HorarioAtencionService horario;

    public PedidoController(PedidoService service, NiubizClient niubiz, CoberturaEntregaService cobertura,
            AccesoCliente accesoCliente, com.dliciasfastfood.services.HorarioAtencionService horario) {
        this.horario = horario;
        this.service = service;
        this.niubiz = niubiz;
        this.cobertura = cobertura;
        this.accesoCliente = accesoCliente;
    }

    @PostMapping("/cobertura")
    public CoberturaEntregaService.Resultado consultarCobertura(@RequestBody PuntoEntrega punto) {
        return cobertura.consultar(punto.latitud(), punto.longitud());
    }

    public record PuntoEntrega(Double latitud, Double longitud) {}

    // Crear pedido con pago simultaneo ===
    @PostMapping("/crear")
    public ResponseEntity<Object> crearPedido(@RequestBody CrearPedidoRequest req) {
        accesoCliente.verificarCliente(req.getIdCliente());
        req.setIdEmpleado(null);
        var estadoHorario = horario.estado();
        if (!estadoHorario.aceptaPedidos()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("horario",
                    (estadoHorario.pausado() ? "Pedidos web en pausa. " : "Estamos cerrados. ") + estadoHorario.detalle()));
        }
        if (Integer.valueOf(2).equals(req.getIdTipoPago()) && !niubiz.disponible()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Pago online no disponible");
        }
        try {
            if (!cobertura.consultar(req.getLatitudEntrega(), req.getLongitudEntrega()).disponible()) {
                return ResponseEntity.unprocessableContent().body(Map.of("cobertura", "Por ahora no llegamos a esta dirección."));
            }
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("cobertura", e.getReason()));
        }
        try {
            Pedido nuevoPedido = service.crearPedido(req);
            registrarCreacion(nuevoPedido, "delivery");
            intentarNotificarPago(nuevoPedido.getId());

            Map<String, Object> response = new HashMap<>();
            response.put("id", nuevoPedido.getId());
            response.put("numeroPedidoCliente", nuevoPedido.getNumeroPedidoCliente());
            response.put("numeroDia", nuevoPedido.getNumeroDia());
            response.put("codigo", nuevoPedido.getCodigo());
            response.put("totalPedido", nuevoPedido.getTotalPedido());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            LOG.warn("No se pudo crear el pedido ({}).", e.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    private void intentarNotificarPago(Integer idPedido) {
        try {
            service.enviarNotificacionPago(idPedido);
        } catch (RuntimeException e) {
            LOG.warn("No se pudo iniciar la notificación del pedido {} ({}).", idPedido, e.getClass().getSimpleName());
        }
    }

    // Crear pedido
    @PostMapping("/crearMesero")
    public Pedido crearPedidoM(@RequestBody CrearPedidoRequest req) {
        Pedido pedido = service.crearPedidoMesero(req);
        registrarCreacion(pedido, "mostrador");
        return pedido;
    }

    private void registrarCreacion(Pedido pedido, String canal) {
        LOG.atInfo()
                .addKeyValue("event_code", "pedido_creado")
                .addKeyValue("pedido_id", pedido.getId())
                .addKeyValue("canal", canal)
                .log("Pedido creado.");
    }

    @GetMapping("/ListPedidos")
    public List<Pedido> listarPedidos() {
        return service.listarPedidosLocalActivos();
    }

    @GetMapping("/historial/{idCliente}")
    public List<HistorialPedidoResponse> historial(@PathVariable Integer idCliente) {
        accesoCliente.verificarCliente(idCliente);
        return service.historialPorCliente(idCliente);
    }

    @GetMapping("/datos-frecuentes/{idCliente}")
    public PedidoService.DatosFrecuentes datosFrecuentes(@PathVariable Integer idCliente) {
        accesoCliente.verificarCliente(idCliente);
        return service.datosFrecuentes(idCliente);
    }

    @PutMapping("/cancelar/{idPedido}")
    public void cancelarPedido(@PathVariable Integer idPedido) {
        accesoCliente.verificarPedido(idPedido);
        service.cancelarPedido(idPedido);
    }

    @GetMapping
    public List<Pedido> listarTodos() {
        return service.listarTodosLosPedidos();
    }

    @DeleteMapping("/abandonar/{idPedido}")
    public void abandonarPedido(@PathVariable Integer idPedido) {
        accesoCliente.verificarPedido(idPedido);
        service.abandonarPedido(idPedido);
    }

    @GetMapping("/chef")
    public ResponseEntity<List<Pedido>> listarPedidosParaChef() {
        return ResponseEntity.ok(service.listarPedidosParaChef());
    }

    @GetMapping("/empleado/{idEmpleado}")
    public ResponseEntity<List<Pedido>> listarPorEmpleado(@PathVariable Integer idEmpleado) {
        return ResponseEntity.ok(service.listarPedidosPorEmpleado(idEmpleado));
    }

    @GetMapping("/buscarPe/{IdPedido}")
    public Optional<Pedido> buscarPedido(@PathVariable("IdPedido") Integer idPedido) {
        return service.buscarPorId(idPedido);
    }

    @PutMapping("/cambiarEstado/{idPedido}/{idEstado}")
    public Pedido cambiarEstado(@PathVariable Integer idPedido, @PathVariable Integer idEstado) {
        return service.cambiarEstadoPedido(idPedido, idEstado);
    }

    /** Busca por el número del día que dice el cliente (#057), en la jornada actual. */
    @GetMapping("/del-dia/{numero}")
    public ResponseEntity<Pedido> buscarPorNumeroDelDia(@PathVariable Integer numero) {
        return service.buscarPorNumeroDelDia(numero).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/buscar/{idPedido}")
    public Pedido buscarPorId(@PathVariable Integer idPedido) {
        return service.buscarPorIdPedido(idPedido);
    }

    @PutMapping("/completar/{idPedido}")
    public ResponseEntity<Object> completarPedido(@PathVariable Integer idPedido) {
        try {
            return ResponseEntity.ok(service.completarPedido(idPedido));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @PutMapping("/finalizar/{idPedido}")
    public ResponseEntity<String> finalizarPedido(@PathVariable Integer idPedido) {
        try {
            service.finalizarPedido(idPedido);
            return ResponseEntity.ok("Pedido finalizado correctamente.");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(e.getMessage());
        }
    }

    // Graficos

    // Lista todos los pedidos completados
    @GetMapping("/Completado")
    public List<Pedido> listarPedidosCompletados(@RequestParam String fechaInicio, @RequestParam String fechaFin) {
        LocalDateTime inicio = LocalDate.parse(fechaInicio).atStartOfDay();
        LocalDateTime fin = LocalDate.parse(fechaFin).atTime(23, 59, 59);
        return service.listarPedidosCompletados(inicio, fin);
    }

    // Ventas por Producto
    @GetMapping("/VentaPorProduc")
    public List<GananciaProducto> gananciasPorProducto(@RequestParam String fechaInicio,
            @RequestParam String fechaFin) {
        LocalDateTime inicio = LocalDate.parse(fechaInicio).atStartOfDay();
        LocalDateTime fin = LocalDate.parse(fechaFin).atTime(23, 59, 59);
        return service.obtGananciasPorProducto(inicio, fin);
    }

    // Productos mas Vendidos
    @GetMapping("/ProMV")
    public List<ProMasVent> productosMasVendidos(@RequestParam String fechaInicio, @RequestParam String fechaFin) {
        LocalDateTime inicio = LocalDate.parse(fechaInicio).atStartOfDay();
        LocalDateTime fin = LocalDate.parse(fechaFin).atTime(23, 59, 59);
        return service.productosMasVendidos(inicio, fin);
    }

    @GetMapping("/ProMenV")
    public List<ProMasVent> productosMenosVendidos(@RequestParam String fechaInicio, @RequestParam String fechaFin) {
        LocalDateTime inicio = LocalDate.parse(fechaInicio).atStartOfDay();
        LocalDateTime fin = LocalDate.parse(fechaFin).atTime(23, 59, 59);
        return service.productosMenosVendidos(inicio, fin);
    }

    // Comparacion de Ventas Mensuales
    @GetMapping("/CompVentasMensuales")
    public Map<String, Object> comparacionVentasMensuales(@RequestParam int mes, @RequestParam int anio,
            @RequestParam int mes2, @RequestParam int anio2) {
        return service.compararVentasMensuales(mes, anio, mes2, anio2);
    }

    @GetMapping("/mesAnio")
    public List<Object[]> mesAnio() {
        return service.consultarMesYAnio();
    }
    // delivery

    @GetMapping("/delivery")
    public ResponseEntity<List<Pedido>> listarPedidosDelivery() {
        return ResponseEntity.ok(service.listarPedidosDelivery());
    }

    @PutMapping("/en-camino/{idPedido}")
    public ResponseEntity<Object> marcarEnCamino(@PathVariable Integer idPedido) {
        try {
            return ResponseEntity.ok(service.marcarEnCamino(idPedido));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PutMapping("/validar-dni-delivery/{idPedido}")
    public ResponseEntity<Object> completarDeliveryValidandoDNI(
            @PathVariable Integer idPedido,
            @RequestParam String dniIngresado) {

        try {
            return ResponseEntity.ok(service.completarDeliveryValidandoDNI(idPedido, dniIngresado));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
