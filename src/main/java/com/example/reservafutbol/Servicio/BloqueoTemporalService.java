package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Repositorio.ReservaRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Servicio que gestiona el bloqueo temporal de turnos durante el proceso de pago.
 *
 * Flujo:
 * 1. Al iniciar checkout, un turno se bloquea por 10 minutos (estado "pendiente_pago_mp" o "bloqueo_temporal").
 * 2. Si el pago no se completa en 10 minutos, este scheduler libera el bloqueo
 *    y deja el turno disponible nuevamente para otros usuarios.
 * 3. El scheduler corre cada 5 minutos para detectar bloqueos vencidos.
 */
@Service
public class BloqueoTemporalService {

    private static final Logger log = LoggerFactory.getLogger(BloqueoTemporalService.class);
    private static final ZoneId ARGENTINA_ZONE_ID = ZoneId.of("America/Argentina/Buenos_Aires");

    @Autowired
    private ReservaRepositorio reservaRepositorio;

    /**
     * Libera bloqueos temporales vencidos.
     * Se ejecuta cada 5 minutos (cron cada 5 minutos).
     */
    @Scheduled(cron = "0 */5 * * * *")
    @Transactional
    public void liberarBloqueosTempVencidos() {
        LocalDateTime ahora = ZonedDateTime.now(ARGENTINA_ZONE_ID).toLocalDateTime();

        // Buscar reservas con bloqueo activo pero ya vencido
        List<Reserva> bloqueosVencidos = reservaRepositorio.findBloqueosTempVencidos(ahora);

        if (bloqueosVencidos.isEmpty()) {
            log.debug("Scheduler BloqueoTemp: no hay bloqueos temporales vencidos. ({})", ahora);
            return;
        }

        log.info("Scheduler BloqueoTemp: liberando {} bloqueos temporales vencidos.", bloqueosVencidos.size());

        for (Reserva reserva : bloqueosVencidos) {
            log.info("  → Liberando reserva ID={} (estado={}, bloqueo hasta={})",
                    reserva.getId(), reserva.getEstado(), reserva.getBloqueoTemporalHasta());

            // Cancelar la reserva de pago abandonada para liberar el turno
            reserva.setEstado("cancelada");
            reserva.setBloqueoTemporalHasta(null);
            reserva.setPagada(false);

            String nota = "Bloqueo temporal vencido — turno liberado automáticamente el " + ahora;
            reserva.setNotasAdmin(
                reserva.getNotasAdmin() == null ? nota : reserva.getNotasAdmin() + " | " + nota
            );

            reservaRepositorio.save(reserva);
        }

        log.info("Scheduler BloqueoTemp: {} bloqueos liberados correctamente.", bloqueosVencidos.size());
    }

    /**
     * Crea o extiende el bloqueo temporal de una reserva por N minutos.
     * @param reservaId ID de la reserva a bloquear.
     * @param minutos   Duración del bloqueo (generalmente 10 minutos).
     */
    @Transactional
    public Reserva establecerBloqueo(Long reservaId, int minutos) {
        Reserva reserva = reservaRepositorio.findById(reservaId)
                .orElseThrow(() -> new IllegalArgumentException("Reserva no encontrada: " + reservaId));

        LocalDateTime hasta = ZonedDateTime.now(ARGENTINA_ZONE_ID).toLocalDateTime().plusMinutes(minutos);
        reserva.setBloqueoTemporalHasta(hasta);

        log.info("Bloqueo temporal establecido para reserva ID={} hasta {}", reservaId, hasta);
        return reservaRepositorio.save(reserva);
    }
}
