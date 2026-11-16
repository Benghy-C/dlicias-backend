package com.dliciasfastfood.security;

import com.dliciasfastfood.repositories.PedidoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@Component
public class AccesoCliente {
    private final PedidoRepository pedidos;

    public AccesoCliente(PedidoRepository pedidos) {
        this.pedidos = pedidos;
    }

    public void verificarCliente(Integer id) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("CLIENTE"))
                && (id == null || id == 1 || !Objects.equals(id, auth.getDetails()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    public void verificarPedido(Integer id) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("CLIENTE"))) {
            verificarCliente(pedidos.findById(id).map(p -> p.getCliente().getId()).orElse(null));
        }
    }
}
