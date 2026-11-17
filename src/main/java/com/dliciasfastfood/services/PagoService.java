package com.dliciasfastfood.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.security.SecureRandom;

import com.dliciasfastfood.contracts.ReferenciaId;
import com.dliciasfastfood.integrations.NiubizClient;
import com.dliciasfastfood.entities.*;
import com.dliciasfastfood.repositories.*;

@Service
public class PagoService {

    private static final Logger LOG = LoggerFactory.getLogger(PagoService.class);

    private final PagoRepository pagoRepository;
    private final PedidoRepository pedidoRepository;
    private final TipoPagoRepository tipoPagoRepository;
    private final TipoComprobantePagoRepository tipoComprobantePagoRepository;
    private final EmailService emailService;
    private final DetallePedidoRepository detallePedidoRepository;
    private final FacturaService facturaService;
    private final PedidoRealtimeService pedidoRealtimeService;

    private final SecureRandom random = new SecureRandom();

    private final NiubizClient niubiz;

    private final DatosFacturaService datosFacturaService;

    private final CajaTurnoService cajaTurno;

    public PagoService(PagoRepository pagoRepository,
            PedidoRepository pedidoRepository,
            TipoPagoRepository tipoPagoRepository,
            TipoComprobantePagoRepository tipoComprobantePagoRepository,
            EmailService emailService,
            DetallePedidoRepository detallePedidoRepository,
            FacturaService facturaService,
            PedidoRealtimeService pedidoRealtimeService,
            NiubizClient niubiz,
            DatosFacturaService datosFacturaService,
            CajaTurnoService cajaTurno) {
        this.datosFacturaService = datosFacturaService;
        this.cajaTurno = cajaTurno;
        this.pagoRepository = pagoRepository;
        this.pedidoRepository = pedidoRepository;
        this.tipoPagoRepository = tipoPagoRepository;
        this.tipoComprobantePagoRepository = tipoComprobantePagoRepository;
        this.emailService = emailService;
        this.detallePedidoRepository = detallePedidoRepository;
        this.facturaService = facturaService;
        this.pedidoRealtimeService = pedidoRealtimeService;
        this.niubiz = niubiz;
    }

    public Map<String, Object> crearSesionNiubiz(Integer idPedido, String ip) {
        BigDecimal monto = montoPago(pagoPendienteNiubiz(idPedido));
        return Map.of("sessionKey", niubiz.crearSesion(monto, ip),
                "merchantId", niubiz.merchantId(), "purchaseNumber", idPedido.toString(), "amount", monto);
    }

    private Pago pagoPendienteNiubiz(Integer idPedido) {
        return exigirPendienteNiubiz(pagoRepository.findTopByPedido_IdOrderByIdDesc(idPedido));
    }

    private Pago exigirPendienteNiubiz(Pago pago) {
        if (pago == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el pago");
        }
        if (!"PENDIENTE_NIUBIZ".equals(pago.getCodigoAutorizacion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El pago no está pendiente de Niubiz");
        }
        return pago;
    }

    private BigDecimal montoPago(Pago pago) {
        return BigDecimal.valueOf(pago.getMonto()).setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public Pago confirmarPagoNiubiz(Integer idPedido, String transactionToken, String metodoPagoNombre) {
        if (!niubiz.disponible()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Pago en línea no disponible");
        }
        if (transactionToken == null || transactionToken.isBlank() || transactionToken.length() > 512) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token de pago inválido");
        }
        pedidoRepository.findByIdForUpdate(idPedido)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));

        String huellaToken = huellaToken(transactionToken);
        Pago pago = pagoRepository.findTopByPedido_IdOrderByIdDesc(idPedido);
        if (pago != null && "APROBADO".equals(pago.getCodigoAutorizacion())
                && huellaToken.equals(pago.getCodigoTransaccion())) {
            return pago;
        }
        pago = exigirPendienteNiubiz(pago);
        String transactionId;
        try {
            transactionId = niubiz.autorizar(idPedido, montoPago(pago), transactionToken);
        } catch (ResponseStatusException error) {
            LOG.atWarn()
                    .addKeyValue("event_code", "pago_no_confirmado")
                    .addKeyValue("pedido_id", idPedido)
                    .addKeyValue("pago_id", pago.getId())
                    .addKeyValue("estado_http", error.getStatusCode().value())
                    .log("La pasarela no confirmó el pago.");
            throw error;
        }
        pago.setCodigoTransaccion(huellaToken);
        pago.setCodigoAutorizacion("APROBADO");
        pago.setNumeroSeguimiento(transactionId);
        pago.setFechaPago(LocalDateTime.now(ZoneId.systemDefault()));

