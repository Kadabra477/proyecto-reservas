package com.example.reservafutbol.Servicio;

import com.example.reservafutbol.Modelo.Complejo;
import com.example.reservafutbol.Modelo.CreditoJugador;
import com.example.reservafutbol.Modelo.User;
import com.example.reservafutbol.Repositorio.CreditoJugadorRepositorio;
import com.example.reservafutbol.Repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CreditoJugadorServicio {

    private static final Logger log = LoggerFactory.getLogger(CreditoJugadorServicio.class);

    @Autowired
    private CreditoJugadorRepositorio creditoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Transactional
    public CreditoJugador otorgarCredito(User usuario, Complejo complejo, BigDecimal monto, String motivo, Long reservaOrigenId) {
        if (usuario == null || complejo == null || monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        if (reservaOrigenId != null && creditoRepositorio.existsByReservaOrigenId(reservaOrigenId)) {
            return null;
        }
        CreditoJugador credito = CreditoJugador.builder()
                .usuario(usuario)
                .complejo(complejo)
                .montoOriginal(monto)
                .montoDisponible(monto)
                .motivo(motivo != null && !motivo.isBlank() ? motivo : "Saldo a favor por reprogramación")
                .reservaOrigenId(reservaOrigenId)
                .fechaCreacion(LocalDateTime.now())
                .activo(true)
                .build();
        CreditoJugador guardado = creditoRepositorio.save(credito);
        log.info("Crédito #{} acreditado a {} por ${} en '{}'", guardado.getId(), usuario.getUsername(), monto, complejo.getNombre());
        return guardado;
    }

    @Transactional(readOnly = true)
    public BigDecimal consultarSaldoDisponible(Long usuarioId, Long complejoId) {
        if (usuarioId == null || complejoId == null) return BigDecimal.ZERO;
        return creditoRepositorio.findByUsuarioIdAndComplejoIdAndActivoTrueOrderByFechaCreacionAsc(usuarioId, complejoId)
                .stream()
                .map(CreditoJugador::getMontoDisponible)
                .filter(m -> m != null && m.compareTo(BigDecimal.ZERO) > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(readOnly = true)
    public BigDecimal consultarSaldoDisponiblePorUsername(String username, Long complejoId) {
        if (username == null || complejoId == null) return BigDecimal.ZERO;
        return usuarioRepositorio.findByUsername(username)
                .map(u -> consultarSaldoDisponible(u.getId(), complejoId))
                .orElse(BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public List<CreditoJugador> listarCreditosUsuario(String username) {
        User u = usuarioRepositorio.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));
        return creditoRepositorio.findByUsuarioIdAndActivoTrueOrderByFechaCreacionDesc(u.getId());
    }

    @Transactional
    public BigDecimal consumirCredito(Long usuarioId, Long complejoId, BigDecimal montoMaximoAConsumir) {
        if (usuarioId == null || complejoId == null || montoMaximoAConsumir == null
                || montoMaximoAConsumir.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        List<CreditoJugador> creditos = creditoRepositorio
                .findByUsuarioIdAndComplejoIdAndActivoTrueOrderByFechaCreacionAsc(usuarioId, complejoId);
        BigDecimal restantePorCubrir = montoMaximoAConsumir;
        BigDecimal totalConsumido = BigDecimal.ZERO;

        for (CreditoJugador c : creditos) {
            if (restantePorCubrir.compareTo(BigDecimal.ZERO) <= 0) break;
            BigDecimal disp = c.getMontoDisponible() != null ? c.getMontoDisponible() : BigDecimal.ZERO;
            if (disp.compareTo(BigDecimal.ZERO) <= 0) {
                c.setActivo(false);
                creditoRepositorio.save(c);
                continue;
            }
            BigDecimal descuento = disp.min(restantePorCubrir);
            BigDecimal nuevoDisp = disp.subtract(descuento);
            c.setMontoDisponible(nuevoDisp);
            if (nuevoDisp.compareTo(BigDecimal.ZERO) <= 0) {
                c.setActivo(false);
            }
            creditoRepositorio.save(c);
            totalConsumido = totalConsumido.add(descuento);
            restantePorCubrir = restantePorCubrir.subtract(descuento);
        }
        return totalConsumido;
    }
}
