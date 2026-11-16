package com.dliciasfastfood.contracts;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EmpleadoRequest(String nombre, String apellido, String usuarioLogin,
        String contrasenaHash, RolRequest rol) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RolRequest(Integer idRol) {}
}
