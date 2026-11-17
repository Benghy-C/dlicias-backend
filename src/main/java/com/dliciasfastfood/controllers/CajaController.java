package com.dliciasfastfood.controllers;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dliciasfastfood.services.CajaTurnoService;

/** Cobros del turno y cierre de caja (cajero y administrador; protegido en WebSecurityConfig). */
@RestController
@RequestMapping("/caja")
public class CajaController {

    public record SolicitudCierre(BigDecimal fondoInicial, BigDecimal efectivoContado, String nota) {
    }

    private final CajaTurnoService caja;

    public CajaController(CajaTurnoService caja) {
        this.caja = caja;
    }

    @GetMapping("/jornada")
    public CajaTurnoService.Jornada jornada() {
        return caja.jornada();
    }

    @PostMapping("/cierre")
    public CajaTurnoService.Cierre cerrar(@RequestBody SolicitudCierre solicitud, Principal usuario) {
        return caja.cerrar(solicitud.fondoInicial(), solicitud.efectivoContado(), solicitud.nota(),
                usuario == null ? null : usuario.getName());
    }

    @GetMapping("/cierres")
    public List<CajaTurnoService.Cierre> cierres(@RequestParam(defaultValue = "10") int limite) {
        return caja.cierres(limite);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> datoInvalido(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", error.getMessage()));
    }
}
