package com.example.reservafutbol.Modelo;

public enum EstadoReserva {
    BLOQUEO_TEMPORAL("bloqueo_temporal"),
    PENDIENTE("pendiente"),
    PENDIENTE_PAGO("pendiente_pago"),
    CONFIRMADA("confirmada"),
    PENDIENTE_PAGO_EFECTIVO("pendiente_pago_efectivo"),
    PENDIENTE_PAGO_MP("pendiente_pago_mp"),
    PENDIENTE_VERIFICACION_TRANSFERENCIA("pendiente_verificacion_transferencia"),
    PENDIENTE_COBRO_EFECTIVO("pendiente_cobro_efectivo"),
    SENIADA("seniada"),
    PAGADA("pagada"),
    PAGADA_TOTAL("pagada_total"),
    CONFIRMADO_PAGO_TOTAL("confirmado_pago_total"),
    RECHAZADA_PAGO_MP("rechazada_pago_mp"),
    CANCELADA("cancelada"),
    EXPIRADA("expirada");

    private final String valor;

    EstadoReserva(String valor) {
        this.valor = valor;
    }

    public String getValor() {
        return valor;
    }

    public static EstadoReserva fromString(String text) {
        for (EstadoReserva b : EstadoReserva.values()) {
            if (b.valor.equalsIgnoreCase(text) || b.name().equalsIgnoreCase(text)) {
                return b;
            }
        }
        return PENDIENTE;
    }
}