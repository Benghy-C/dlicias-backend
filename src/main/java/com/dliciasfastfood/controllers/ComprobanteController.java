package com.dliciasfastfood.controllers;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dliciasfastfood.services.DatosFacturaService;
import com.dliciasfastfood.services.DatosFacturaService.DatosFactura;

@RestController
@RequestMapping("/comprobantes")
public class ComprobanteController {

    private final DatosFacturaService datosFactura;

    public ComprobanteController(DatosFacturaService datosFactura) {
        this.datosFactura = datosFactura;
    }

    /** Valida un RUC y devuelve la razón social y dirección oficiales para mostrarlas antes de facturar. */
    @GetMapping("/ruc/{ruc}")
    public ResponseEntity<Object> consultarRuc(@PathVariable String ruc) {
        try {
            if (!datosFactura.consultaDisponible()) {
                // Sin consulta a SUNAT: se valida el formato y la razón social se escribe a mano.
                String numero = datosFactura.validarFormato(ruc);
                return ResponseEntity.ok(Map.of("ruc", numero, "consultaDisponible", false));
            }
            DatosFactura datos = datosFactura.validar(ruc, null, null);
            return ResponseEntity.ok(Map.of(
                    "ruc", datos.ruc(),
                    "razonSocial", datos.razonSocial(),
                    "direccion", datos.direccion() != null ? datos.direccion() : "",
                    "consultaDisponible", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
        }
    }
}
