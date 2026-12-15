package com.example.reservafutbol.payload.request;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SuspenderLluviaRequest {

    @NotNull(message = "El ID del complejo es obligatorio.")
    private Long complejoId;

    private LocalDate fecha;

    private String tipoCancha;

    private String motivo;
}
