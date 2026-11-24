package ec.silmay.app.domain.seguridad

import ec.silmay.app.domain.model.AppMessage

/**
 * Estado local de la sesión del dispositivo (HU-17). Se guarda cifrado con una clave del
 * Android Keystore; nunca contiene el PIN, solo su derivación PBKDF2 con sal.
 *
 * @param uid usuario al que pertenece el estado (un login con otra cuenta lo reemplaza).
 * @param pinHash derivación PBKDF2 del PIN en Base64; `null` si aún no se definió.
 * @param pinSal sal aleatoria de la derivación en Base64.
 * @param intentosFallidos intentos de PIN fallidos consecutivos.
 * @param ultimaValidacionServidorMillis última vez que el servidor confirmó la cuenta (hora confiable).
 * @param cuentaDesactivada el servidor informó la baja de la cuenta (CA3).
 * @param requiereContrasena la sesión fue revocada en el servidor: se exige correo y contraseña.
 */
data class EstadoSesionLocal(
    val uid: String,
    val pinHash: String? = null,
    val pinSal: String? = null,
    val intentosFallidos: Int = 0,
    val ultimaValidacionServidorMillis: Long? = null,
    val cuentaDesactivada: Boolean = false,
    val requiereContrasena: Boolean = false
) {
    val tienePin: Boolean get() = pinHash != null && pinSal != null
    val pinBloqueado: Boolean get() = intentosFallidos >= PoliticaPin.MAX_INTENTOS
}

/** Almacenamiento cifrado del [EstadoSesionLocal]. Lo implementa la capa de datos (Keystore). */
interface AlmacenSesionSegura {
    suspend fun leer(): EstadoSesionLocal?
    suspend fun guardar(estado: EstadoSesionLocal)
    suspend fun borrar()
}

/** Derivación lenta del PIN (PBKDF2). Lo implementa la capa de datos con `javax.crypto`. */
interface ProtectorPin {
    fun nuevaSal(): ByteArray
    fun derivar(pin: String, sal: ByteArray): ByteArray
}

/**
 * Bloqueo de la captura nueva (HU-17 CA1 y CA3). Devuelve el mensaje que impide crear un
 * registro, o `null` si se permite. La sincronización de pendientes nunca se bloquea.
 */
fun interface GuardiaCaptura {
    suspend fun verificar(): AppMessage?
}

/** Reglas del PIN local (D-6): 4 a 6 dígitos, sin secuencias triviales, 5 intentos. */
object PoliticaPin {
    const val MIN_DIGITOS = 4
    const val MAX_DIGITOS = 6
    const val MAX_INTENTOS = 5

    fun esValido(pin: String): Boolean {
        if (pin.length !in MIN_DIGITOS..MAX_DIGITOS || !pin.all { it in '0'..'9' }) return false
        val pasos = pin.zipWithNext { a, b -> b - a }.toSet()
        // "1111", "1234", "9876": adivinables en los primeros intentos.
        return pasos != setOf(0) && pasos != setOf(1) && pasos != setOf(-1)
    }
}
