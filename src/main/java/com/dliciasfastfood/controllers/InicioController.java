package com.dliciasfastfood.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InicioController {

    @GetMapping("/")
    public String home() {
        return "Backend BroasteriaFastFood está funcionando correctamente.";
    }
}
