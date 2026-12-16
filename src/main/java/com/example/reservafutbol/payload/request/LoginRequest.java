package com.example.reservafutbol.payload.request;

import lombok.Data;

@Data
public class LoginRequest {
    private String username;
    private String password;
    private String tipoCuenta; // Opcional ("jugador" | "complejo") para defensa en profundidad
}
