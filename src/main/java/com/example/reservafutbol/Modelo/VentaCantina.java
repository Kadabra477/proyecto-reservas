package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "ventas_cantina")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VentaCantina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "complejo_id", nullable = false)
    @JsonIgnore
    private Complejo complejo;

    @JsonProperty("complejoId")
    public Long getComplejoId() {
        return complejo != null ? complejo.getId() : null;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserva_id")
    @JsonIgnore
    private Reserva reserva;

    @JsonProperty("reservaId")
    public Long getReservaId() {
        return reserva != null ? reserva.getId() : null;
    }

    @Column(nullable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(nullable = false)
    private String metodoPago; // "EFECTIVO", "MERCADO_PAGO", "TRANSFERENCIA", "A_LA_CUENTA_TURNO"

    private String cobradoPor;

    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ItemVentaCantina> items = new ArrayList<>();
}
