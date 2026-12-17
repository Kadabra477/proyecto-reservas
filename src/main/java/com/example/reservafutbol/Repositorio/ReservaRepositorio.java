package com.example.reservafutbol.Repositorio;

import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Modelo.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReservaRepositorio extends JpaRepository<Reserva, Long> {

    @Query("SELECT r FROM Reserva r WHERE r.complejo.id = :complejoId AND r.tipoCanchaReservada = :tipoCancha AND " +
            "r.fechaHora >= :searchStart AND r.fechaHora < :endTime AND " +
            "(LOWER(r.estado) IN ('confirmada', 'pagada', 'pagada_total', 'seniada', 'pendiente_pago_efectivo', 'pendiente_verificacion_transferencia') OR " +
            " (LOWER(r.estado) IN ('pendiente', 'pendiente_pago_mp', 'bloqueo_temporal') AND " +
            "  r.bloqueoTemporalHasta IS NOT NULL AND r.bloqueoTemporalHasta > :now))")
    List<Reserva> findCandidateConflictingReservations(
            @Param("complejoId") Long complejoId,
            @Param("tipoCancha") String tipoCancha,
            @Param("searchStart") LocalDateTime searchStart,
            @Param("endTime") LocalDateTime endTime,
            @Param("now") LocalDateTime now
    );

    default List<Reserva> findConflictingReservationsForPool(
            Long complejoId,
            String tipoCancha,
            LocalDateTime startTime,
            LocalDateTime endTime) {
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("America/Argentina/Buenos_Aires"));
        LocalDateTime searchStart = startTime.minusHours(4);
        return findCandidateConflictingReservations(complejoId, tipoCancha, searchStart, endTime, now)
                .stream()
                .filter(r -> {
                    int dur = r.getDuracionMinutos() != null ? r.getDuracionMinutos() : 60;
                    LocalDateTime rEnd = r.getFechaHora().plusMinutes(dur);
                    return r.getFechaHora().isBefore(endTime) && rEnd.isAfter(startTime);
                })
                .collect(java.util.stream.Collectors.toList());
    }

    @Query("SELECT r FROM Reserva r WHERE r.complejo.id = :complejoId AND r.tipoCanchaReservada = :tipoCancha AND " +
            "r.fechaHora >= :dayStart AND r.fechaHora < :dayEnd AND " +
            "(LOWER(r.estado) IN ('confirmada', 'pagada', 'pagada_total', 'seniada', 'pendiente_pago_efectivo', 'pendiente_verificacion_transferencia') OR " +
            " (LOWER(r.estado) IN ('pendiente_pago_mp', 'bloqueo_temporal') AND " +
            "  r.bloqueoTemporalHasta IS NOT NULL AND r.bloqueoTemporalHasta > :now))")
    List<Reserva> findOccupiedSlotsInRange(
            @Param("complejoId") Long complejoId,
            @Param("tipoCancha") String tipoCancha,
            @Param("dayStart") LocalDateTime dayStart,
            @Param("dayEnd") LocalDateTime dayEnd,
            @Param("now") LocalDateTime now
    );

    default List<Reserva> findOccupiedSlotsByComplejoAndTipoCanchaAndDate(
            Long complejoId,
            String tipoCancha,
            LocalDate fecha) {
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("America/Argentina/Buenos_Aires"));
        return findOccupiedSlotsInRange(
                complejoId,
                tipoCancha,
                fecha.atStartOfDay(),
                fecha.plusDays(1).atStartOfDay(),
                now
        );
    }

    @EntityGraph(attributePaths = {"usuario", "complejo"})
    List<Reserva> findByComplejoIdIn(List<Long> complejoIds);

    @EntityGraph(attributePaths = {"usuario", "complejo"})
    List<Reserva> findByComplejoId(Long complejoId);

    @EntityGraph(attributePaths = {"usuario", "complejo"})
    List<Reserva> findByComplejoIdAndEstado(Long complejoId, String estado);

    @EntityGraph(attributePaths = {"usuario", "complejo"})
    List<Reserva> findByUsuario(User usuario);

    Reserva findByPreferenceId(String preferenceId);

    @Override
    @EntityGraph(attributePaths = {"usuario", "complejo"})
    List<Reserva> findAll();

    @Override
    @EntityGraph(attributePaths = {"usuario", "complejo"})
    Optional<Reserva> findById(Long id);

    /**
     * Busca reservas con bloqueo temporal vencido que deben ser liberadas.
     * Un bloqueo está vencido si bloqueoTemporalHasta < ahora Y el estado
     * es pendiente_pago_mp o bloqueo_temporal (no se pasó al pago).
     */
    @Query("SELECT r FROM Reserva r WHERE " +
           "r.bloqueoTemporalHasta IS NOT NULL AND " +
           "r.bloqueoTemporalHasta < :ahora AND " +
           "(r.estado = 'pendiente_pago_mp' OR r.estado = 'bloqueo_temporal' OR r.estado = 'pendiente')")
    List<Reserva> findBloqueosTempVencidos(@Param("ahora") LocalDateTime ahora);

    @EntityGraph(attributePaths = {"usuario", "complejo"})
    @Query("SELECT r FROM Reserva r WHERE r.telefono LIKE %:phoneSuffix% AND " +
           "LOWER(r.estado) IN ('confirmada', 'pagada', 'pagada_total', 'seniada', 'pendiente_pago_efectivo', 'pendiente_verificacion_transferencia')")
    List<Reserva> findActivasByTelefonoSuffix(@Param("phoneSuffix") String phoneSuffix);

    @EntityGraph(attributePaths = {"usuario", "complejo"})
    @Query("SELECT r FROM Reserva r WHERE (r.recordatorioEnviado IS NULL OR r.recordatorioEnviado = false) AND " +
           "r.fechaHora BETWEEN :desde AND :hasta AND " +
           "LOWER(r.estado) IN ('confirmada', 'pagada', 'pagada_total', 'seniada', 'pendiente_pago_efectivo')")
    List<Reserva> findProximasSinRecordatorio(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
