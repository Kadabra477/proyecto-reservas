package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.ProductoCantina;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductoCantinaRepositorio extends JpaRepository<ProductoCantina, Long> {

    @Query("SELECT p FROM ProductoCantina p WHERE p.complejo.id = :complejoId AND p.activo = true ORDER BY p.categoria ASC, p.nombre ASC")
    List<ProductoCantina> findByComplejoIdAndActivoTrueOrderByCategoriaAscNombreAsc(@Param("complejoId") Long complejoId);

    @Query("SELECT p FROM ProductoCantina p WHERE p.complejo.id = :complejoId")
    List<ProductoCantina> findByComplejoId(@Param("complejoId") Long complejoId);
}
