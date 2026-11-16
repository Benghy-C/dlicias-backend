package com.dliciasfastfood.controllers;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.dliciasfastfood.services.HorarioAtencionService;
import com.dliciasfastfood.services.HorarioCalculo;

@RestController
public class HorarioController {

    /** minutos == null: pausa hasta reanudar a mano. */
    public record SolicitudPausa(Integer minutos, String motivo) {
    }

    private final HorarioAtencionService horario;

    public HorarioController(HorarioAtencionService horario) {
        this.horario = horario;
    }

    /** Público: la carta y el carrito lo usan para saber si se puede pedir. */
    @GetMapping("/horario")
    public HorarioCalculo.Estado estado() {
        return horario.estado();
    }

    // ===== Administrador (protegido en WebSecurityConfig) =====

    @GetMapping("/horario/config")
    public HorarioAtencionService.Configuracion configuracion() {
        return horario.configuracion();
    }

    @PutMapping("/horario/semana")
    public HorarioAtencionService.Configuracion guardarSemana(@RequestBody List<HorarioAtencionService.DiaSemana> dias) {
        horario.guardarSemana(dias);
        return horario.configuracion();
    }

    @PutMapping("/horario/especiales")
    public HorarioAtencionService.Configuracion guardarEspecial(@RequestBody HorarioAtencionService.DiaEspecial especial) {
        horario.guardarEspecial(especial);
        return horario.configuracion();
    }

    @DeleteMapping("/horario/especiales/{fecha}")
    public HorarioAtencionService.Configuracion eliminarEspecial(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        horario.eliminarEspecial(fecha);
        return horario.configuracion();
    }

    @PostMapping("/horario/pausa")
    public HorarioAtencionService.Configuracion pausar(@RequestBody SolicitudPausa solicitud, Principal usuario) {
        horario.pausar(solicitud.minutos(), solicitud.motivo(), usuario == null ? null : usuario.getName());
        return horario.configuracion();
    }

    @DeleteMapping("/horario/pausa")
    public HorarioAtencionService.Configuracion reanudar(Principal usuario) {
        horario.reanudar(usuario == null ? null : usuario.getName());
        return horario.configuracion();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> datoInvalido(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", error.getMessage()));
    }
}
