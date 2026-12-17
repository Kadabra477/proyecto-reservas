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
import java.util.List;

@Service
public class ScheduledJobsService {

    private static final Logger log = LoggerFactory.getLogger(ScheduledJobsService.class);
    private static final ZoneId ARGENTINA_ZONE = ZoneId.of("America/Argentina/Buenos_Aires");

    @Autowired
    private ReservaRepositorio reservaRepositorio;

    @Autowired(required = false)
    private ListaEsperaServicio listaEsperaServicio;

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired(required = false)
    private WhatsAppBotService whatsAppBotService;

    @Scheduled(fixedDelay = 300000)
    @Transactional
    public int expirarBloqueosVencidos() {
        LocalDateTime ahora = LocalDateTime.now();
        List<Reserva> vencidas = reservaRepositorio.findBloqueosTempVencidos(ahora);
        int count = 0;
        for (Reserva r : vencidas) {
            r.setEstado("expirada");
            r.setBloqueoTemporalHasta(null);
            reservaRepositorio.save(r);
            count++;
            if (listaEsperaServicio != null) {
                try {
                    listaEsperaServicio.notificarSiSeLibera(r);
                } catch (Exception ignored) {}
            }
        }
        if (count > 0) {
            log.info("Scheduler: {} reservas temporales impagas expiradas y liberadas.", count);
        }
        return count;
    }

    @Scheduled(fixedDelay = 900000)
    @Transactional
    public int enviarRecordatoriosProximos() {
        LocalDateTime ahoraArg = LocalDateTime.now(ARGENTINA_ZONE);
        LocalDateTime hastaArg = ahoraArg.plusHours(2).plusMinutes(15);
        List<Reserva> proximas = reservaRepositorio.findProximasSinRecordatorio(ahoraArg, hastaArg);
        int enviados = 0;
        for (Reserva r : proximas) {
            r.setRecordatorioEnviado(true);
            reservaRepositorio.save(r);
            String email = r.getUserEmail();
            if ((email == null || email.isBlank()) && r.getUsuario() != null) {
                email = r.getUsuario().getUsername();
            }
            if (email != null && !email.isBlank() && emailService != null) {
                emailService.sendReservationReminderNotification(email, r);
                enviados++;
            }
            if (whatsAppBotService != null) {
                whatsAppBotService.notificarRecordatorioTurno(r);
            }
        }
        if (enviados > 0) {
            log.info("Scheduler: {} recordatorios de turnos próximos despachados.", enviados);
        }
        return enviados;
    }
}
