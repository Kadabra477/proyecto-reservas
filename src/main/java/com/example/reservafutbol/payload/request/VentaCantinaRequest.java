package com.example.reservafutbol.payload.request;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class VentaCantinaRequest {
    private Long reservaId;
    private String metodoPago; // "EFECTIVO", "MERCADO_PAGO", "TRANSFERENCIA", "A_LA_CUENTA_TURNO"
    private BigDecimal total;
    private List<ItemVentaRequest> items;

    @Data
    public static class ItemVentaRequest {
        private Long productoId;
        private String nombreProducto;
        private Integer cantidad;
        private BigDecimal precioUnitario;
        private BigDecimal subtotal;
    }
}
