package ec.silmay.app.domain.seguridad

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.RelojConfiable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Base64

/** Cómo debe reabrirse una sesión persistida (HU-17 CA2). */
sealed interface AccesoSesion {
    data class SolicitarPin(val intentosRestantes: Int) : AccesoSesion
    data class RequiereContrasena(val motivo: AppMessage) : AccesoSesion
    data object CuentaDesactivada : AccesoSesion
}

/** Resultado de ingresar el PIN. */
sealed interface ResultadoPin {
    data object Correcto : ResultadoPin
    data class Incorrecto(val intentosRestantes: Int) : ResultadoPin
    data object Bloqueado : ResultadoPin
}

/** Respuesta del servidor al revalidar la cuenta con red (HU-17 CA3). */
sealed interface ResultadoRevalidacion {
    data object Vigente : ResultadoRevalidacion
    data object Desactivada : ResultadoRevalidacion
    data object Revocada : ResultadoRevalidacion
    data object SinRed : ResultadoRevalidacion
}

/**
 * Sesión offline segura (HU-17, decisiones D-5 y D-6). Puro Kotlin.
 *
 * - **CA1:** la captura nueva se bloquea (MSG-29) si pasan más de N horas (parámetro
 *   `horasCaducidadSesionOffline`, 72 por defecto) sin que el servidor valide la cuenta, o si
 *   el reloj del equipo se atrasó para "estirar" el plazo. Sincronizar sigue permitido.
 * - **CA2:** al reabrir la app se pide el PIN (derivado con PBKDF2 y sal, cifrado con
 *   Keystore). Tras 5 fallos se exige correo y contraseña, lo que requiere red (MSG-33).
 * - **CA3:** si el servidor informa la baja, la captura queda bloqueada (MSG-03) y la sesión
 *   no se cierra: los pendientes se conservan en el dispositivo.
 */
