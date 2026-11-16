package com.dliciasfastfood.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dliciasfastfood.entities.Pago;

public interface PagoRepository extends JpaRepository<Pago, Integer> {

    List<Pago> findByPedido_Id(Integer idPedido);

    List<Pago> findByPedido_Cliente_Id(Integer idCliente);

    @org.springframework.data.jpa.repository.Query("""
            select p.pedido.id from Pago p
            where p.pedido.cliente.id = :idCliente and p.codigoAutorizacion = 'PENDIENTE_NIUBIZ'
            order by p.pedido.id
            """)
    List<Integer> findPedidosPendientesNiubiz(Integer idCliente);

    Pago findTopByPedido_IdOrderByIdDesc(Integer idPedido);

    boolean existsByPedido_Id(Integer idPedido);
}
