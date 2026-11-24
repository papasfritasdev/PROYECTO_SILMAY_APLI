package ec.silmay.app.domain.repository

import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.domain.seguridad.ResultadoRevalidacion

/**
 * Contrato de Dominio para operaciones de Autenticación y Sesión.
 * Define la abstracción sin acoplarse a Firebase ni a Android SDK.
 */
interface AuthRepository {
    suspend fun iniciarSesion(email: String, contrasena: String): AppResult<UsuarioSesion>
    suspend fun cerrarSesion(): AppResult<Unit>
    suspend fun obtenerSesionActual(): UsuarioSesion?

    /**
     * HU-17 CA3: con red, renueva el token y relee el perfil desde el servidor para saber si
     * la cuenta sigue vigente, fue dada de baja o su sesión fue revocada.
     */
    suspend fun revalidarConServidor(): ResultadoRevalidacion
}
