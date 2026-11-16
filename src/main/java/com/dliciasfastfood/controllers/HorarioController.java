package com.dliciasfastfood.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dliciasfastfood.services.HorarioAtencionService;

@RestController
public class HorarioController {

    private final HorarioAtencionService horario;

    public HorarioController(HorarioAtencionService horario) {
        this.horario = horario;
    }

    /** Público: la carta lo usa para mostrar si el local está abierto. */
    @GetMapping("/horario")
    public HorarioAtencionService.Estado estado() {
        return horario.estado();
    }
}
