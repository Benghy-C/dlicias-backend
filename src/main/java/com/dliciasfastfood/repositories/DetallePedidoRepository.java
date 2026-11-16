package com.dliciasfastfood.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import com.dliciasfastfood.entities.DetallePedido;

public interface DetallePedidoRepository extends JpaRepository<DetallePedido, Integer> {

    boolean existsByProducto_Id(Integer idProducto);
    List<DetallePedido> findByPedidoId(Integer idPedido);

}
