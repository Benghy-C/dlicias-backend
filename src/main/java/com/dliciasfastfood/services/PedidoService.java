package com.dliciasfastfood.services;

import com.dliciasfastfood.repositories.PedidoRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dliciasfastfood.contracts.CrearPedidoRequest;
import com.dliciasfastfood.contracts.HistorialPedidoResponse;
import com.dliciasfastfood.entities.*;
import com.dliciasfastfood.repositories.*;
import com.dliciasfastfood.repositories.PedidoRepository.GananciaProducto;
import com.dliciasfastfood.repositories.PedidoRepository.HistorialPedidoRow;
import com.dliciasfastfood.repositories.PedidoRepository.ProMasVent;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PedidoService {

    private static final String PENDIENTE_NIUBIZ = "PENDIENTE_NIUBIZ";
    private static final String PEDIDO_COMPLETADO = "PEDIDO_COMPLETADO";
    private static final String PEDIDO_NO_ENCONTRADO = "Pedido no encontrado";

    private static final Logger LOG = LoggerFactory.getLogger(PedidoService.class);

    private final PedidoRepository pedidoRepository;
    private final ClienteRepository clienteRepository;
    private final ProductoRepository productoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final EstadoPedidoRepository estadoPedidoRepository;
    private final EmpleadoRepository empleadoRepository;
    private final PagoRepository pagoRepository;
    private final EmailService emailService;
    private final TipoPagoRepository tipoPagoRepository;
    private final TipoComprobantePagoRepository tipoComprobantePagoRepository;
    private final FacturaService facturaService;
    private final PedidoRealtimeService pedidoRealtimeService;

    private final DatosFacturaService datosFacturaService;

    @org.springframework.beans.factory.annotation.Autowired
    private NumeroDelDiaService numeroDelDia;

    public PedidoService(PedidoRepository pedidoRepository,
            ClienteRepository clienteRepository,
            ProductoRepository productoRepository,
            DetallePedidoRepository detallePedidoRepository,
            EstadoPedidoRepository estadoPedidoRepository,
            EmpleadoRepository empleadoRepository,
            PagoRepository pagoRepository,
            EmailService emailService,
            TipoPagoRepository tipoPagoRepository,
            TipoComprobantePagoRepository tipoComprobantePagoRepository,
            FacturaService facturaService,
            PedidoRealtimeService pedidoRealtimeService,
            DatosFacturaService datosFacturaService) {
        this.datosFacturaService = datosFacturaService;
        this.pedidoRepository = pedidoRepository;
        this.clienteRepository = clienteRepository;
        this.productoRepository = productoRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.estadoPedidoRepository = estadoPedidoRepository;
        this.empleadoRepository = empleadoRepository;
        this.pagoRepository = pagoRepository;
        this.emailService = emailService;
        this.tipoPagoRepository = tipoPagoRepository;
        this.tipoComprobantePagoRepository = tipoComprobantePagoRepository;
        this.facturaService = facturaService;
        this.pedidoRealtimeService = pedidoRealtimeService;
    }

    @Transactional
    public Pedido crearPedido(CrearPedidoRequest req) {
        return registrarPedido(req);
    }

    private Pedido registrarPedido(CrearPedidoRequest req) {
        Double latitud = req.getLatitudEntrega();
        Double longitud = req.getLongitudEntrega();
        validarPuntoEntrega(latitud, longitud);
        Cliente cliente = clienteRepository.findById(req.getIdCliente())
                .orElseThrow(() -> new IllegalArgumentException("Cliente no existe"));

        if (req.getItems() == null || req.getItems().isEmpty() || req.getItems().stream()
                .anyMatch(item -> item == null || item.getCantidad() == null || item.getCantidad() < 1)) {
            throw new IllegalArgumentException("El pedido debe incluir productos y cantidades positivas");
        }
        limpiarPedidosPendientesNiubiz(cliente.getId());

        Integer idEmpleado = (req.getIdEmpleado() != null) ? req.getIdEmpleado() : 1;
        Empleado empleado = empleadoRepository.findById(idEmpleado)
                .orElseThrow(() -> new IllegalArgumentException("Empleado no existe"));

        EstadoPedido estadoPendiente = estadoPedidoRepository.findById(1)
                .orElseThrow(() -> new IllegalArgumentException("Estado Pendiente no existe"));

        boolean esPedidoWeb = (cliente.getId() != 1);
        if (esPedidoWeb && (req.getIdTipoPago() == null || req.getIdTipoComprobante() == null)) {
            throw new IllegalArgumentException("Error: El pedido Web debe incluir datos de pago y comprobante.");
        }

        // Crear Pedido
        Integer ultimoNumero = pedidoRepository.findMaxNumeroPedidoByClienteId(cliente.getId());
        int numeroPedidoCliente = (ultimoNumero != null ? ultimoNumero : 0) + 1;

        Pedido pedido = new Pedido();
        pedido.setCliente(cliente);
        pedido.setEmpleado(empleado);
        pedido.setEstado(estadoPendiente);
        pedido.setNumeroPedidoCliente(numeroPedidoCliente);
        java.time.LocalDate jornada = numeroDelDia.jornadaActual();
        pedido.setFechaOperacion(jornada);
        pedido.setNumeroDia(numeroDelDia.siguiente(jornada));
        pedido.setDireccionEntrega(req.getDireccionEntrega());
        pedido.setReferenciaEntrega(req.getReferenciaEntrega());
        pedido.setLatitudEntrega(latitud);
        pedido.setLongitudEntrega(longitud);

        // Factura: el RUC se valida antes de guardar, así no se crean pedidos con facturas imposibles de emitir.
        if (esPedidoWeb && Integer.valueOf(2).equals(req.getIdTipoComprobante())) {
            datosFacturaService.aplicar(pedido, datosFacturaService.validar(
                    req.getRucFactura(), req.getRazonSocialFactura(), req.getDireccionFactura()));
        }

        if (pedido.getFechaPedido() == null) {
            pedido.setFechaPedido(LocalDateTime.now(ZoneId.systemDefault()));
        }

        agregarDetalles(pedido, req.getItems());

        Pedido pedidoGuardado = pedidoRepository.saveAndFlush(pedido);

        if (esPedidoWeb) {
            guardarPagoInicial(pedidoGuardado, req);
        }

        if (!esPedidoWeb || !Integer.valueOf(2).equals(req.getIdTipoPago())) {
            pedidoRealtimeService.publicar("PEDIDO_CREADO", pedidoGuardado);
        }
        return pedidoGuardado;
    }

    private void validarPuntoEntrega(Double latitud, Double longitud) {
        if (latitud == null && longitud == null) {
            return;
        }
        if (latitud == null || longitud == null || !Double.isFinite(latitud) || !Double.isFinite(longitud)
                || Math.abs(latitud) > 90 || Math.abs(longitud) > 180) {
            throw new IllegalArgumentException("El punto de entrega no es válido");
        }
    }

    private void guardarPagoInicial(Pedido pedidoGuardado, CrearPedidoRequest req) {
        TipoPago tipoPago = tipoPagoRepository.findById(req.getIdTipoPago())
                .orElseThrow(() -> new IllegalArgumentException("Tipo de pago no válido"));

        Pago pago = new Pago();
        pago.setPedido(pedidoGuardado);
        pago.setTipoPago(tipoPago);
        pago.setTipoComprobante(tipoComprobantePagoRepository.findById(req.getIdTipoComprobante())
                .orElseThrow(() -> new IllegalArgumentException("Tipo de comprobante no válido")));
        pago.setMonto(pedidoGuardado.getTotalPedido());

        if (tipoPago.getId() == 2) {
            pago.setCodigoAutorizacion(PENDIENTE_NIUBIZ);
        } else {
            pago.setCodigoAutorizacion(UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        }

        pago.setCodigoTransaccion(UUID.randomUUID().toString());
        pago.setNumeroSeguimiento("TRX-" + System.currentTimeMillis());

        pagoRepository.saveAndFlush(pago);
    }

    private void agregarDetalles(Pedido pedido, List<CrearPedidoRequest.ItemCarrito> items) {
        List<DetallePedido> detalles = new ArrayList<>();
        double total = 0.0;

        for (CrearPedidoRequest.ItemCarrito item : items) {
            if (item.getIdProducto() == null)
                throw new IllegalArgumentException("Error: idProducto es null");

            Producto producto = productoRepository.findById(item.getIdProducto())
                    .orElseThrow(() -> new IllegalArgumentException("Producto no existe: " + item.getIdProducto()));

            if (!producto.getDisponible()) {
                throw new IllegalArgumentException(producto.getNombre() + " está agotado por hoy.");
            }
            if (producto.getStock() < item.getCantidad()) {
                throw new IllegalArgumentException("Stock insuficiente para " + producto.getNombre());
            }

            producto.setStock(producto.getStock() - item.getCantidad());
            productoRepository.save(producto);

            DetallePedido det = new DetallePedido();
            det.setPedido(pedido);
            det.setProducto(producto);
            det.setCantidad(item.getCantidad());
            det.setPrecioUnitario(producto.getPrecio());
            det.setSubtotal(producto.getPrecio() * item.getCantidad());
            det.setDetalleExtra(item.getDetalleExtra());

            total += det.getSubtotal();
            detalles.add(det);
        }

        pedido.setTotalPedido(total);
        pedido.setDetalles(detalles);
    }

    private void limpiarPedidosPendientesNiubiz(Integer idCliente) {
        for (Integer idPedido : pagoRepository.findPedidosPendientesNiubiz(idCliente)) {
            pedidoRepository.findByIdForUpdate(idPedido).ifPresent(pedido -> {
                Pago pago = pagoRepository.findTopByPedido_IdOrderByIdDesc(idPedido);
                if (pago != null && PENDIENTE_NIUBIZ.equals(pago.getCodigoAutorizacion())) {
                    eliminarPedidoPendienteNiubiz(pedido, pago);
                }
            });
        }
    }

    private void eliminarPedidoPendienteNiubiz(Pedido pedido, Pago pago) {
        for (DetallePedido detalle : pedido.getDetalles()) {
            Producto producto = detalle.getProducto();
            producto.setStock(producto.getStock() + detalle.getCantidad());
        }
        pagoRepository.delete(pago);
        pedidoRepository.delete(pedido);
    }

    // para enviar correos
    @Async
    @Transactional(readOnly = true)
    public void enviarNotificacionPago(Integer idPedido) {
        try {
            Pedido pedido = pedidoRepository.findById(idPedido).orElse(null);
            if (pedido == null)
                return;

            Pago pago = pagoRepository.findTopByPedido_IdOrderByIdDesc(idPedido);
            if (pago == null)
                return;

            // ESCUDO
            String codigoAuth = pago.getCodigoAutorizacion();
            if (codigoAuth != null && codigoAuth.contains("PENDIENTE")) {
                LOG.debug("El pedido {} sigue pendiente de pago.", idPedido);
                return;
            }

            List<DetallePedido> detalles = pedido.getDetalles();
            String nombreMetodo = pago.getTipoPago().getNombreTipoPago();
            Integer idTipoComprobante = pago.getTipoComprobante().getId();

            LOG.debug("Enviando la notificación del pedido {}.", idPedido);

            if (nombreMetodo.equalsIgnoreCase("efectivo")) {
                enviarCorreoConfirmacionEfectivo(pedido, detalles);
            } else {
                facturaService.generarComprobante(pedido, detalles, idTipoComprobante, nombreMetodo);
            }
        } catch (Exception e) {
            LOG.warn("Falló el envío de la notificación del pedido {} ({}: {}).", idPedido, e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private void enviarCorreoConfirmacionEfectivo(Pedido pedido, List<DetallePedido> detalles) {
        emailService.enviar(pedido.getCliente().getCorreo(), CorreoPlantilla.contraEntrega(pedido, detalles));
    }

    @Transactional
    public Pedido crearPedidoMesero(CrearPedidoRequest req) {
        req.setIdCliente(1);
        return registrarPedido(req);
    }

    public List<Pedido> listarTodosLosPedidosInternos() {
        return pedidoRepository.findAll();
    }

    public List<Pedido> listarPedidosParaChef() {
        return pedidoRepository.findPedidosParaChef(List.of(1, 2));
    }

    public List<Pedido> listarPedidosPorEmpleado(Integer idEmpleado) {
        List<Pedido> pedidos = pedidoRepository.findByEmpleadoIdEmpleadoOrderByFechaPedidoDesc(idEmpleado);
        pedidos.removeIf(p -> p.getEstado().getId() == 4 || p.getEstado().getId() == 5);
        return pedidos;
    }

    public List<Pedido> listarTodosLosPedidos() {
        return pedidoRepository.findAll();
    }

    public List<Pedido> listarPedidosLocalActivos() {
        return pedidoRepository.findByCliente_IdAndEstado_IdNotInOrderByFechaPedidoDesc(1, List.of(4, 5));
    }

    // Filtro visual para el historial
    @Transactional(readOnly = true)
    public List<HistorialPedidoResponse> historialPorCliente(Integer idCliente) {
        Map<Integer, HistorialPedidoBuilder> pedidos = new LinkedHashMap<>();

        for (HistorialPedidoRow row : pedidoRepository.findHistorialVisibleRowsByClienteId(idCliente)) {
            HistorialPedidoBuilder pedido = pedidos.computeIfAbsent(row.getId(), id -> new HistorialPedidoBuilder(row));

            if (row.getDetalleId() != null) {
                pedido.detalles().add(new HistorialPedidoResponse.DetalleResponse(
                        row.getCantidad(),
                        row.getSubtotal(),
                        row.getDetalleExtra(),
                        new HistorialPedidoResponse.ProductoResponse(
                                row.getProductoId(),
                                row.getProductoNombre())));
            }
        }

        Map<Integer, PedidoRepository.PedidoExtraRow> extras = new HashMap<>();
        for (PedidoRepository.PedidoExtraRow extra : pedidoRepository.findExtrasByClienteId(idCliente)) {
            extras.putIfAbsent(extra.getId(), extra);
        }

        return pedidos.values().stream()
                .map(HistorialPedidoBuilder::build)
                .map(pedido -> {
                    PedidoRepository.PedidoExtraRow extra = extras.get(pedido.getId());
                    if (extra != null) pedido.setNumeroDia(extra.getNumeroDia());
                    return extra == null ? pedido : pedido.conExtras(extra.getDireccionEntrega(), extra.getReferenciaEntrega(),
                            extra.getMetodoPago(), extra.getTipoComprobante(), extra.getComprobanteNumero(),
                            extra.getComprobanteUrl());
                })
                .toList();
    }

    public record DireccionFrecuente(String direccion, String referencia, Double latitud, Double longitud) {
    }

    public record DatosFactura(String ruc, String razonSocial, String direccion) {
    }

    public record DatosFrecuentes(List<DireccionFrecuente> direcciones, DatosFactura factura) {
    }

    /** Últimas direcciones usadas (con su punto en el mapa) y el último RUC, para reutilizarlos en el carrito. */
    public DatosFrecuentes datosFrecuentes(Integer idCliente) {
        Map<String, DireccionFrecuente> direcciones = new LinkedHashMap<>();
        DatosFactura factura = null;
        for (PedidoRepository.PedidoExtraRow fila : pedidoRepository.findExtrasByClienteId(idCliente)) {
            String direccion = fila.getDireccionEntrega() == null ? "" : fila.getDireccionEntrega().trim();
            if (!direccion.isEmpty() && fila.getLatitudEntrega() != null && fila.getLongitudEntrega() != null
                    && direcciones.size() < 5) {
                direcciones.putIfAbsent(direccion.toLowerCase(), new DireccionFrecuente(direccion,
                        fila.getReferenciaEntrega(), fila.getLatitudEntrega(), fila.getLongitudEntrega()));
            }
            if (factura == null && fila.getRucFactura() != null && !fila.getRucFactura().isBlank()) {
                factura = new DatosFactura(fila.getRucFactura(), fila.getRazonSocialFactura(), fila.getDireccionFactura());
            }
        }
        return new DatosFrecuentes(new ArrayList<>(direcciones.values()), factura);
    }

    private record HistorialPedidoBuilder(
            Integer id,
            Integer numeroPedidoCliente,
            LocalDateTime fechaPedido,
            Double totalPedido,
            HistorialPedidoResponse.EstadoResponse estado,
            List<HistorialPedidoResponse.DetalleResponse> detalles) {

        HistorialPedidoBuilder(HistorialPedidoRow row) {
            this(
                    row.getId(),
                    row.getNumeroPedidoCliente(),
                    row.getFechaPedido(),
                    row.getTotalPedido(),
                    new HistorialPedidoResponse.EstadoResponse(row.getEstadoId(), row.getEstadoNombre()),
                    new ArrayList<>());
        }

        HistorialPedidoResponse build() {
            return new HistorialPedidoResponse(id, numeroPedidoCliente, fechaPedido, totalPedido, estado, detalles);
        }
    }

    public Optional<Pedido> buscarPorId(Integer id) {
        return pedidoRepository.findById(id);
    }

    @Transactional
    public Pedido completarPedido(Integer idPedido) {
        Pedido pedido = pedidoRepository.findById(idPedido).orElseThrow();
        pedido.setEstado(estadoPedidoRepository.findById(5).orElseThrow());
        Pedido guardado = pedidoRepository.save(pedido);
        pedidoRealtimeService.publicar(PEDIDO_COMPLETADO, guardado);
        return guardado;
    }

    @Transactional
    public void finalizarPedido(Integer idPedido) {
        Pedido pedido = pedidoRepository.findById(idPedido).orElseThrow();
        if (pedido.getCliente().getId() == 1)
            throw new IllegalArgumentException("Solo para Pedidos WEB.");

        Pago pago = pagoRepository.findTopByPedido_IdOrderByIdDesc(idPedido);
        if (pago == null)
            throw new IllegalStateException("No se encontró pago.");

        String tipoPago = pago.getTipoPago().getNombreTipoPago().toLowerCase();
        String tipoComp = pago.getTipoComprobante().getNombreTipoComprobante().toLowerCase();

        if ((tipoPago.contains("tarjeta") || tipoPago.contains("yape") || tipoPago.contains("plin")) && !tipoComp.contains("nota")) {
            throw new IllegalArgumentException("Pago electrónico solo admite Nota de Venta.");
        }

        pedido.setEstado(estadoPedidoRepository.findById(5).orElseThrow());
        pedidoRepository.save(pedido);
        pedidoRealtimeService.publicar(PEDIDO_COMPLETADO, pedido);
    }

    @Transactional
    public void cancelarPedido(Integer idPedido) {
        Pedido pedido = pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new IllegalArgumentException(PEDIDO_NO_ENCONTRADO));

        if (pedido.getEstado().getId() != 1) {
            throw new IllegalStateException("Solo se pueden cancelar pedidos en estado Pendiente.");
        }

        for (DetallePedido detalle : pedido.getDetalles()) {
            Producto prod = detalle.getProducto();
            prod.setStock(prod.getStock() + detalle.getCantidad());
            productoRepository.save(prod);
        }

        EstadoPedido estadoCancelado = estadoPedidoRepository.findById(4)
                .orElseThrow(() -> new IllegalArgumentException("Estado Cancelado no existe"));
        pedido.setEstado(estadoCancelado);
        pedidoRepository.saveAndFlush(pedido);
        pedidoRealtimeService.publicar("PEDIDO_CANCELADO", pedido);

        try {
            enviarCorreoCancelacion(pedido);
            LOG.debug("Notificación de cancelación enviada para el pedido {}.", pedido.getNumeroPedidoCliente());
        } catch (Exception e) {
            LOG.warn("Falló el envío de la notificación del pedido {} ({}: {}).", idPedido, e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private void enviarCorreoCancelacion(Pedido pedido) {
        emailService.enviar(pedido.getCliente().getCorreo(), CorreoPlantilla.cancelacion(pedido));
    }

    @Transactional
    public void abandonarPedido(Integer idPedido) {
        Pedido pedido = pedidoRepository.findByIdForUpdate(idPedido).orElseThrow();
        Pago pago = pagoRepository.findTopByPedido_IdOrderByIdDesc(idPedido);
        if (pedido.getEstado().getId() != 1 || pago == null
                || !PENDIENTE_NIUBIZ.equals(pago.getCodigoAutorizacion())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Solo se puede abandonar un pago en línea pendiente");
        }
        eliminarPedidoPendienteNiubiz(pedido, pago);
        pedidoRealtimeService.publicar("PEDIDO_ELIMINADO", pedido);
    }

    @Transactional
    public Pedido cambiarEstadoPedido(Integer idPedido, Integer idEstado) {
        Pedido pedido = pedidoRepository.findById(idPedido).orElseThrow();
        pedido.setEstado(estadoPedidoRepository.findById(idEstado).orElseThrow());
        Pedido guardado = pedidoRepository.save(pedido);
        pedidoRealtimeService.publicar(tipoEventoPorEstado(idEstado), guardado);
        return guardado;
    }

    private String tipoEventoPorEstado(Integer idEstado) {
        return switch (idEstado) {
            case 2 -> "PEDIDO_PREPARANDO";
            case 3 -> "PEDIDO_LISTO";
            case 4 -> "PEDIDO_CANCELADO";
            case 5 -> PEDIDO_COMPLETADO;
            case 6 -> "PEDIDO_EN_CAMINO";
            default -> "PEDIDO_ESTADO_CAMBIADO";
        };
    }

    public Pedido buscarPorIdPedido(Integer idPedido) {
        return pedidoRepository.findById(idPedido).orElseThrow();
    }

    /** Busca un pedido por su número del día (el que dice el cliente), en la jornada actual. */
    public Optional<Pedido> buscarPorNumeroDelDia(Integer numero) {
        return pedidoRepository.findFirstByFechaOperacionAndNumeroDia(numeroDelDia.jornadaActual(), numero);
    }

    // Estadisticas
    //
    public List<Pedido> listarPedidosCompletados(LocalDateTime inicio, LocalDateTime fin) {
        return pedidoRepository.findAllCompletado(inicio, fin);
    }

    // Ventas por Producto
    public List<GananciaProducto> obtGananciasPorProducto(LocalDateTime inicio, LocalDateTime fin) {
        return pedidoRepository.gananciasPorProducto(inicio, fin);
    }

    // Productos Vendidos
    public List<ProMasVent> productosMasVendidos(LocalDateTime inicio, LocalDateTime fin) {
        return pedidoRepository.productosMasVendidos(
                PageRequest.of(0, 5, Sort.by(ProMasVent::getCantidad).descending()),
                inicio, fin);
    }

    public List<ProMasVent> productosMenosVendidos(LocalDateTime inicio, LocalDateTime fin) {
        return pedidoRepository.productosMasVendidos(
                PageRequest.of(0, 5, Sort.by(ProMasVent::getCantidad).ascending()),
                inicio, fin);
    }

    // Comparacion de Ventas Mensuales
    public Map<String, Object> compararVentasMensuales(int mes, int anio, int mes2, int anio2) {
        List<Object[]> ventasPrimerMes = pedidoRepository.comparacionVentasMensuales(mes, anio);
        List<Object[]> ventasSegundoMes = pedidoRepository.comparacionVentasMensuales(mes2, anio2);

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("DPL", ventasPrimerMes);
        resultado.put("DSL", ventasSegundoMes);
        return resultado;
    }

    public List<Object[]> consultarMesYAnio() {
        return pedidoRepository.mesAnio();
    }

    // delivery
    @Transactional
    public Pedido marcarEnCamino(Integer idPedido) {
        Pedido pedido = pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new IllegalArgumentException(PEDIDO_NO_ENCONTRADO));

        if (pedido.getCliente().getId() == 1) {
            throw new IllegalArgumentException("El delivery no puede tomar pedidos de local.");
        }

        if (pedido.getEstado().getId() != 3) {
            throw new IllegalArgumentException("El pedido no está en estado 'Listo'.");
        }

        EstadoPedido enCamino = estadoPedidoRepository.findById(6)
                .orElseThrow(() -> new IllegalArgumentException("Estado 'En camino' no existe"));

        pedido.setEstado(enCamino);
        Pedido guardado = pedidoRepository.save(pedido);
        pedidoRealtimeService.publicar("PEDIDO_EN_CAMINO", guardado);
        return guardado;
    }

    public List<Pedido> listarPedidosDelivery() {
        return pedidoRepository.findByCliente_IdNotAndEstado_IdInOrderByFechaPedidoDesc(1, List.of(3, 6));
    }

    @Transactional
    public Pedido completarDeliveryValidandoDNI(Integer idPedido, String dniIngresado) {

        Pedido pedido = pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new IllegalArgumentException(PEDIDO_NO_ENCONTRADO));

        if (pedido.getCliente().getId() == 1) {
            throw new IllegalArgumentException("Este pedido es de local. No se puede completar por delivery.");
        }

        if (pedido.getEstado().getId() != 6) {
            throw new IllegalArgumentException("El pedido no está en estado 'En camino'.");
        }

        String dniReal = pedido.getCliente().getNumeroDocumento();

        if (!dniReal.equals(dniIngresado)) {
            throw new IllegalArgumentException("El documento ingresado NO coincide con el cliente.");
        }

        EstadoPedido completado = estadoPedidoRepository.findById(5)
                .orElseThrow(() -> new IllegalArgumentException("Estado Completado no existe"));

        Pago pago = pagoRepository.findTopByPedido_IdOrderByIdDesc(idPedido);
        if (pago != null &&
                pago.getTipoPago().getNombreTipoPago().equalsIgnoreCase("Efectivo")) {

            TipoComprobantePago tipoComp = pago.getTipoComprobante();

            if (tipoComp != null) {
                LOG.debug(">>> Generando comprobante por entrega con pago efectivo...");
                List<DetallePedido> detalles = detallePedidoRepository.findByPedidoId(pedido.getId());
                facturaService.generarComprobante(
                        pedido,
                        detalles,
                        tipoComp.getId(),
                        pago.getTipoPago().getNombreTipoPago());

            }
        }

        pedido.setEstado(completado);
        Pedido guardado = pedidoRepository.save(pedido);
        pedidoRealtimeService.publicar(PEDIDO_COMPLETADO, guardado);
        return guardado;
    }
}
