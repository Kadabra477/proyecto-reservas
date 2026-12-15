package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.VentaCantina;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface VentaCantinaRepositorio extends JpaRepository<VentaCantina, Long> {

    @Query("SELECT v FROM VentaCantina v WHERE v.complejo.id = :complejoId AND v.fechaHora BETWEEN :desde AND :hasta ORDER BY v.fechaHora DESC")
    List<VentaCantina> findByComplejoIdAndFechaHoraBetweenOrderByFechaHoraDesc(
            @Param("complejoId") Long complejoId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta);

    @Query("SELECT v FROM VentaCantina v WHERE v.complejo.id = :complejoId ORDER BY v.fechaHora DESC")
    List<VentaCantina> findByComplejoIdOrderByFechaHoraDesc(@Param("complejoId") Long complejoId);

    @Query("SELECT v FROM VentaCantina v WHERE v.reserva.id = :reservaId")
    List<VentaCantina> findByReservaId(@Param("reservaId") Long reservaId);
}