        Pedido pedido = pago.getPedido();
        pago = pagoRepository.saveAndFlush(pago);

        try {
            List<DetallePedido> detalles = detallePedidoRepository.findByPedidoId(pedido.getId());
            facturaService.generarComprobante(pedido, detalles, pago.getTipoComprobante().getId(), metodoPagoNombre);
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el correo de confirmación del pago ({}: {}).", e.getClass().getSimpleName(), e.getMessage());
        }

        pedidoRealtimeService.publicar("PEDIDO_PAGADO", pedido);
        return pago;
    }

    private String huellaToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
    // --- MÉTODOS AUXILIARES ---
    @Transactional
    public Pago guardar(ReferenciaId pedidoSolicitado, ReferenciaId tipoPago, ReferenciaId tipoComprobante) {
        if (pedidoSolicitado == null || pedidoSolicitado.id() == null || tipoPago == null || tipoPago.id() == null
                || tipoComprobante == null || tipoComprobante.id() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Completa los datos del pago");
        }
        Pedido pedido = pedidoRepository.findByIdForUpdate(pedidoSolicitado.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El pedido especificado no existe"));
        Pago existente = pagoRepository.findTopByPedido_IdOrderByIdDesc(pedido.getId());
        if (existente != null) {
            if (existente.getTipoPago().getId().equals(tipoPago.id())
                    && existente.getTipoComprobante().getId().equals(tipoComprobante.id())) {
                return existente;
            }
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "El pedido ya tiene otro pago");
        }
        Pago pago = new Pago();
        pago.setPedido(pedido);
        pago.setTipoPago(tipoPagoRepository.findById(tipoPago.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de pago no existe")));
        pago.setTipoComprobante(tipoComprobantePagoRepository.findById(tipoComprobante.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de comprobante no existe")));

        double total = pedido.getTotalPedido() != null ? pedido.getTotalPedido() : calcularTotalPedido(pedido);
        pago.setMonto(total);

        pago.setCodigoAutorizacion(String.valueOf(random.nextInt(100_000, 1_000_000)));
        pago.setCodigoTransaccion(String.valueOf(random.nextInt(100_000, 1_000_000)));
        pago.setNumeroSeguimiento("TRX-" + System.currentTimeMillis() + "-" + (100 + random.nextInt(900)));

        Pago savedPago = pagoRepository.save(pago);

        boolean esPedidoLocal = pedido.getCliente() != null && pedido.getCliente().getId() == 1;
        boolean esPedidoWeb = !esPedidoLocal;

        if (esPedidoWeb && pago.getTipoPago().getNombreTipoPago().equalsIgnoreCase("Efectivo")) {
            enviarCorreoConfirmacionEfectivo(pedido);
        }
        pedidoRealtimeService.publicar("PEDIDO_PAGADO", pedido);
        return savedPago;
    }

    private void enviarCorreoConfirmacionEfectivo(Pedido pedido) {
        emailService.enviar(pedido.getCliente().getCorreo(),
                CorreoPlantilla.contraEntrega(pedido, pedido.getDetalles()));
    }

    /** Boletas de este monto o más deben llevar el documento del comprador (SUNAT). */
    private static final double MONTO_BOLETA_CON_DOCUMENTO = 700.0;

    /** Cobro en caja: emite (o reutiliza) el comprobante y registra el cobro en el turno abierto. */
    public FacturaService.ComprobanteEmitido cobrarEnCaja(Integer idPedido, Integer idTipoComprobante,
            String ruc, String razonSocial, String direccion,
            String tipoDocumento, String documento, String nombre, Integer idTipoPago, String usuario) {
        FacturaService.ComprobanteEmitido emitido = emitirComprobanteEnCaja(idPedido, idTipoComprobante, ruc,
                razonSocial, direccion, tipoDocumento, documento, nombre);
        double total = pedidoRepository.findById(idPedido).map(p -> p.getTotalPedido() == null ? 0 : p.getTotalPedido())
                .orElse(0.0);
        cajaTurno.registrarCobro(idPedido, idTipoPago, java.math.BigDecimal.valueOf(total), emitido.numero(),
                emitido.pdf(), usuario);
        return emitido;
    }

    public FacturaService.ComprobanteEmitido emitirComprobanteEnCaja(Integer idPedido, Integer idTipoComprobante,
            String ruc, String razonSocial, String direccion,
            String tipoDocumento, String documento, String nombre) {
        Pedido pedido = pedidoRepository.findById(idPedido)
                .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado."));
        // Un pedido lleva un solo comprobante: si ya se emitió (por ejemplo, al pagar en la web), se reutiliza.
        if (pedido.getComprobanteNumero() != null && !pedido.getComprobanteNumero().isBlank()) {
            return new FacturaService.ComprobanteEmitido(pedido.getComprobanteNumero(), pedido.getComprobanteUrl(), true);
        }
        FacturaService.Adquirente boleta = null;
        if (Integer.valueOf(2).equals(idTipoComprobante)) {
            datosFacturaService.aplicar(pedido, datosFacturaService.validar(ruc, razonSocial, direccion));
            pedido = pedidoRepository.save(pedido);
        } else {
            boleta = adquirenteBoleta(pedido, tipoDocumento, documento, nombre);
        }
        List<DetallePedido> detalles = detallePedidoRepository.findByPedidoId(idPedido);
        return facturaService.emitirEnCaja(pedido, detalles, idTipoComprobante, boleta);
    }

    /**
     * Comprador de la boleta según lo que ingresó el cajero. Sin documento se usa el del cliente registrado
     * (o "Clientes varios"); SUNAT exige el documento cuando la boleta es de S/ 700 o más.
     */
    private FacturaService.Adquirente adquirenteBoleta(Pedido pedido, String tipoDocumento, String documento,
            String nombre) {
        String tipo = tipoDocumento == null ? "" : tipoDocumento.trim().toUpperCase();
        String numero = documento == null ? "" : documento.trim().toUpperCase();
        String denominacion = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (tipo.isEmpty() || "NINGUNO".equals(tipo) || numero.isEmpty()) {
            boolean clienteConDocumento = pedido.getCliente() != null && pedido.getCliente().getNumeroDocumento() != null
                    && !pedido.getCliente().getNumeroDocumento().isBlank();
            double total = pedido.getTotalPedido() != null ? pedido.getTotalPedido() : 0;
            if (!clienteConDocumento && total >= MONTO_BOLETA_CON_DOCUMENTO) {
                throw new IllegalArgumentException("Para boletas de S/ 700 o más, SUNAT exige el DNI o CE del cliente.");
            }
            return null;
        }
        int tipoSunat;
        if ("DNI".equals(tipo)) {
            if (!numero.matches("\\d{8}")) throw new IllegalArgumentException("El DNI debe tener 8 dígitos.");
            tipoSunat = 1;
        } else if ("CE".equals(tipo)) {
            if (!numero.matches("[A-Z0-9]{8,12}")) {
                throw new IllegalArgumentException("El carné de extranjería debe tener entre 8 y 12 caracteres.");
            }
            tipoSunat = 4;
        } else {
            throw new IllegalArgumentException("Tipo de documento no válido.");
        }
        if (denominacion.length() < 3) throw new IllegalArgumentException("Escribe el nombre del cliente.");
        if (denominacion.length() > 100) denominacion = denominacion.substring(0, 100);
        return new FacturaService.Adquirente(tipoSunat, numero, denominacion);
    }

    public List<Pago> listar() {
        return pagoRepository.findAll();
    }

    private double calcularTotalPedido(Pedido pedido) {
        double total = 0;
        List<DetallePedido> detalles = pedido.getDetalles();
        if (detalles == null || detalles.isEmpty()) {
            detalles = detallePedidoRepository.findByPedidoId(pedido.getId());
        }
        if (detalles != null) {
            for (DetallePedido d : detalles)
                total += d.getSubtotal().doubleValue();
        }
        return total;
    }

    public List<Pago> listarPorPedido(Integer idPedido) {
        return pagoRepository.findByPedido_Id(idPedido);
    }

    public List<Pago> listarPorCliente(Integer idCliente) {
        return pagoRepository.findByPedido_Cliente_Id(idCliente);
    }
}