class GestorSesionSegura(
    private val almacen: AlmacenSesionSegura,
    private val protector: ProtectorPin,
    private val catalogoRepository: CatalogoRepository,
    private val reloj: RelojConfiable
) : GuardiaCaptura {

    companion object {
        /** Margen ante pequeñas diferencias de reloj antes de considerar que fue atrasado. */
        const val TOLERANCIA_RETROCESO_MS = 60_000L
        private const val MS_POR_HORA = 3_600_000L
    }

    private val exclusion = Mutex()
    private val _estado = MutableStateFlow<EstadoSesionLocal?>(null)

    /** Último estado conocido; la sesión de la app reacciona a la baja o a la revocación. */
    val estado: StateFlow<EstadoSesionLocal?> = _estado.asStateFlow()

    private suspend fun leer(): EstadoSesionLocal? = almacen.leer().also { _estado.value = it }

    private suspend fun guardar(nuevo: EstadoSesionLocal) {
        almacen.guardar(nuevo)
        _estado.value = nuevo
    }

    /** PBKDF2 es deliberadamente lento: fuera del hilo principal. */
    private suspend fun derivar(pin: String, sal: ByteArray): ByteArray =
        withContext(Dispatchers.Default) { protector.derivar(pin, sal) }

    /** CA2: decide cómo se reabre la sesión persistida del usuario [uid]. */
    suspend fun accesoAlReabrir(uid: String): AccesoSesion = exclusion.withLock {
        val e = leer()
        when {
            // Sesión anterior a HU-17 u otra cuenta: el PIN se define solo tras un login con red.
            e == null || e.uid != uid || !e.tienePin -> AccesoSesion.RequiereContrasena(AppMessage.MSG_34)
            e.cuentaDesactivada -> AccesoSesion.CuentaDesactivada
            e.requiereContrasena -> AccesoSesion.RequiereContrasena(AppMessage.MSG_34)
            e.pinBloqueado -> AccesoSesion.RequiereContrasena(AppMessage.MSG_33)
            else -> AccesoSesion.SolicitarPin(PoliticaPin.MAX_INTENTOS - e.intentosFallidos)
        }
    }

    /**
     * Login con correo y contraseña confirmado por el servidor: reinicia el estado del usuario
     * (intentos, bloqueos, baja) y cuenta como validación. El PIN se define a continuación.
     */
    suspend fun registrarLoginExitoso(uid: String) = exclusion.withLock {
        guardar(EstadoSesionLocal(uid = uid, ultimaValidacionServidorMillis = reloj.marcar().millis))
    }

    /** D-6: define el PIN tras el login (MSG-30 formato, MSG-31 confirmación distinta). */
    suspend fun configurarPin(pin: String, confirmacion: String): AppResult<Unit> = exclusion.withLock {
        if (!PoliticaPin.esValido(pin)) return@withLock AppResult.Error(AppMessage.MSG_30)
        if (pin != confirmacion) return@withLock AppResult.Error(AppMessage.MSG_31)
        val e = leer() ?: return@withLock AppResult.Error(AppMessage.MSG_34)
        val sal = protector.nuevaSal()
        val b64 = Base64.getEncoder()
        guardar(
            e.copy(
                pinHash = b64.encodeToString(derivar(pin, sal)),
                pinSal = b64.encodeToString(sal),
                intentosFallidos = 0
            )
        )
        AppResult.Success(Unit)
    }

    /** CA2: verifica el PIN; el quinto fallo consecutivo lo bloquea. */
    suspend fun verificarPin(pin: String): ResultadoPin = exclusion.withLock {
        val e = leer()
        if (e == null || !e.tienePin || e.pinBloqueado) return@withLock ResultadoPin.Bloqueado
        val dec = Base64.getDecoder()
        val esperado = dec.decode(e.pinHash)
        val calculado = derivar(pin, dec.decode(e.pinSal))
        // Comparación en tiempo constante.
        if (MessageDigest.isEqual(esperado, calculado)) {
            if (e.intentosFallidos != 0) guardar(e.copy(intentosFallidos = 0))
            return@withLock ResultadoPin.Correcto
        }
        val fallidos = e.intentosFallidos + 1
        guardar(e.copy(intentosFallidos = fallidos))
        if (fallidos >= PoliticaPin.MAX_INTENTOS) ResultadoPin.Bloqueado
        else ResultadoPin.Incorrecto(PoliticaPin.MAX_INTENTOS - fallidos)
    }

    /** CA1/CA3: aplica lo que respondió el servidor al revalidar la cuenta con red. */
    suspend fun aplicarRevalidacion(uid: String, resultado: ResultadoRevalidacion) = exclusion.withLock {
        val e = leer()?.takeIf { it.uid == uid } ?: return@withLock
        when (resultado) {
            ResultadoRevalidacion.Vigente -> guardar(
                e.copy(ultimaValidacionServidorMillis = reloj.marcar().millis, cuentaDesactivada = false)
            )
            ResultadoRevalidacion.Desactivada -> if (!e.cuentaDesactivada) guardar(e.copy(cuentaDesactivada = true))
            ResultadoRevalidacion.Revocada -> if (!e.requiereContrasena) guardar(e.copy(requiereContrasena = true))
            ResultadoRevalidacion.SinRed -> Unit
        }
    }

    /**
     * Estado local al arrancar sin usuario de Firebase. Si existe con PIN, la sesión no se
     * cerró de forma voluntaria (eso lo borra): la terminó el servidor (baja o revocación).
     */
    suspend fun estadoLocal(): EstadoSesionLocal? = exclusion.withLock { leer() }

    /** Cierre de sesión voluntario: el PIN y el estado se descartan. */
    suspend fun olvidar() = exclusion.withLock {
        almacen.borrar()
        _estado.value = null
    }

    /** CA1 y CA3: [GuardiaCaptura] de los casos de uso que crean registros. */
    override suspend fun verificar(): AppMessage? {
        val e = exclusion.withLock { leer() } ?: return AppMessage.MSG_29
        if (e.cuentaDesactivada) return AppMessage.MSG_03
        if (e.requiereContrasena) return AppMessage.MSG_34
        val ultima = e.ultimaValidacionServidorMillis ?: return AppMessage.MSG_29
        val horas = catalogoRepository.obtenerParametros().horasCaducidadSesionOffline
        val marca = reloj.marcar()
        // Reloj atrasado a mano: no se puede confiar en el tiempo transcurrido.
        val atrasado = marca.millis < ultima - TOLERANCIA_RETROCESO_MS ||
            (marca.fuente == FuenteTiempo.DISPOSITIVO && marca.sospechoso && !marca.adelantado)
        if (atrasado || marca.millis - ultima > horas * MS_POR_HORA) return AppMessage.MSG_29
        return null
    }
}
