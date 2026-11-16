package com.dliciasfastfood.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dliciasfastfood.entities.EstadoEmpleado;
import com.dliciasfastfood.services.EstadoEmpleadoService;

@RestController
@RequestMapping("/estadoempleado")
public class EstadoEmpleadoController {

    private final EstadoEmpleadoService estadoEmpleadoService;

    public EstadoEmpleadoController(EstadoEmpleadoService estadoEmpleadoService) {
        this.estadoEmpleadoService = estadoEmpleadoService;
    }

    // Listar Estados del Empleado
    @GetMapping
    public List<EstadoEmpleado> listarEstados() {
        return estadoEmpleadoService.listarEstadosDeEmpleado();
    }
}
