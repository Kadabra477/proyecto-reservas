package com.example.reservafutbol.Modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "avisos_partido")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AvisoPartido {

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

    @JsonProperty("complejoNombre")
    public String getComplejoNombre() {
        return complejo != null ? complejo.getNombre() : null;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "creador_id")
    @JsonIgnore
    private User creador;

    @JsonProperty("creadorId")
    public Long getCreadorId() {
        return creador != null ? creador.getId() : null;
    }

    @Column(nullable = false)
    private String creadorNombre;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private LocalTime hora;

    @Column(nullable = false)
    private String deporte; // "Fútbol 5", "Pádel", "Fútbol 7", etc.

    private String posicionRequerida; // "Arquero", "Cualquiera", "Drive", etc.

    @Column(nullable = false)
    @Builder.Default
    private Integer cuposDisponibles = 1;

    private String nivelJuego; // "Amateur / Tranquilo", "Intermedio / Competitivo", "Avanzado"

    private String modalidadPago; // "Se divide en partes iguales", etc.

    @JsonProperty("nivel")
    public void setNivelAlias(String nivel) {
        if ((this.nivelJuego == null || this.nivelJuego.isBlank()) && nivel != null) {
            this.nivelJuego = nivel;
        }
    }

    @Column(nullable = false)
    private String telefonoContacto;

    private String descripcion;

    @Builder.Default
    private Boolean activo = true;
}
