package com.example.reservafutbol.DTO;

import com.example.reservafutbol.Modelo.EstadoReserva;
import com.example.reservafutbol.Modelo.Reserva;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReservaDTO {

    private Long id;

    @NotNull(message = "El ID del complejo es obligatorio.")
    private Long complejoId;

    @NotBlank(message = "El tipo de cancha es obligatorio.")
    private String tipoCancha;

    @NotBlank(message = "El nombre del cliente es obligatorio.")
    private String nombre;

    @NotBlank(message = "El apellido del cliente es obligatorio.")
    private String apellido;

    private String dni;

    @NotBlank(message = "El email del cliente es obligatorio.")
    @Email(message = "Formato de correo electrónico inválido")
    private String email;

    @NotBlank(message = "El teléfono del cliente es obligatorio.")
    private String telefono;

    @NotNull(message = "La fecha de la reserva es obligatoria.")
    private LocalDate fecha;

    @NotNull(message = "La hora de la reserva es obligatoria.")
    private LocalTime hora;

    @NotBlank(message = "El método de pago es obligatorio.")
    private String metodoPago;

    private String tipoCobro = "TOTAL"; // "SENA" o "TOTAL"
    private String notas;
    private String codigoCupon;
    private List<String> adicionales;
    private Boolean usarCredito;

    // Campos que el backend devuelve
    private String complejoNombre;
    private String nombreCanchaAsignada;
    private BigDecimal precioTotal;
    private BigDecimal montoTotal;
    private BigDecimal montoPagado;
    private BigDecimal saldoPendiente;
    private BigDecimal descuentoAplicado;
    private BigDecimal montoAdicionales;
    private BigDecimal creditoAplicado;
    private String adicionalesSeleccionados;
    private EstadoReserva estado;
    private Boolean pagada;
    private String mercadoPagoPaymentId;
    private String comprobanteTransferenciaUrl;
    private LocalDateTime bloqueoTemporalHasta;

    public ReservaDTO(Reserva reserva) {
        this.id = reserva.getId();
        this.complejoId = reserva.getComplejo() != null ? reserva.getComplejo().getId() : null;
        this.tipoCancha = reserva.getTipoCanchaReservada();

        if (reserva.getCliente() != null && !reserva.getCliente().isBlank()) {
            String[] partesCliente = reserva.getCliente().trim().split("\\s+", 2);
            this.nombre = partesCliente[0];
            this.apellido = partesCliente.length > 1 ? partesCliente[1] : "";
        } else {
            this.nombre = "";
            this.apellido = "";
        }

        this.dni = reserva.getDni();
        this.email = reserva.getUserEmail();
        this.telefono = reserva.getTelefono();
        this.fecha = reserva.getFechaHora() != null ? reserva.getFechaHora().toLocalDate() : null;
        this.hora = reserva.getFechaHora() != null ? reserva.getFechaHora().toLocalTime() : null;
        this.metodoPago = reserva.getMetodoPago();
        this.tipoCobro = reserva.getTipoCobro();
        this.notas = reserva.getNotas();
        this.complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : null;
        this.nombreCanchaAsignada = reserva.getNombreCanchaAsignada();
        this.precioTotal = reserva.getPrecio();
        this.montoTotal = reserva.getMontoTotal();
        this.montoPagado = reserva.getMontoPagado();
        this.saldoPendiente = reserva.getSaldoPendiente();
        this.descuentoAplicado = reserva.getDescuentoAplicado();
        this.codigoCupon = reserva.getCodigoCupon();
        this.montoAdicionales = reserva.getMontoAdicionales();
        this.creditoAplicado = reserva.getCreditoAplicado();
        this.adicionalesSeleccionados = reserva.getAdicionalesSeleccionados();
        this.estado = EstadoReserva.fromString(reserva.getEstado());
        this.pagada = reserva.getPagada();
        this.mercadoPagoPaymentId = reserva.getMercadoPagoPaymentId();
        this.comprobanteTransferenciaUrl = reserva.getComprobanteTransferenciaUrl();
        this.bloqueoTemporalHasta = reserva.getBloqueoTemporalHasta();
    }
}
