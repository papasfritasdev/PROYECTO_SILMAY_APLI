package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.Rol
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.domain.repository.SecuenciaDispositivoRepository
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.MarcaTiempo
import ec.silmay.app.domain.tiempo.RelojConfiable

/** Datos y dobles compartidos por las pruebas de HU-18. */
internal object Fixtures {
    const val INICIO = 1_765_000_000_000L
    const val HORA = 3_600_000L

    val sesion = UsuarioSesion(
        uid = "op-42",
        email = "operador@silmay.ec",
        nombres = "Manuel Operador",
        cedula = "0922879580",
        rol = Rol.OPERADOR,
        zonaAsignada = "cantera-banos",
        estado = true
    )

    fun marca(millis: Long, sospechoso: Boolean = false, fuente: FuenteTiempo = FuenteTiempo.SERVIDOR) =
        MarcaTiempo(
            millis,
            elapsedRealtimeMs = 1L,
            fuente = fuente,
            desfaseMs = if (fuente == FuenteTiempo.SERVIDOR) 0L else null,
            sospechoso = sospechoso
        )

    fun jornadaAbierta(revision: Long = 1) = Jornada(
        uuid = "jornada-1",
        maquinaId = "EX-01",
        lugarId = "frente-1",
        horaInicioMillis = INICIO,
        horometroInicial = 1000.0,
        estado = EstadoJornada.ABIERTA,
        userId = "op-42",
        deviceId = "dev-1",
        zona = "cantera-banos",
        createdAtClientMillis = INICIO,
        revisionCliente = revision,
        secuenciaDispositivo = 7
    )

    val almuerzo = ItemCatalogo("almuerzo", "Almuerzo")
    val traslado = ItemCatalogo("traslado", "Traslado")
    val fallaMecanica = ItemCatalogo("falla-mecanica", "Falla mecánica")
    val fallaPorCatalogo = ItemCatalogo("electrica", "Falla eléctrica", esFalla = true)

    val arenaFina = ItemCatalogo("arena-fina", "Arena fina", precioM3USD = 15.0, precioViajeUSD = 120.0)
    val ripioSinPrecio = ItemCatalogo("ripio", "Ripio")
}

/** Reloj controlable: cada marca devuelve el siguiente valor programado. */
internal class RelojProgramado(
    var millis: Long = Fixtures.INICIO,
    var sospechoso: Boolean = false,
    var fuente: FuenteTiempo = FuenteTiempo.SERVIDOR
) : RelojConfiable {
    override fun marcar(): MarcaTiempo = Fixtures.marca(millis, sospechoso, fuente)
}

/** Secuencia en memoria con registro de liberaciones. */
internal class SecuenciaEnMemoria(var actual: Long = 0) : SecuenciaDispositivoRepository {
    val liberadas = mutableListOf<Long>()
    override fun reservar(): Long = ++actual
    override fun liberar(secuencia: Long) {
        liberadas += secuencia
        if (actual == secuencia) actual--
    }
}
