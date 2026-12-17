package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.ListaEsperaTurno;
import com.example.reservafutbol.Modelo.Reserva;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.ComplejoRepositorio;
import com.example.reservafutbol.Repositorio.ListaEsperaRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class ListaEsperaServicio {

    private static final Logger log = LoggerFactory.getLogger(ListaEsperaServicio.class);

    @Autowired
    private ListaEsperaRepositorio listaEsperaRepositorio;

    @Autowired
    private ComplejoRepositorio complejoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired(required = false)
    private WhatsAppBotService whatsAppBotService;

    @Transactional
    public ListaEsperaTurno anotar(Long complejoId, String tipoCancha, LocalDate fecha, LocalTime hora,
                                   String nombreCliente, String email, String telefono, String requesterUsername) {
        if (complejoId == null || tipoCancha == null || fecha == null || hora == null) {
            throw new IllegalArgumentException("Datos de turno incompletos para lista de espera.");
        }
        Complejo complejo = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));

        User usuario = (requesterUsername != null)
                ? usuarioRepositorio.findByUsername(requesterUsername).orElse(null)
                : null;

        String cleanEmail = (email != null && !email.isBlank())
                ? email.trim()
                : (usuario != null ? usuario.getUsername() : null);
        if (cleanEmail == null || cleanEmail.isBlank()) {
            throw new IllegalArgumentException("Necesitamos tu email para avisarte si se libera la cancha.");
        }

        if (listaEsperaRepositorio.existsByComplejoIdAndTipoCanchaAndFechaAndHoraAndEmailIgnoreCaseAndActivoTrue(
                complejoId, tipoCancha, fecha, hora, cleanEmail)) {
            throw new IllegalStateException("Ya estás anotado en la lista de espera para ese horario.");
        }

        String cleanNombre = (nombreCliente != null && !nombreCliente.isBlank())
                ? nombreCliente.trim()
                : (usuario != null ? usuario.getNombreCompleto() : "Jugador");
        String cleanTel = (telefono != null && !telefono.isBlank())
                ? telefono.trim()
                : (usuario != null && usuario.getTelefono() != null ? usuario.getTelefono() : "");

        ListaEsperaTurno registro = ListaEsperaTurno.builder()
                .complejo(complejo)
                .usuario(usuario)
                .nombreCliente(cleanNombre)
                .email(cleanEmail)
                .telefono(cleanTel)
                .tipoCancha(tipoCancha)
                .fecha(fecha)
                .hora(hora)
                .notificado(false)
                .activo(true)
                .fechaCreacion(LocalDateTime.now())
                .build();

        return listaEsperaRepositorio.save(registro);
    }

    @Transactional
    public void notificarSiSeLibera(Reserva reservaLiberada) {
        if (reservaLiberada == null || reservaLiberada.getComplejo() == null || reservaLiberada.getFechaHora() == null) {
            return;
        }
        LocalDate fecha = reservaLiberada.getFechaHora().toLocalDate();
        LocalTime hora = reservaLiberada.getFechaHora().toLocalTime();
        List<ListaEsperaTurno> interesados = listaEsperaRepositorio
                .findByComplejoIdAndTipoCanchaAndFechaAndHoraAndActivoTrueAndNotificadoFalse(
                        reservaLiberada.getComplejo().getId(),
                        reservaLiberada.getTipoCanchaReservada(),
                        fecha,
                        hora
                );
        if (interesados.isEmpty()) return;

        String fechaHoraTexto = reservaLiberada.getFechaHora().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm 'hs'"));
        for (ListaEsperaTurno item : interesados) {
            item.setNotificado(true);
            listaEsperaRepositorio.save(item);
            if (emailService != null && item.getEmail() != null && !item.getEmail().isBlank()) {
                emailService.sendWaitlistSlotAvailableNotification(
                        item.getEmail(),
                        reservaLiberada.getComplejo().getNombre(),
                        reservaLiberada.getComplejo().getSlug(),
                        item.getTipoCancha(),
                        fechaHoraTexto,
                        item.getNombreCliente()
                );
            }
            if (whatsAppBotService != null) {
                whatsAppBotService.notificarCupoLiberadoListaEspera(item, reservaLiberada.getComplejo(), fechaHoraTexto);
            }
        }
        log.info("Lista de espera notificada ({} jugadores) por liberación de {} el {} {} en {}",
                interesados.size(), reservaLiberada.getTipoCanchaReservada(), fecha, hora, reservaLiberada.getComplejo().getNombre());
    }

    @Transactional(readOnly = true)
    public List<ListaEsperaTurno> listarMisAlertas(String username) {
        User u = usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));
        return listaEsperaRepositorio.findByUsuarioIdAndActivoTrueOrderByFechaAscHoraAsc(u.getId());
    }

    @Transactional(readOnly = true)
    public List<ListaEsperaTurno> listarPorComplejo(Long complejoId, String requesterUsername) {
        Complejo c = complejoRepositorio.findById(complejoId)
                .orElseThrow(() -> new IllegalArgumentException("Complejo no encontrado con ID: " + complejoId));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));
        ComplejoAccessUtil.verificarPermisoGestion(c, u, "No tenés permisos para ver la lista de espera de este complejo.");
        return listaEsperaRepositorio.findByComplejoIdAndActivoTrueOrderByFechaAscHoraAsc(complejoId);
    }

    @Transactional
    public void cancelarAlerta(Long alertaId, String requesterUsername) {
        ListaEsperaTurno item = listaEsperaRepositorio.findById(alertaId)
                .orElseThrow(() -> new IllegalArgumentException("Alerta no encontrada"));
        User u = usuarioRepositorio.findByUsername(requesterUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + requesterUsername));
        boolean esDueño = item.getUsuario() != null && item.getUsuario().getId().equals(u.getId());
        if (!esDueño && !ComplejoAccessUtil.tienePermisoGestion(item.getComplejo(), u)) {
            throw new SecurityException("No tenés permisos para cancelar esta alerta.");
        }
        item.setActivo(false);
        listaEsperaRepositorio.save(item);
    }
}
