package com.dliciasfastfood.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dliciasfastfood.entities.StockMovimiento;

public interface StockMovimientoRepository extends JpaRepository<StockMovimiento, Integer> {

    List<StockMovimiento> findTop30ByProducto_IdOrderByFechaDesc(Integer idProducto);
}
