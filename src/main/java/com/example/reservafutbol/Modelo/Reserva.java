package com.example.reservafutbol.Modelo;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "reservas")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class Reserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "preference_id")
    private String preferenceId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private User usuario;

    @Column(name = "user_email", nullable = false)
    private String userEmail;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "complejo_id", referencedColumnName = "id", nullable = false)
    private Complejo complejo;

    @Column(name = "complejo_nombre")
    private String complejoNombre;

    @Column(name = "tipo_cancha_reservada", nullable = false)
    private String tipoCanchaReservada;

    @Column(name = "nombre_cancha_asignada")
    private String nombreCanchaAsignada;

    private String cliente;
    private String dni;
    private String telefono;

    @Column(nullable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false)
    @Builder.Default
    private Integer duracionMinutos = 60;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precio;

    // Desglose de montos y modalidades de cobro
    @Column(precision = 10, scale = 2)
    private BigDecimal montoTotal;

    @Column(precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal montoPagado = BigDecimal.ZERO;

    @Column(precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal saldoPendiente = BigDecimal.ZERO;

    @Builder.Default
    private String tipoCobro = "TOTAL"; // "SENA" o "TOTAL"

    private String comprobanteTransferenciaUrl;

    // Concurrency Lock: Bloqueo de 10 minutos mientras se abona
    private LocalDateTime bloqueoTemporalHasta;

    private Boolean pagada;

    @Column(nullable = false)
    @Builder.Default
    private String estado = "pendiente";

    private String metodoPago; // "mercadopago", "transferencia", "efectivo"
    private LocalDateTime fechaPago;
    private String mercadoPagoPaymentId;

    @Column(columnDefinition = "TEXT")
    private String notas;

    @Column(columnDefinition = "TEXT")
    private String notasAdmin;

    @Column(precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal descuentoAplicado = BigDecimal.ZERO;

    private String codigoCupon;

    @Column(columnDefinition = "TEXT")
    private String adicionalesSeleccionados;

    @Column(precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal montoAdicionales = BigDecimal.ZERO;

    @Column(precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal creditoAplicado = BigDecimal.ZERO;

    @Builder.Default
    private Boolean recordatorioEnviado = false;

    @PrePersist
    @PreUpdate
    public void updateComplejoNombreAndEstado() {
        if (this.complejo != null) {
            this.complejoNombre = this.complejo.getNombre();
        }

        if (this.duracionMinutos == null) {
            this.duracionMinutos = (this.complejo != null && this.complejo.getDuracionTurnoMinutos() != null)
                    ? this.complejo.getDuracionTurnoMinutos()
                    : 60;
        }

        if (this.montoTotal == null && this.precio != null) {
            this.montoTotal = this.precio;
        } else if (this.precio == null && this.montoTotal != null) {
            this.precio = this.montoTotal;
        }

        if (this.montoPagado == null) {
            this.montoPagado = BigDecimal.ZERO;
        }

        if (this.montoTotal != null) {
            this.saldoPendiente = this.montoTotal.subtract(this.montoPagado);
            if (this.saldoPendiente.compareTo(BigDecimal.ZERO) < 0) {
                this.saldoPendiente = BigDecimal.ZERO;
            }
        }

        // Estados terminales o administrativos explícitos tienen máxima prioridad
        if ("cancelada".equalsIgnoreCase(this.estado) ||
            "rechazada_pago_mp".equalsIgnoreCase(this.estado) ||
            "expirada".equalsIgnoreCase(this.estado)) {
            return;
        }

        // Si ya está en un estado específico avanzado, respetarlo
        if ("seniada".equalsIgnoreCase(this.estado) ||
            "pendiente_verificacion_transferencia".equalsIgnoreCase(this.estado) ||
            "pagada_total".equalsIgnoreCase(this.estado) ||
            "pagada".equalsIgnoreCase(this.estado)) {
            return;
        }

        if (Boolean.TRUE.equals(this.pagada)) {
            if ("SENA".equalsIgnoreCase(this.tipoCobro) && this.saldoPendiente.compareTo(BigDecimal.ZERO) > 0) {
                this.estado = "seniada";
            } else {
                this.estado = "pagada";
            }
        } else if ("confirmada".equalsIgnoreCase(this.estado)) {
            this.estado = "confirmada";
        } else if ("transferencia".equalsIgnoreCase(this.metodoPago)) {
            this.estado = (this.comprobanteTransferenciaUrl != null && !this.comprobanteTransferenciaUrl.isBlank())
                    ? "pendiente_verificacion_transferencia"
                    : "pendiente";
        } else if ("efectivo".equalsIgnoreCase(this.metodoPago)) {
            this.estado = "pendiente_pago_efectivo";
        } else if ("mercadopago".equalsIgnoreCase(this.metodoPago)) {
            this.estado = "pendiente_pago_mp";
        } else {
            if (this.estado == null || this.estado.isBlank()) {
                this.estado = "pendiente";
            }
        }
    }

    @Transient
    public LocalDate getFecha() {
        return this.fechaHora != null ? this.fechaHora.toLocalDate() : null;
    }

    @Transient
    public LocalTime getHoraInicio() {
        return this.fechaHora != null ? this.fechaHora.toLocalTime() : null;
    }

    @Transient
    public boolean isBloqueoActivo() {
        if ("bloqueo_temporal".equalsIgnoreCase(this.estado) || "pendiente_pago_mp".equalsIgnoreCase(this.estado)) {
            return this.bloqueoTemporalHasta != null && this.bloqueoTemporalHasta.isAfter(LocalDateTime.now());
        }
        return false;
    }
}
