package ec.silmay.app.di

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ec.silmay.app.BuildConfig
import ec.silmay.app.data.device.DispositivoRepositoryImpl
import ec.silmay.app.data.device.SecuenciaDispositivoPreferencias
import ec.silmay.app.data.repository.CierreCajaRepositoryImpl
import ec.silmay.app.data.repository.DespachoRepositoryImpl
import ec.silmay.app.data.repository.FirestoreRegistroOperativoRepository
import ec.silmay.app.data.repository.FunctionsAuditoriaRechazosRepository
import ec.silmay.app.data.repository.GastoRepositoryImpl
import ec.silmay.app.data.repository.JornadaRepositoryImpl
import ec.silmay.app.data.repository.SincronizacionRepositoryImpl
import ec.silmay.app.data.sync.BitacoraPendientes
import ec.silmay.app.data.sync.BitacoraPendientesPreferencias
import ec.silmay.app.data.sync.ConciliadorSincronizacion
import ec.silmay.app.data.sync.ConnectivityNetworkMonitor
import ec.silmay.app.data.sync.EjecutorSincronizacion
import ec.silmay.app.data.sync.ProgramadorSincronizacion
import ec.silmay.app.data.sync.ProgramadorSincronizacionWorkManager
import ec.silmay.app.data.sync.GeneradorUuidV4
import ec.silmay.app.data.sync.RelojSistema
import ec.silmay.app.data.sync.TareasAlConectar
import ec.silmay.app.data.repository.MisRegistrosRepositoryImpl
import ec.silmay.app.domain.usecase.ConsultarMisRegistrosUseCase
import ec.silmay.app.data.seguridad.AlmacenSesionKeystore
import ec.silmay.app.data.seguridad.CifradorKeystore
import ec.silmay.app.data.seguridad.ProtectorPinPbkdf2
import ec.silmay.app.domain.seguridad.GestorSesionSegura
import ec.silmay.app.domain.seguridad.ResultadoRevalidacion
import ec.silmay.app.data.tiempo.RelojConfiableAndroid
import ec.silmay.app.domain.repository.AuditoriaRechazosRepository
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.CierreCajaRepository
import ec.silmay.app.domain.repository.DespachoRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.GastoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.repository.NetworkMonitor
import ec.silmay.app.domain.repository.RegistroOperativoRepository
import ec.silmay.app.domain.repository.SecuenciaDispositivoRepository
import ec.silmay.app.domain.repository.SincronizacionRepository
import ec.silmay.app.domain.usecase.CerrarCajaUseCase
import ec.silmay.app.domain.usecase.CerrarJornadaUseCase
import ec.silmay.app.domain.usecase.ConsultarCajaDelDiaUseCase
import ec.silmay.app.domain.usecase.CuadreCaja
import ec.silmay.app.domain.usecase.GuardarRegistroOperativoUseCase
import ec.silmay.app.domain.usecase.IniciarJornadaUseCase
import ec.silmay.app.domain.usecase.ObtenerHorometroReferenciaUseCase
import ec.silmay.app.domain.usecase.PausarJornadaUseCase
import ec.silmay.app.domain.usecase.ReanudarJornadaUseCase
import ec.silmay.app.domain.usecase.RegistrarDespachoUseCase
import ec.silmay.app.domain.usecase.RegistrarGastoUseCase
import ec.silmay.app.domain.tiempo.RelojConfiable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/** Persistencia local, cola de sincronización y auditoría de rechazos (HT-07). */
@Module
@InstallIn(SingletonComponent::class)
object SyncModule {

    private const val REGION_FUNCTIONS = "southamerica-east1"
    private const val EMULATOR_HOST = "10.0.2.2"
    private const val FUNCTIONS_EMULATOR_PORT = 5001
    private const val PREFS_DISPOSITIVO = "silmay_dispositivo"
    private const val PREFS_SYNC = "silmay_sync"
    private const val PREFS_TIEMPO = "silmay_tiempo"

    @Provides
    @Singleton
    fun provideFirebaseFunctions(): FirebaseFunctions {
        val functions = FirebaseFunctions.getInstance(REGION_FUNCTIONS)
        if (BuildConfig.DEBUG) {
            functions.useEmulator(EMULATOR_HOST, FUNCTIONS_EMULATOR_PORT)
        }
        return functions
    }

