package ec.silmay.app.domain.model

/**
 * Registro operativo que las Security Rules rechazaron al sincronizar (HU-08 CA3, HT-13).
 * Se conserva en el dispositivo para mostrarlo al usuario con estado "Rechazado"; el
 * detalle técnico queda auditado en la colección `auditoria`.
 * Puro Kotlin.
 */
data class RegistroRechazado(
    val userId: String,
    val coleccion: String,
    val uuid: String,
    val revision: Long,
    val esActualizacion: Boolean,
    val detectadoEnMillis: Long
)
