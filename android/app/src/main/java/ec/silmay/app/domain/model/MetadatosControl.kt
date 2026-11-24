package ec.silmay.app.domain.model

/**
 * Metadatos obligatorios de control de cada registro operativo (HT-07 §2,
 * docs/firebase-schema.md §1). `syncedAtServer` no se representa aquí: lo asigna el
 * servidor (FieldValue.serverTimestamp()) y la capa de datos lo inyecta al escribir.
 *
 * `revisionCliente` (HT-13) numera las escrituras del móvil sobre un mismo documento:
 * 1 al crearlo y +1 en cada actualización. Permite detectar tras la sincronización si
 * el servidor rechazó una actualización (su revisión quedó por debajo de la esperada).
 *
 * Puro Kotlin.
 */
data class MetadatosControl(
    val uuid: String,
    val createdAtClientMillis: Long,
    val userId: String,
    val deviceId: String,
    val zona: String,
    val revisionCliente: Long = REVISION_INICIAL
) {
    companion object {
        const val UUID = "uuid"
        const val CREATED_AT_CLIENT = "createdAtClient"
        const val SYNCED_AT_SERVER = "syncedAtServer"
        const val USER_ID = "userId"
        const val DEVICE_ID = "deviceId"
        const val ZONA = "zona"
        const val REVISION_CLIENTE = "revisionCliente"

        const val REVISION_INICIAL = 1L

        /** Claves reservadas: el llamador nunca puede fijarlas (ni suplantar autor o zona). */
        val CAMPOS_CONTROL: Set<String> =
            setOf(UUID, CREATED_AT_CLIENT, SYNCED_AT_SERVER, USER_ID, DEVICE_ID, ZONA, REVISION_CLIENTE)
    }
}
