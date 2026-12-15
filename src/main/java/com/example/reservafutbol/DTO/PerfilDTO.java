package com.example.reservafutbol.DTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor // Para que Jackson pueda deserializarlo desde JSON
@AllArgsConstructor // Para facilitar la construcción al enviar datos
public class PerfilDTO {

    private Long id;
    private String nombreCompleto; // Mantener por compatibilidad si es necesario
    private String nombre;       // Campo para el nombre (primer nombre)
    private String apellido;     // Campo para el apellido (resto del nombre completo)
    private String ubicacion;
    private Integer edad;
    private String bio;
    private String email; // Se mapea desde el 'username' del User
    private String telefono;
    private String dni;
    private String posicionHabitual;
    private String avatarUrl;
    private List<String> roles; // Lista de roles del usuario

    @com.fasterxml.jackson.annotation.JsonProperty("posicion")
    public void setPosicionAlias(String posicion) {
        if ((this.posicionHabitual == null || this.posicionHabitual.isBlank()) && posicion != null) {
            this.posicionHabitual = posicion;
        }
    }

    @com.fasterxml.jackson.annotation.JsonProperty("posicion")
    public String getPosicionAlias() {
        return this.posicionHabitual;
    }

    public PerfilDTO(String nombreCompleto, String nombre, String apellido, String ubicacion, Integer edad, String bio, String email, List<String> roles) {
        this.nombreCompleto = nombreCompleto;
        this.nombre = nombre;
        this.apellido = apellido;
        this.ubicacion = ubicacion;
        this.edad = edad;
        this.bio = bio;
        this.email = email;
        this.roles = roles;
    }
}