    @Provides
    @Singleton
    fun provideDispositivoRepository(@ApplicationContext context: Context): DispositivoRepository =
        DispositivoRepositoryImpl(context.getSharedPreferences(PREFS_DISPOSITIVO, Context.MODE_PRIVATE))

    @Provides
    @Singleton
    fun provideBitacoraPendientes(@ApplicationContext context: Context): BitacoraPendientes =
        BitacoraPendientesPreferencias(context.getSharedPreferences(PREFS_SYNC, Context.MODE_PRIVATE))

    @Provides
    @Singleton
    fun provideSincronizacionRepository(
        bitacora: BitacoraPendientes,
        conciliador: ConciliadorSincronizacion,
        programador: ProgramadorSincronizacion
    ): SincronizacionRepository = SincronizacionRepositoryImpl(bitacora, conciliador, programador)

    @Provides
    @Singleton
    fun provideNetworkMonitor(@ApplicationContext context: Context): NetworkMonitor =
        ConnectivityNetworkMonitor(context)

    @Provides
    @Singleton
    fun provideAuditoriaRechazos(impl: FunctionsAuditoriaRechazosRepository): AuditoriaRechazosRepository = impl

    @Provides
    @Singleton
    fun provideConciliador(
        firestore: FirebaseFirestore,
        auth: FirebaseAuth,
        bitacora: BitacoraPendientes,
        auditoria: AuditoriaRechazosRepository,
        networkMonitor: NetworkMonitor
    ): ConciliadorSincronizacion = ConciliadorSincronizacion(
        firestore = firestore,
        auth = auth,
        bitacora = bitacora,
        auditoria = auditoria,
        alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        networkMonitor = networkMonitor
    )

    @Provides
    @Singleton
    fun provideProgramadorSincronizacion(@ApplicationContext context: Context): ProgramadorSincronizacion =
        ProgramadorSincronizacionWorkManager(context)

    @Provides
    @Singleton
    fun provideEjecutorSincronizacion(conciliador: ConciliadorSincronizacion): EjecutorSincronizacion =
        EjecutorSincronizacion(conciliador)

    @Provides
    @Singleton
    fun provideRegistroOperativoRepository(
        firestore: FirebaseFirestore,
        bitacora: BitacoraPendientes,
        conciliador: ConciliadorSincronizacion,
        programador: ProgramadorSincronizacion
    ): RegistroOperativoRepository =
        FirestoreRegistroOperativoRepository(firestore, bitacora, conciliador, programador)

    @Provides
    @Singleton
    fun provideGuardarRegistroOperativoUseCase(
        authRepository: AuthRepository,
        dispositivoRepository: DispositivoRepository,
        registroOperativoRepository: RegistroOperativoRepository
    ): GuardarRegistroOperativoUseCase = GuardarRegistroOperativoUseCase(
        authRepository = authRepository,
        dispositivoRepository = dispositivoRepository,
        registroOperativoRepository = registroOperativoRepository,
        generadorUuid = GeneradorUuidV4(),
        reloj = RelojSistema()
    )

    @Provides
    @Singleton
    fun provideJornadaRepository(
        firestore: FirebaseFirestore,
        registroOperativoRepository: RegistroOperativoRepository
    ): JornadaRepository = JornadaRepositoryImpl(firestore, registroOperativoRepository)

    // ------------------------------------------------------------ HU-18: control sistémico

