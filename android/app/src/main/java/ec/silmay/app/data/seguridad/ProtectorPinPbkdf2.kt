package ec.silmay.app.data.seguridad

import ec.silmay.app.domain.seguridad.ProtectorPin
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Derivación del PIN con PBKDF2-HMAC-SHA256 y sal aleatoria de 16 bytes (D-6).
 *
 * Las iteraciones encarecen probar los 10⁴–10⁶ PIN posibles si alguien extrae el almacén;
 * el bloqueo tras 5 intentos y el cifrado con Keystore son las otras dos barreras.
 */
class ProtectorPinPbkdf2(
    private val iteraciones: Int = ITERACIONES,
    private val aleatorio: SecureRandom = SecureRandom()
) : ProtectorPin {

    companion object {
        const val ITERACIONES = 120_000
        private const val BYTES_SAL = 16
        private const val BITS_CLAVE = 256
    }

    override fun nuevaSal(): ByteArray = ByteArray(BYTES_SAL).also(aleatorio::nextBytes)

    override fun derivar(pin: String, sal: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), sal, iteraciones, BITS_CLAVE)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
