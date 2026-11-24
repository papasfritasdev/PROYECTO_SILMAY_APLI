package ec.silmay.app.data.seguridad

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import ec.silmay.app.domain.seguridad.AlmacenSesionSegura
import ec.silmay.app.domain.seguridad.EstadoSesionLocal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifra y descifra con una clave AES-256-GCM que vive en el Android Keystore y nunca sale
 * de él (D-6). Se separa del almacén para poder sustituirla en pruebas.
 */
interface Cifrador {
    fun cifrar(claro: ByteArray): ByteArray
    fun descifrar(cifrado: ByteArray): ByteArray
}

class CifradorKeystore(private val alias: String = ALIAS) : Cifrador {

    companion object {
        const val ALIAS = "silmay_sesion_segura_v1"
        private const val PROVEEDOR = "AndroidKeyStore"
        private const val TRANSFORMACION = "AES/GCM/NoPadding"
        private const val BYTES_IV = 12
        private const val BITS_TAG = 128
    }

    @Synchronized
    private fun clave(): SecretKey {
        val almacen = KeyStore.getInstance(PROVEEDOR).apply { load(null) }
        (almacen.getKey(alias, null) as? SecretKey)?.let { return it }
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVEEDOR)
        generador.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generador.generateKey()
    }

    override fun cifrar(claro: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMACION).apply { init(Cipher.ENCRYPT_MODE, clave()) }
        return cipher.iv + cipher.doFinal(claro)
    }

    override fun descifrar(cifrado: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMACION)
        cipher.init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(BITS_TAG, cifrado, 0, BYTES_IV))
        return cipher.doFinal(cifrado, BYTES_IV, cifrado.size - BYTES_IV)
    }
}

/**
 * [AlmacenSesionSegura] en SharedPreferences privadas, con el estado entero cifrado por
 * [Cifrador] (AES-GCM autenticado: una alteración del archivo se detecta al descifrar).
 * `allowBackup="false"` impide además copiarlo a otro equipo.
 */
class AlmacenSesionKeystore(
    private val preferencias: SharedPreferences,
    private val cifrador: Cifrador
) : AlmacenSesionSegura {

    companion object {
        const val ARCHIVO = "silmay_sesion_segura"
        private const val CLAVE = "estado"
    }

    override suspend fun leer(): EstadoSesionLocal? = withContext(Dispatchers.IO) {
        val guardado = preferencias.getString(CLAVE, null) ?: return@withContext null
        try {
            deJson(JSONObject(String(cifrador.descifrar(Base64.decode(guardado, Base64.NO_WRAP)), Charsets.UTF_8)))
        } catch (_: Exception) {
            // Archivo alterado o clave del Keystore perdida: se exige un nuevo login con red.
            null
        }
    }

    override suspend fun guardar(estado: EstadoSesionLocal) = withContext(Dispatchers.IO) {
        val cifrado = cifrador.cifrar(aJson(estado).toString().toByteArray(Charsets.UTF_8))
        preferencias.edit(commit = true) { putString(CLAVE, Base64.encodeToString(cifrado, Base64.NO_WRAP)) }
    }

    override suspend fun borrar() = withContext(Dispatchers.IO) {
        preferencias.edit(commit = true) { remove(CLAVE) }
    }

    private fun aJson(e: EstadoSesionLocal) = JSONObject().apply {
        put("uid", e.uid)
        put("pinHash", e.pinHash ?: JSONObject.NULL)
        put("pinSal", e.pinSal ?: JSONObject.NULL)
        put("intentosFallidos", e.intentosFallidos)
        put("ultimaValidacion", e.ultimaValidacionServidorMillis ?: JSONObject.NULL)
        put("cuentaDesactivada", e.cuentaDesactivada)
        put("requiereContrasena", e.requiereContrasena)
    }

    private fun deJson(j: JSONObject) = EstadoSesionLocal(
        uid = j.getString("uid"),
        pinHash = j.optString("pinHash").takeUnless { j.isNull("pinHash") },
        pinSal = j.optString("pinSal").takeUnless { j.isNull("pinSal") },
        intentosFallidos = j.optInt("intentosFallidos", 0),
        ultimaValidacionServidorMillis = if (j.isNull("ultimaValidacion")) null else j.getLong("ultimaValidacion"),
        cuentaDesactivada = j.optBoolean("cuentaDesactivada", false),
        requiereContrasena = j.optBoolean("requiereContrasena", false)
    )
}
