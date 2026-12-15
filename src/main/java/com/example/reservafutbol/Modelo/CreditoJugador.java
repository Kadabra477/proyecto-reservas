package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "creditos_jugador")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditoJugador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    @JsonIgnore
    private User usuario;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "complejo_id", nullable = false)
    @JsonIgnore
    private Complejo complejo;

    @JsonProperty("complejoId")
    public Long getComplejoId() {
        return complejo != null ? complejo.getId() : null;
    }

    @JsonProperty("complejoNombre")
    public String getComplejoNombre() {
        return complejo != null ? complejo.getNombre() : null;
    }

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal montoOriginal;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal montoDisponible;

    private String motivo;
    private Long reservaOrigenId;

    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime fechaCreacion = LocalDateTime.now();

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;
}
