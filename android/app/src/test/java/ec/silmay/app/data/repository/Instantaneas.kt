package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import io.mockk.every
import io.mockk.mockk

/**
 * `DocumentSnapshot` de prueba respaldado por un mapa, con la misma semántica de lectura
 * que el SDK (campo ausente = `null`). Evita stubear campo por campo y que los mapeos
 * fallen al agregar campos nuevos al esquema.
 */
internal fun instantanea(id: String, datos: Map<String, Any?>, existe: Boolean = true): DocumentSnapshot {
    val doc = mockk<DocumentSnapshot>()
    every { doc.id } returns id
    every { doc.exists() } returns existe
    every { doc.data } returns datos.toMutableMap()
    every { doc.get(any<String>()) } answers { datos[firstArg()] }
    every { doc.getString(any()) } answers { datos[firstArg()] as? String }
    every { doc.getDouble(any()) } answers { (datos[firstArg()] as? Number)?.toDouble() }
    every { doc.getLong(any()) } answers { (datos[firstArg()] as? Number)?.toLong() }
    every { doc.getBoolean(any()) } answers { datos[firstArg()] as? Boolean }
    every { doc.getTimestamp(any()) } answers { datos[firstArg()] as? Timestamp }
    return doc
}