    @Provides
    @Singleton
    fun provideRelojConfiableAndroid(@ApplicationContext context: Context): RelojConfiableAndroid =
        RelojConfiableAndroid(
            preferencias = context.getSharedPreferences(PREFS_TIEMPO, Context.MODE_PRIVATE),
            relojDispositivo = System::currentTimeMillis,
            elapsedRealtime = SystemClock::elapsedRealtime,
            numeroArranque = { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1) }
        )

    @Provides
    @Singleton
    fun provideRelojConfiable(reloj: RelojConfiableAndroid): RelojConfiable = reloj

    @Provides
    @Singleton
    fun provideSecuenciaDispositivo(@ApplicationContext context: Context): SecuenciaDispositivoRepository =
        SecuenciaDispositivoPreferencias(context.getSharedPreferences(PREFS_DISPOSITIVO, Context.MODE_PRIVATE))

    @Provides
    @Singleton
    fun provideTareasAlConectar(
        auth: FirebaseAuth,
        networkMonitor: NetworkMonitor,
        reloj: RelojConfiableAndroid,
        catalogoRepository: CatalogoRepository,
        authRepository: AuthRepository,
        gestorSesion: GestorSesionSegura
    ): TareasAlConectar = TareasAlConectar(
        auth = auth,
        networkMonitor = networkMonitor,
        alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        // `iat` de un token recién emitido = hora del servidor (segundos).
        obtenerHoraServidorMs = {
            auth.currentUser?.getIdToken(true)?.await()?.issuedAtTimestamp?.takeIf { it > 0 }?.times(1000)
        },
        registrarAnclaHora = reloj::registrarAncla,
        actualizarCatalogos = catalogoRepository::actualizarDesdeServidor,
        // HU-17 CA1/CA3: con red, el servidor confirma (o no) que la cuenta sigue vigente.
        revalidarSesion = { uid -> gestorSesion.aplicarRevalidacion(uid, authRepository.revalidarConServidor()) },
        // Sin código de error conocido se exige el login con red; un logout voluntario ya borró el estado.
        alPerderSesion = { uid -> gestorSesion.aplicarRevalidacion(uid, ResultadoRevalidacion.Revocada) },
        relojMonotonicoMs = SystemClock::elapsedRealtime
    )

    // ------------------------------------------------------------ HU-20: mis registros

    @Provides
    @Singleton
    fun provideConsultarMisRegistros(
        firestore: FirebaseFirestore,
        catalogoRepository: CatalogoRepository,
        authRepository: AuthRepository,
        sincronizacionRepository: SincronizacionRepository,
        reloj: RelojConfiable
    ): ConsultarMisRegistrosUseCase = ConsultarMisRegistrosUseCase(
        authRepository,
        MisRegistrosRepositoryImpl(firestore, catalogoRepository),
        sincronizacionRepository,
        reloj
    )

    // ------------------------------------------------------------ HU-17: sesión offline segura

    @Provides
    @Singleton
    fun provideGestorSesionSegura(
        @ApplicationContext context: Context,
        catalogoRepository: CatalogoRepository,
        reloj: RelojConfiable
    ): GestorSesionSegura = GestorSesionSegura(
        AlmacenSesionKeystore(
            context.getSharedPreferences(AlmacenSesionKeystore.ARCHIVO, Context.MODE_PRIVATE),
            CifradorKeystore()
        ),
        ProtectorPinPbkdf2(),
        catalogoRepository,
        reloj
    )

    @Provides
    @Singleton
    fun provideObtenerHorometroReferencia(jornadaRepository: JornadaRepository): ObtenerHorometroReferenciaUseCase =
        ObtenerHorometroReferenciaUseCase(jornadaRepository)

    @Provides
    @Singleton
    fun provideIniciarJornadaUseCase(
        authRepository: AuthRepository,
        dispositivoRepository: DispositivoRepository,
        jornadaRepository: JornadaRepository,
        obtenerHorometroReferencia: ObtenerHorometroReferenciaUseCase,
        secuencia: SecuenciaDispositivoRepository,
        reloj: RelojConfiable,
        catalogoRepository: CatalogoRepository,
        gestorSesion: GestorSesionSegura
    ): IniciarJornadaUseCase = IniciarJornadaUseCase(
        authRepository, dispositivoRepository, jornadaRepository, obtenerHorometroReferencia,
        secuencia, GeneradorUuidV4(), reloj, catalogoRepository, gestorSesion
    )

    @Provides
    @Singleton
    fun providePausarJornadaUseCase(jornadaRepository: JornadaRepository, reloj: RelojConfiable): PausarJornadaUseCase =
        PausarJornadaUseCase(jornadaRepository, GeneradorUuidV4(), reloj)

    @Provides
    @Singleton
    fun provideReanudarJornadaUseCase(jornadaRepository: JornadaRepository, reloj: RelojConfiable): ReanudarJornadaUseCase =
        ReanudarJornadaUseCase(jornadaRepository, reloj)

    @Provides
    @Singleton
    fun provideCerrarJornadaUseCase(
        jornadaRepository: JornadaRepository,
        catalogoRepository: CatalogoRepository,
        reloj: RelojConfiable
    ): CerrarJornadaUseCase = CerrarJornadaUseCase(jornadaRepository, catalogoRepository, reloj)

    @Provides
    @Singleton
    fun provideDespachoRepository(
        firestore: FirebaseFirestore,
        registroOperativoRepository: RegistroOperativoRepository
    ): DespachoRepository = DespachoRepositoryImpl(firestore, registroOperativoRepository)

    @Provides
    @Singleton
    fun provideRegistrarDespachoUseCase(
        authRepository: AuthRepository,
        dispositivoRepository: DispositivoRepository,
        jornadaRepository: JornadaRepository,
        despachoRepository: DespachoRepository,
        catalogoRepository: CatalogoRepository,
        cierreCajaRepository: CierreCajaRepository,
        secuencia: SecuenciaDispositivoRepository,
        reloj: RelojConfiable,
        gestorSesion: GestorSesionSegura
    ): RegistrarDespachoUseCase = RegistrarDespachoUseCase(
        authRepository, dispositivoRepository, jornadaRepository, despachoRepository,
        catalogoRepository, cierreCajaRepository, secuencia, GeneradorUuidV4(), reloj, gestorSesion
    )

    // ------------------------------------------------------------ HU-06: gastos diarios

    @Provides
    @Singleton
    fun provideGastoRepository(
        firestore: FirebaseFirestore,
        registroOperativoRepository: RegistroOperativoRepository
    ): GastoRepository = GastoRepositoryImpl(firestore, registroOperativoRepository)

    @Provides
    @Singleton
    fun provideRegistrarGastoUseCase(
        authRepository: AuthRepository,
        dispositivoRepository: DispositivoRepository,
        gastoRepository: GastoRepository,
        cierreCajaRepository: CierreCajaRepository,
        secuencia: SecuenciaDispositivoRepository,
        reloj: RelojConfiable,
        gestorSesion: GestorSesionSegura
    ): RegistrarGastoUseCase = RegistrarGastoUseCase(
        authRepository, dispositivoRepository, gastoRepository, cierreCajaRepository, secuencia, GeneradorUuidV4(), reloj,
        gestorSesion
    )

    // ------------------------------------------------------------ HU-19: cierre de caja

    @Provides
    @Singleton
    fun provideCierreCajaRepository(
        firestore: FirebaseFirestore,
        registroOperativoRepository: RegistroOperativoRepository
    ): CierreCajaRepository = CierreCajaRepositoryImpl(firestore, registroOperativoRepository)

    @Provides
    @Singleton
    fun provideCuadreCaja(
        despachoRepository: DespachoRepository,
        gastoRepository: GastoRepository,
        cierreCajaRepository: CierreCajaRepository
    ): CuadreCaja = CuadreCaja(despachoRepository, gastoRepository, cierreCajaRepository)

    @Provides
    @Singleton
    fun provideConsultarCajaDelDia(
        authRepository: AuthRepository,
        cierreCajaRepository: CierreCajaRepository,
        cuadre: CuadreCaja,
        reloj: RelojConfiable
    ): ConsultarCajaDelDiaUseCase = ConsultarCajaDelDiaUseCase(authRepository, cierreCajaRepository, cuadre, reloj)

    @Provides
    @Singleton
    fun provideCerrarCajaUseCase(
        authRepository: AuthRepository,
        dispositivoRepository: DispositivoRepository,
        cierreCajaRepository: CierreCajaRepository,
        cuadre: CuadreCaja,
        secuencia: SecuenciaDispositivoRepository,
        reloj: RelojConfiable,
        gestorSesion: GestorSesionSegura
    ): CerrarCajaUseCase = CerrarCajaUseCase(
        authRepository, dispositivoRepository, cierreCajaRepository, cuadre, secuencia, GeneradorUuidV4(), reloj,
        gestorSesion
    )
}
