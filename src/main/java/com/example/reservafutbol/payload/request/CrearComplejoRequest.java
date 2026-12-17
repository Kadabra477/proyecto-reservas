package com.example.reservafutbol.payload.request;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Email;
import java.util.List;
import java.util.Map;
import java.time.LocalTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CrearComplejoRequest {
    @NotBlank(message = "El nombre del complejo es obligatorio")
    private String nombre;

    private String slug;

    @NotBlank(message = "El email del propietario es obligatorio")
    @Email(message = "El email del propietario debe ser válido.")
    private String propietarioUsername;

    private String descripcion;
    private String descripcionCorta;
    private String tipoDeporte = "FUTBOL";
    private String colorPrimario = "#16a34a";
    private Boolean activo = true;
    private Integer duracionTurnoMinutos = 60;

    private String ubicacion;
    private Double latitud;
    private Double longitud;
    private String googleMapsUrl;
    private String telefono;
    private LocalTime horarioApertura;
    private LocalTime horarioCierre;
    private Integer descuentoHorarioVallePct;
    private LocalTime horaInicioValle;
    private LocalTime horaFinValle;
    private Map<String, Double> adicionalesPrecios;
    private List<String> serviciosIncluidos;

    @NotNull(message = "Debe especificar la cantidad de canchas por tipo.")
    private Map<String, Integer> canchaCounts;

    @NotNull(message = "Debe especificar los precios por hora de las canchas.")
    private Map<String, Double> canchaPrices;

    @NotNull(message = "Debe especificar las superficies de las canchas.")
    private Map<String, String> canchaSurfaces;

    @NotNull(message = "Debe especificar si las canchas tienen iluminación.")
    private Map<String, Boolean> canchaIluminacion;

    @NotNull(message = "Debe especificar si las canchas tienen techo.")
    private Map<String, Boolean> canchaTecho;

    private Map<String, Integer> canchaDurations;

    // Políticas de cobro y seña
    private Double porcentajeSena = 50.0;
    private Boolean permiteSena = true;
    private Boolean permitePagoTotal = true;
    private Boolean permiteTransferencia = true;
    private Boolean permiteEfectivo = true;

    // Datos bancarios para transferencias directas (CBU/Alias)
    private String aliasBancario;
    private String cbuBancario;
    private String bancoNombre;
    private String titularCuenta;
    private String cuitTitular;
}
