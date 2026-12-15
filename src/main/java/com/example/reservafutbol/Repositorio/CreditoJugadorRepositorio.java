package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.CreditoJugador;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CreditoJugadorRepositorio extends JpaRepository<CreditoJugador, Long> {

    @Query("SELECT c FROM CreditoJugador c WHERE c.usuario.id = :usuarioId AND c.activo = true ORDER BY c.fechaCreacion DESC")
    List<CreditoJugador> findByUsuarioIdAndActivoTrueOrderByFechaCreacionDesc(@Param("usuarioId") Long usuarioId);

    @Query("SELECT c FROM CreditoJugador c WHERE c.usuario.id = :usuarioId AND c.complejo.id = :complejoId AND c.activo = true ORDER BY c.fechaCreacion ASC")
    List<CreditoJugador> findByUsuarioIdAndComplejoIdAndActivoTrueOrderByFechaCreacionAsc(
            @Param("usuarioId") Long usuarioId, @Param("complejoId") Long complejoId);

    boolean existsByReservaOrigenId(Long reservaOrigenId);
}
