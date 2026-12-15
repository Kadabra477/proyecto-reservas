package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.CuponDescuento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CuponDescuentoRepositorio extends JpaRepository<CuponDescuento, Long> {
    List<CuponDescuento> findByComplejoIdOrderByIdDesc(Long complejoId);
    Optional<CuponDescuento> findByComplejoIdAndCodigoIgnoreCaseAndActivoTrue(Long complejoId, String codigo);
}
