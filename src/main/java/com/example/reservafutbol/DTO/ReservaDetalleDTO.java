package com.example.reservafutbol.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.example.reservafutbol.Modelo.Reserva;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReservaDetalleDTO {
    private Long id;
    private String userEmail;

    // --- INFORMACIÓN DEL COMPLEJO ---
    private Long complejoId;
    private String complejoNombre;
    private String complejoUbicacion;

    private String tipoCanchaReservada;
    private String nombreCanchaAsignada;

    private String cliente;
    private String dni;
    private String telefono;
    private LocalDateTime fechaHora;
    private Integer duracionMinutos;
    private BigDecimal precioTotal;
    private BigDecimal montoTotal;
    private BigDecimal montoPagado;
    private BigDecimal saldoPendiente;
    private String tipoCobro;

    private Boolean pagada;
    private String estado;
    private String metodoPago;
    private String mercadoPagoPaymentId;
    private String comprobanteTransferenciaUrl;
    private LocalDateTime bloqueoTemporalHasta;
    private String notas;
    private BigDecimal descuentoAplicado;
    private String codigoCupon;
    private String adicionalesSeleccionados;
    private BigDecimal montoAdicionales;
    private BigDecimal creditoAplicado;

    public ReservaDetalleDTO(Reserva reserva) {
        this.id = reserva.getId();
        this.userEmail = reserva.getUserEmail();

        this.complejoId = reserva.getComplejo() != null ? reserva.getComplejo().getId() : null;
        this.complejoNombre = reserva.getComplejo() != null ? reserva.getComplejo().getNombre() : "N/A";
        this.complejoUbicacion = reserva.getComplejo() != null ? reserva.getComplejo().getUbicacion() : "N/A";

        this.tipoCanchaReservada = reserva.getTipoCanchaReservada();
        this.nombreCanchaAsignada = reserva.getNombreCanchaAsignada();

        this.cliente = reserva.getCliente();
        this.dni = reserva.getDni();
        this.telefono = reserva.getTelefono();
        this.fechaHora = reserva.getFechaHora();
        this.duracionMinutos = reserva.getDuracionMinutos();
        this.precioTotal = reserva.getPrecio();
        this.montoTotal = reserva.getMontoTotal();
        this.montoPagado = reserva.getMontoPagado();
        this.saldoPendiente = reserva.getSaldoPendiente();
        this.tipoCobro = reserva.getTipoCobro();

        this.pagada = reserva.getPagada();
        this.estado = reserva.getEstado();
        this.metodoPago = reserva.getMetodoPago();
        this.mercadoPagoPaymentId = reserva.getMercadoPagoPaymentId();
        this.comprobanteTransferenciaUrl = reserva.getComprobanteTransferenciaUrl();
        this.bloqueoTemporalHasta = reserva.getBloqueoTemporalHasta();
        this.notas = reserva.getNotas();
        this.descuentoAplicado = reserva.getDescuentoAplicado();
        this.codigoCupon = reserva.getCodigoCupon();
        this.adicionalesSeleccionados = reserva.getAdicionalesSeleccionados();
        this.montoAdicionales = reserva.getMontoAdicionales();
        this.creditoAplicado = reserva.getCreditoAplicado();
    }
}
