package com.duoc.gasVolcan.model;

/** Datos básicos del usuario autenticado (sin contraseña). */
public record UsuarioResponse(Long id, String username, String email, String role) {
}
