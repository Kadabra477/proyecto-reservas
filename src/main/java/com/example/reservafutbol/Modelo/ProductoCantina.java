package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "productos_cantina")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductoCantina {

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

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false)
    private String categoria; // "bebidas", "alquileres", "pelotas", "snacks", "accesorios"

    @Column(precision = 10, scale = 2)
    private BigDecimal precioCosto;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precioVenta;

    @Column(nullable = false)
    private Integer stockActual;

    @Column(nullable = false)
    private Integer stockMinimo;

    private String icono; // Material Symbols icon

    @Builder.Default
    private Boolean activo = true;
}
