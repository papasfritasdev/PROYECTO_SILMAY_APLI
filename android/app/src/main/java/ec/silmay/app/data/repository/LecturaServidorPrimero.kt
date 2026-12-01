package ec.silmay.app.data.repository

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/** Espera máxima del servidor antes de usar la caché (lecturas de control, DEF-04/05). */
const val ESPERA_SERVIDOR_MS = 5_000L

/**
 * Lee del servidor y, sin red o si tarda más de [esperaMs], de la caché local.
 *
 * Para las lecturas que deciden si se puede abrir una jornada o cerrar la caja: tras
 * reinstalar la app o en otro equipo la caché está vacía, y una consulta solo de caché
 * devuelve 0 documentos sin error (DEF-04, DEF-05). Las escrituras locales pendientes se
 * aplican sobre el resultado del servidor (compensación de latencia del SDK).
 */
suspend fun Query.leerServidorPrimero(esperaMs: Long = ESPERA_SERVIDOR_MS): QuerySnapshot {
    val delServidor = withTimeoutOrNull(esperaMs) {
        try {
            get(Source.SERVER).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    return delServidor ?: get(Source.CACHE).await()
}
