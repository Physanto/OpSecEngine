package io.github.physanto.opsecengine.nucleo.ejecucion;

import io.github.physanto.opsecengine.dominio.caso.Accion;
import io.github.physanto.opsecengine.dominio.caso.Caso;
import io.github.physanto.opsecengine.dominio.caso.ConfigEjecucion;
import io.github.physanto.opsecengine.dominio.caso.Criterio;
import io.github.physanto.opsecengine.dominio.caso.EstrategiaLocalizacion;
import io.github.physanto.opsecengine.dominio.caso.ModoAccion;
import io.github.physanto.opsecengine.dominio.caso.Paso;
import io.github.physanto.opsecengine.dominio.caso.Suite;
import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.dominio.configuracion.Rol;
import io.github.physanto.opsecengine.dominio.extension.Contexto;
import io.github.physanto.opsecengine.dominio.extension.EvaluacionCaso;
import io.github.physanto.opsecengine.dominio.resultado.EstadoVeredicto;
import io.github.physanto.opsecengine.dominio.resultado.Hallazgo;
import io.github.physanto.opsecengine.dominio.resultado.Manifiesto;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoCaso;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoSuite;
import io.github.physanto.opsecengine.dominio.resultado.Veredicto;
import io.github.physanto.opsecengine.dominio.traza.ContextoEvento;
import io.github.physanto.opsecengine.dominio.traza.Evento;
import io.github.physanto.opsecengine.dominio.traza.TipoEvento;
import io.github.physanto.opsecengine.dominio.traza.Traza;
import io.github.physanto.opsecengine.nucleo.VersionMotor;
import io.github.physanto.opsecengine.nucleo.evaluacion.EvaluacionService;
import io.github.physanto.opsecengine.nucleo.sesion.ClienteAgente;
import io.github.physanto.opsecengine.nucleo.sesion.SesionService;
import io.github.physanto.opsecengine.nucleo.sesion.TraductorProtocolo;
import io.github.physanto.opsecengine.protocolo.dto.CapturaDto;
import io.github.physanto.opsecengine.protocolo.dto.CodigoResultado;
import io.github.physanto.opsecengine.protocolo.dto.EventoDto;
import io.github.physanto.opsecengine.protocolo.dto.PasoDto;
import io.github.physanto.opsecengine.protocolo.dto.ResultadoPasoDto;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ejecuta los casos de una suite contra la aplicación probada y arma sus trazas.
 *
 * <p>Por cada caso abre una sesión nueva con {@link SesionService}, así que cada caso empieza con
 * la aplicación recién arrancada. Envía los pasos al agente en orden y registra en la traza, con la
 * secuencia y el contexto que pone el motor:
 *
 * <ul>
 *   <li>un evento {@code PASO_INICIO} antes de cada paso, con la acción, el objetivo escrito como
 *       texto, el valor y el modo;
 *   <li>los eventos que el agente emite durante el paso, en orden de llegada;
 *   <li>un evento {@code PASO_FIN} con el código del resultado, su detalle y la duración.
 * </ul>
 *
 * <p>Si el caso tiene rol, antes de sus pasos se ejecutan los pasos de login del proyecto ({@link
 * Proyecto#pasosLogin()}) con las variables {@code {usuario}} y {@code {contrasena}} reemplazadas
 * por las credenciales del rol. Sus eventos llevan el número de paso 0, sin rol y con {@code
 * sesionActiva=false}; en sus {@code PASO_INICIO} la contraseña se escribe como {@value
 * #VALOR_OCULTO}, para que no llegue a los informes. Si todos terminan con {@code OK}, el motor
 * registra un evento {@code SESION} con {@code activa=true}, el rol y el usuario, y desde ahí los
 * eventos llevan el rol y {@code sesionActiva=true}. Si un paso de login falla, o el proyecto no
 * declara pasos de login o el rol, los pasos del caso no se ejecutan y el caso queda {@code
 * NO_CONCLUYENTE} con el motivo.
 *
 * <p>Las esperas por condición usan {@code ESPERAR} con un localizador objetivo: el agente espera a
 * que aparezca. Cada intento usa {@link Paso#esperaMaxima()} o, si no se define, {@link
 * ConfigEjecucion#esperaMaximaPaso()}. El cliente añade su margen de comunicación al plazo. Los
 * constructores originales no reintentan. Los que reciben {@code reintentosEspera} repiten
 * únicamente {@code ESPERAR} cuando el agente responde {@code TIEMPO_AGOTADO}, en la misma sesión y
 * hasta esa cantidad de repeticiones adicionales. No se reintentan errores de comunicación ni otras
 * acciones: una acción que agota el plazo puede seguir ejecutándose. Una interrupción impide el
 * siguiente reintento. Cada intento conserva sus propios {@code PASO_INICIO}, eventos del agente y
 * {@code PASO_FIN}, y sus avisos de progreso, con el mismo número de paso. El último resultado
 * decide si se continúa; todos los eventos se evalúan para no ocultar hallazgos. Esto es distinto
 * de los reintentos del caso completo ({@link ConfigEjecucion#reintentos()}), que se describen
 * abajo.
 *
 * <p>Si un caso no termina {@code CUMPLE}, se repite entero, en una sesión nueva, hasta {@link
 * ConfigEjecucion#reintentos()} veces más; se detiene en el primer intento que cumple. {@link
 * ResultadoCaso#intentos()} cuenta los intentos hechos. Si los intentos no dieron todos el mismo
 * estado (por ejemplo, falló y luego cumplió), el caso es {@link ResultadoCaso#inestable()} y se
 * informa el intento más grave, con su veredicto y su traza, para no ocultar hallazgos. Las
 * capturas del primer intento se guardan como siempre y las de cada reintento llevan {@code
 * -intento<n>} en el nombre, así que ninguno pisa a otro. Un caso que falla siempre igual no es
 * inestable. Con cero reintentos (el valor por defecto) cada caso se ejecuta una vez.
 *
 * <p>Los pasos {@code CAPTURAR} no se envían como {@code EJECUTAR_PASO}: el motor pide la imagen
 * con el mensaje {@code CAPTURAR}, la guarda como {@code capturas/<caso>-<paso>.png} en la carpeta
 * de resultados de {@link SesionService#carpetaResultados()} y registra un evento {@code CAPTURA}
 * con la ruta relativa, antes del {@code PASO_FIN}. La ventana se toma del primer criterio del
 * objetivo que sea {@code TITULO_VENTANA}, {@code CLASE_VENTANA}, {@code TEXTO} o {@code ETIQUETA};
 * sin objetivo se captura la ventana activa. Si el agente no encuentra la ventana, no hay carpeta
 * de resultados o la imagen no se puede guardar, el paso termina con {@code ERROR}. Las capturas de
 * los pasos de login se guardan como {@code capturas/<caso>-login-<paso>.png}; en un reintento,
 * {@code capturas/<caso>-intento<n>-<paso>.png}.
 *
 * <p>Si el último intento de un paso no termina con {@code OK} (el agente responde {@code ERROR},
 * {@code NO_ENCONTRADO}, {@code NO_ALCANZABLE} o {@code TIEMPO_AGOTADO}, o no responde), los pasos
 * siguientes no se ejecutan y el motivo pasa a {@link EvaluacionService}: el caso queda {@code
 * NO_CONCLUYENTE} con ese motivo, salvo que un oráculo encuentre un fallo. Lo mismo pasa si la
 * sesión no se puede abrir. Si el paso del caso no se pudo alcanzar ({@code NO_ENCONTRADO}, {@code
 * NO_ALCANZABLE}, o {@code TIEMPO_AGOTADO} en un {@code ESPERAR}) y el caso declara {@link
 * Caso#siInalcanzable()} {@code CUMPLE}, el veredicto no concluyente pasa a {@code CUMPLE} con el
 * motivo como explicación: la acción bloqueada es la corrección esperada. Los pasos del login y los
 * errores siguen dando {@code NO_CONCLUYENTE}. Al final se evalúan los oráculos de suite y se arma
 * el manifiesto.
 *
 * <p>Si un caso declara {@code extensiones.payloads} como lista de textos, se ejecuta una copia
 * independiente por valor, sustituyendo {@code {payload}} literalmente en los pasos LLENAR. Sus ids
 * terminan en {@code -P1}, {@code -P2}, etc.; cada copia abre una sesión y conserva su propia
 * traza, evaluación y capturas. La expansión se valida antes de abrir cualquier sesión. Esto no
 * selecciona ataques por id del catálogo.
 *
 * <p>Al abrir cada sesión se envía {@code CONFIG_GANCHOS} al agente con las operaciones sensibles
 * del proyecto y el canario del caso; si el agente no lo confirma, el caso queda {@code
 * NO_CONCLUYENTE}. Un caso que escribe {@code {canario}} en un paso {@code LLENAR} sin declarar
 * canario recibe uno determinista según la semilla y su id; queda en {@link Caso#canario()}. Los
 * fallos del caso ({@link Caso#fallos()}) se envían en un segundo {@code CONFIG_GANCHOS}, después
 * del inicio de sesión, y terminan con la sesión del caso. Si el caso no inicia sesión con un rol,
 * antes de enviarlos se espera a que la aplicación muestre su primera ventana (hasta la espera
 * máxima de un paso), para que no interfieran con su arranque.
 *
 * <p>Ejemplo:
 *
 * <pre>{@code
 * RegistroExtensiones registro = RegistroExtensiones.descubrir();
 * try (SesionService sesiones = new SesionService(new LanzadorProceso(jarAgente, resultados))) {
 *     EjecucionService ejecucion =
 *             new EjecucionService(proyecto, sesiones, new EvaluacionService(registro));
 *     ResultadoSuite resultado = ejecucion.ejecutar(suite);
 *     new InformeService(registro).generar(resultado, resultados, List.of("json"));
 * }
 * }</pre>
 *
 * <p>El constructor con {@link ObservadorProgreso} permite recibir el inicio y fin de suite, caso y
 * paso, incluidos los pasos de login. Las notificaciones son síncronas, no contienen valores ni
 * credenciales y los fallos del observador se registran sin detener la ejecución. El constructor
 * original usa {@link ObservadorProgreso#VACIO}.
 *
 * <p>Con {@link ConfigEjecucion#paralelismo()} mayor que uno, los casos se reparten entre ese
 * número de hilos, cada uno con su propia sesión: el servicio de sesiones recibido atiende al
 * primero y {@link SesionService#derivar()} crea uno por cada otro hilo. Cada caso sigue abriendo
 * una aplicación nueva, así que los casos no se interfieren. Los casos de la suite que declaran el
 * mismo texto en {@code extensiones.grupo} dependen unos de otros: se ejecutan uno tras otro, en el
 * orden de la suite, en el mismo hilo. El resultado conserva siempre el orden de la suite. No hay
 * más hilos que unidades independientes (casos sin grupo o grupos). Con el modo {@code ROBOT}, que
 * usa el cursor real, se ejecuta de a un caso. Las notificaciones al observador se serializan, así
 * que no necesita ser seguro entre hilos, pero con paralelismo llegan de varios hilos y
 * entremezcladas entre casos. Si un hilo falla con una excepción no esperada, se cancelan los demás
 * y se relanza. El proveedor de datos de prueba compartido (v0.1) tendrá que separar los datos de
 * cada hilo antes de usarse en paralelo.
 *
 * <p>No debe llamarse a {@link #ejecutar(Suite)} desde varios hilos a la vez.
 *
 * <p>Lo que falta y su versión:
 *
 * <ul>
 *   <li>v0.1: preparar y restaurar los datos con {@code ProveedorDatos} y consultar el estado
 *       final; inferir la sesión activa cuando el caso inicia sesión con sus propios pasos.
 *   <li>v0.2: expandir los ataques del caso, un intento por payload (hoy un caso con ataques queda
 *       {@code NO_CONCLUYENTE} sin ejecutarse).
 * </ul>
 */
public final class EjecucionService {

    /**
     * Valor del manifiesto cuando no se puede calcular el hash del JAR. Los hashes calculados se
     * escriben como {@code sha256:<hex>}.
     */
    public static final String HASH_NO_DISPONIBLE = "no-disponible";

    /** Carpeta, dentro de la de resultados, donde se guardan las capturas. */
    public static final String CARPETA_CAPTURAS = "capturas";

    /** Texto que reemplaza la contraseña del rol en los {@code PASO_INICIO} del login. */
    public static final String VALOR_OCULTO = "****";

    /** Clave de {@code extensiones} del caso que une los casos que dependen unos de otros. */
    public static final String EXTENSION_GRUPO = "grupo";

    /** Pausa entre consultas de las ventanas mientras se espera la primera. */
    private static final long INTERVALO_VENTANA_MS = 100;

    /** Tiempo que se espera a que terminen los hilos cancelados tras un fallo. */
    private static final Duration ESPERA_FIN_HILOS = Duration.ofSeconds(30);

    /** Variable de los pasos de login que se reemplaza por el usuario del rol. */
    private static final String VARIABLE_USUARIO = "{usuario}";

    /** Variable de los pasos de login que se reemplaza por la contraseña del rol. */
    private static final String VARIABLE_CONTRASENA = "{contrasena}";

    private static final Logger REGISTRO = Logger.getLogger(EjecucionService.class.getName());

    /** Estrategias cuyo valor se usa como título o clase de la ventana que se captura. */
    private static final Set<EstrategiaLocalizacion> ESTRATEGIAS_VENTANA =
            Set.of(
                    EstrategiaLocalizacion.TITULO_VENTANA,
                    EstrategiaLocalizacion.CLASE_VENTANA,
                    EstrategiaLocalizacion.TEXTO,
                    EstrategiaLocalizacion.ETIQUETA);

    private final Proyecto proyecto;
    private final SesionService sesiones;
    private final EvaluacionService evaluacion;
    private final ObservadorProgreso observador;
    private final int reintentosEspera;
    private final Object bloqueoObservador = new Object();

    /**
     * Crea el servicio.
     *
     * @param proyecto proyecto con la aplicación probada; no puede ser null
     * @param sesiones servicio que abre una sesión por caso; no puede ser null y no debe tener una
     *     sesión abierta
     * @param evaluacion servicio que aplica los oráculos; no puede ser null
     * @throws NullPointerException si algún parámetro es null
     */
    public EjecucionService(
            Proyecto proyecto, SesionService sesiones, EvaluacionService evaluacion) {
        this(proyecto, sesiones, evaluacion, ObservadorProgreso.VACIO);
    }

    /**
     * Crea el servicio con un observador de progreso síncrono.
     *
     * @param proyecto proyecto con la aplicación probada; no puede ser null
     * @param sesiones servicio que abre una sesión por caso; no puede ser null ni tener sesión
     *     abierta
     * @param evaluacion servicio que aplica los oráculos; no puede ser null
     * @param observador receptor de las notificaciones; no puede ser null; para omitirlas use
     *     {@link ObservadorProgreso#VACIO}
     * @throws NullPointerException si algún parámetro es null
     */
    public EjecucionService(
            Proyecto proyecto,
            SesionService sesiones,
            EvaluacionService evaluacion,
            ObservadorProgreso observador) {
        this(proyecto, sesiones, evaluacion, observador, 0);
    }

    /**
     * Crea el servicio con reintentos de espera y sin notificaciones de progreso.
     *
     * @param proyecto proyecto con la aplicación probada; no puede ser null
     * @param sesiones servicio que abre una sesión por caso; no puede ser null ni tener sesión
     *     abierta
     * @param evaluacion servicio que aplica los oráculos; no puede ser null
     * @param reintentosEspera repeticiones adicionales de un {@code ESPERAR} que responde {@code
     *     TIEMPO_AGOTADO}; cero o más
     * @throws NullPointerException si algún servicio o el proyecto es null
     * @throws IllegalArgumentException si {@code reintentosEspera} es negativo
     */
    public EjecucionService(
            Proyecto proyecto,
            SesionService sesiones,
            EvaluacionService evaluacion,
            int reintentosEspera) {
        this(proyecto, sesiones, evaluacion, ObservadorProgreso.VACIO, reintentosEspera);
    }

    /**
     * Crea el servicio con observador y reintentos de espera. No es seguro entre hilos.
     *
     * @param proyecto proyecto con la aplicación probada; no puede ser null
     * @param sesiones servicio que abre una sesión por caso; no puede ser null ni tener sesión
     *     abierta
     * @param evaluacion servicio que aplica los oráculos; no puede ser null
     * @param observador receptor síncrono de las notificaciones; no puede ser null
     * @param reintentosEspera repeticiones adicionales de {@code ESPERAR} tras recibir {@code
     *     TIEMPO_AGOTADO}; cero o más; no se repiten acciones con efectos ni errores de conexión
     * @throws NullPointerException si algún parámetro de referencia es null
     * @throws IllegalArgumentException si {@code reintentosEspera} es negativo
     */
    public EjecucionService(
            Proyecto proyecto,
            SesionService sesiones,
            EvaluacionService evaluacion,
            ObservadorProgreso observador,
            int reintentosEspera) {
        if (reintentosEspera < 0) {
            throw new IllegalArgumentException("Los reintentos de espera no pueden ser negativos");
        }
        this.reintentosEspera = reintentosEspera;
        this.observador = Objects.requireNonNull(observador, "El observador no puede ser null");
        this.proyecto = Objects.requireNonNull(proyecto, "El proyecto no puede ser null");
        this.sesiones = Objects.requireNonNull(sesiones, "El servicio de sesiones es null");
        this.evaluacion = Objects.requireNonNull(evaluacion, "El servicio de evaluación es null");
    }

    /**
     * Ejecuta todos los casos de una suite, en orden.
     *
     * @param suite suite a ejecutar; no puede ser null
     * @return el resultado, con un resultado por caso, los hallazgos de suite y el manifiesto
     * @throws NullPointerException si {@code suite} es null
     * @throws IllegalArgumentException si extensiones.payloads es inválida, falta su marcador o sus
     *     ids expandidos colisionan; se valida antes de abrir sesiones
     */
    public ResultadoSuite ejecutar(Suite suite) {
        Objects.requireNonNull(suite, "La suite no puede ser null");
        suite = Canarios.preparar(ExpansorPayloads.expandir(suite));
        Instant inicio = Instant.now();
        notificar(suite, null, ProgresoEjecucion.Tipo.SUITE_INICIO, 0, false, null);
        List<ResultadoCaso> resultados = ejecutarCasos(suite);
        List<Traza> trazas = new ArrayList<>();
        for (ResultadoCaso resultado : resultados) {
            trazas.add(resultado.traza());
        }
        List<Hallazgo> hallazgosSuite =
                evaluacion.evaluarSuite(Contexto.deSuite(proyecto, suite, trazas));
        Instant fin = Instant.now();
        ResultadoSuite resultado =
                new ResultadoSuite(
                        suite.nombre(),
                        manifiesto(suite, inicio),
                        resultados,
                        hallazgosSuite,
                        inicio,
                        fin);
        notificar(suite, null, ProgresoEjecucion.Tipo.SUITE_FIN, 0, false, null);
        return resultado;
    }

    /**
     * Ejecuta todos los casos y devuelve sus resultados en el orden de la suite. Con un solo hilo
     * útil corre en el hilo actual con la sesión recibida; si no, reparte las unidades entre hilos.
     */
    private List<ResultadoCaso> ejecutarCasos(Suite suite) {
        List<Caso> casos = suite.casos();
        List<List<Integer>> unidades = unidades(casos);
        int hilos = Math.min(hilosUtiles(suite.config()), unidades.size());
        ResultadoCaso[] resultados = new ResultadoCaso[casos.size()];
        if (hilos <= 1) {
            for (int i = 0; i < casos.size(); i++) {
                resultados[i] = ejecutarCaso(suite, casos.get(i), sesiones);
            }
            return List.of(resultados);
        }
        AtomicInteger siguiente = new AtomicInteger();
        AtomicInteger numeroHilo = new AtomicInteger();
        ExecutorService pool =
                Executors.newFixedThreadPool(
                        hilos,
                        tarea -> {
                            Thread hilo =
                                    new Thread(
                                            tarea,
                                            "opsec-ejecucion-" + numeroHilo.incrementAndGet());
                            hilo.setDaemon(true);
                            return hilo;
                        });
        CompletionService<Void> terminadas = new ExecutorCompletionService<>(pool);
        try {
            for (int i = 0; i < hilos; i++) {
                SesionService sesion = i == 0 ? sesiones : sesiones.derivar();
                terminadas.submit(() -> {
                    int unidad;
                    while (!Thread.currentThread().isInterrupted()
                            && (unidad = siguiente.getAndIncrement()) < unidades.size()) {
                        for (int indice : unidades.get(unidad)) {
                            resultados[indice] = ejecutarCaso(suite, casos.get(indice), sesion);
                        }
                    }
                    return null;
                });
            }
            // Se atiende a los hilos en el orden en que terminan, para cancelar a los demás en
            // cuanto uno falla y no cuando acabe el primero que se lanzó.
            for (int i = 0; i < hilos; i++) {
                terminadas.take().get();
            }
        } catch (ExecutionException e) {
            pool.shutdownNow();
            esperarFin(pool);
            Throwable causa = e.getCause();
            if (causa instanceof RuntimeException r) {
                throw r;
            }
            if (causa instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Falló la ejecución en paralelo", causa);
        } catch (InterruptedException e) {
            pool.shutdownNow();
            esperarFin(pool);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("La ejecución se interrumpió", e);
        } finally {
            pool.shutdown();
        }
        return List.of(resultados);
    }

    /**
     * Espera a que la aplicación muestre su primera ventana, que es cuando terminó de arrancar. Los
     * fallos inyectados no deben llegar antes: la aplicación puede estar abriendo su base de datos
     * y terminaría sin que el caso llegue a ejecutar un paso. Si no aparece ninguna ventana en el
     * plazo, se sigue de todos modos (hay aplicaciones sin ventanas).
     */
    private static void esperarPrimeraVentana(
            ClienteAgente cliente, Duration plazo, String casoId) {
        long limite = System.nanoTime() + plazo.toNanos();
        try {
            do {
                if (!cliente.pedirArbol().getVentanas().isEmpty()) {
                    return;
                }
                Thread.sleep(INTERVALO_VENTANA_MS);
            } while (System.nanoTime() < limite);
        } catch (IOException | RuntimeException e) {
            REGISTRO.log(Level.WARNING, "No se pudo consultar las ventanas de " + casoId, e);
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        REGISTRO.warning(
                "La aplicación del caso "
                        + casoId
                        + " no mostró ninguna ventana en "
                        + plazo.toMillis()
                        + " ms; se activan los fallos de todos modos");
    }

    /** Espera a que los hilos cancelados cierren sus sesiones, sin perder la interrupción. */
    private static void esperarFin(ExecutorService pool) {
        try {
            if (!pool.awaitTermination(ESPERA_FIN_HILOS.toSeconds(), TimeUnit.SECONDS)) {
                REGISTRO.warning("Algún hilo de ejecución no terminó a tiempo tras cancelarse");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Hilos que se pueden usar: el paralelismo de la suite, salvo con el cursor real. */
    private static int hilosUtiles(ConfigEjecucion config) {
        if (config.paralelismo() > 1 && config.modo() == ModoAccion.ROBOT) {
            REGISTRO.warning(
                    "El modo ROBOT usa el cursor real y no admite paralelismo; se ejecuta de a un"
                            + " caso");
            return 1;
        }
        return config.paralelismo();
    }

    /**
     * Agrupa los índices de los casos en unidades que se ejecutan en un mismo hilo: cada caso sin
     * grupo es una unidad, y los casos con el mismo {@code extensiones.grupo} forman una unidad en
     * el orden de la suite. Las unidades quedan ordenadas por su primer caso.
     */
    private static List<List<Integer>> unidades(List<Caso> casos) {
        List<List<Integer>> unidades = new ArrayList<>();
        Map<String, List<Integer>> grupos = new LinkedHashMap<>();
        for (int i = 0; i < casos.size(); i++) {
            Object grupo = casos.get(i).extensiones().get(EXTENSION_GRUPO);
            if (grupo instanceof String nombre && !nombre.isBlank()) {
                grupos.computeIfAbsent(
                                nombre,
                                clave -> {
                                    List<Integer> unidad = new ArrayList<>();
                                    unidades.add(unidad);
                                    return unidad;
                                })
                        .add(i);
            } else {
                unidades.add(List.of(i));
            }
        }
        return unidades;
    }

    /**
     * Ejecuta un caso y, si no cumple, lo repite hasta {@link ConfigEjecucion#reintentos()} veces
     * más, en una sesión nueva cada vez. Se detiene en el primer intento que cumple. Si los
     * intentos no dieron todos el mismo estado, el caso es inestable y se informa el intento más
     * grave, para no ocultar hallazgos.
     */
    private ResultadoCaso ejecutarCaso(Suite suite, Caso caso, SesionService sesion) {
        long comienzo = System.nanoTime();
        notificar(suite, caso, ProgresoEjecucion.Tipo.CASO_INICIO, 0, false, null);
        List<ResultadoCaso> intentos = new ArrayList<>();
        int maximo = 1 + suite.config().reintentos();
        do {
            intentos.add(ejecutarIntento(suite, caso, sesion, intentos.size() + 1));
        } while (intentos.size() < maximo
                && !Thread.currentThread().isInterrupted()
                && intentos.get(intentos.size() - 1).veredicto().estado()
                        != EstadoVeredicto.CUMPLE);
        ResultadoCaso elegido = intentos.get(0);
        boolean inestable = false;
        for (ResultadoCaso intento : intentos) {
            EstadoVeredicto estado = intento.veredicto().estado();
            inestable |= estado != intentos.get(0).veredicto().estado();
            if (gravedad(estado) >= gravedad(elegido.veredicto().estado())) {
                elegido = intento;
            }
        }
        ResultadoCaso resultado =
                new ResultadoCaso(
                        caso.id(),
                        elegido.veredicto(),
                        elegido.traza(),
                        Duration.ofNanos(System.nanoTime() - comienzo),
                        intentos.size(),
                        inestable);
        notificar(suite, caso, ProgresoEjecucion.Tipo.CASO_FIN, 0, false, null);
        return resultado;
    }

    private static int gravedad(EstadoVeredicto estado) {
        return switch (estado) {
            case CUMPLE -> 0;
            case NO_CONCLUYENTE -> 1;
            case NO_CUMPLE -> 2;
        };
    }

    private ResultadoCaso ejecutarIntento(
            Suite suite, Caso caso, SesionService sesion, int intento) {
        long comienzo = System.nanoTime();
        TrazaEnCurso traza =
                new TrazaEnCurso(
                        suite,
                        caso,
                        intento,
                        evaluacion.iniciarCaso(Contexto.deCaso(proyecto, suite, caso)));
        String motivo;
        Optional<Rol> rol = caso.rol() == null ? Optional.empty() : proyecto.buscarRol(caso.rol());
        if (caso.rol() != null && rol.isEmpty()) {
            motivo = "El proyecto no declara el rol " + caso.rol() + "; el caso no se ejecutó";
        } else if (caso.rol() != null && proyecto.pasosLogin().isEmpty()) {
            motivo =
                    "El caso usa el rol "
                            + caso.rol()
                            + ", pero el proyecto no declara pasos de login; el caso no se"
                            + " ejecutó";
        } else if (!caso.ataques().isEmpty()) {
            motivo = "Los ataques todavía no se expanden (v0.2); el caso no se ejecutó";
        } else {
            motivo = ejecutarPasos(caso, rol.orElse(null), suite.config(), traza, sesion);
        }
        Traza completa = traza.terminar();
        Veredicto veredicto = traza.evaluacion.terminar(motivo);
        if (traza.pasoInalcanzable
                && caso.siInalcanzable() == EstadoVeredicto.CUMPLE
                && veredicto.estado() == EstadoVeredicto.NO_CONCLUYENTE) {
            veredicto =
                    new Veredicto(
                            EstadoVeredicto.CUMPLE,
                            veredicto.hallazgos(),
                            "Inalcanzable, como declara el caso (siInalcanzable: CUMPLE): "
                                    + motivo);
        }
        ResultadoCaso resultado =
                new ResultadoCaso(
                        caso.id(),
                        veredicto,
                        completa,
                        Duration.ofNanos(System.nanoTime() - comienzo),
                        1,
                        false);
        return resultado;
    }

    /**
     * Ejecuta los pasos en una sesión nueva, después del login si hay rol; devuelve por qué no
     * terminó, o null si terminó.
     */
    private String ejecutarPasos(
            Caso caso, Rol rol, ConfigEjecucion config, TrazaEnCurso traza, SesionService sesion) {
        ClienteAgente cliente;
        try {
            cliente = sesion.abrir(proyecto, config.oculto());
        } catch (IOException | RuntimeException e) {
            REGISTRO.log(Level.WARNING, "No se pudo abrir la sesión del caso " + caso.id(), e);
            return "No se pudo abrir la sesión: " + e.getMessage();
        }
        int ultimoPaso = 0;
        try {
            try {
                cliente.configurarGanchos(Canarios.configuracionGanchos(proyecto, caso));
            } catch (IOException | RuntimeException e) {
                REGISTRO.log(Level.WARNING, "No se pudo configurar los ganchos de " + caso.id(), e);
                return "No se pudo configurar los ganchos del agente: " + e.getMessage();
            }
            if (rol != null) {
                String fallo = iniciarSesion(cliente, rol, config, traza);
                if (fallo != null) {
                    return fallo;
                }
            }
            if (!caso.fallos().isEmpty()) {
                if (rol == null) {
                    esperarPrimeraVentana(cliente, config.esperaMaximaPaso(), caso.id());
                }
                try {
                    cliente.configurarGanchos(Canarios.configuracionGanchos(proyecto, caso, true));
                } catch (IOException | RuntimeException e) {
                    return "No se pudieron activar los fallos del caso: " + e.getMessage();
                }
            }
            for (Paso paso : caso.pasos()) {
                ultimoPaso = paso.orden();
                String fallo =
                        ejecutarPaso(
                                cliente,
                                paso,
                                paso.orden(),
                                "El paso " + paso.orden(),
                                paso.valor(),
                                config,
                                traza);
                if (fallo != null) {
                    traza.pasoInalcanzable = inalcanzable(paso.accion(), traza.ultimoCodigo);
                    return fallo;
                }
            }
            return null;
        } finally {
            sesion.cerrar();
            traza.agente(cliente.tomarEventos(), ultimoPaso);
        }
    }

    /**
     * Ejecuta los pasos de login del proyecto con las credenciales del rol y, si todos terminan con
     * {@code OK}, marca la sesión como activa; devuelve por qué falló, o null si se inició sesión.
     */
    private String iniciarSesion(
            ClienteAgente cliente, Rol rol, ConfigEjecucion config, TrazaEnCurso traza) {
        for (Paso plantilla : proyecto.pasosLogin()) {
            Paso paso =
                    new Paso(
                            plantilla.orden(),
                            plantilla.accion(),
                            plantilla.objetivo(),
                            reemplazar(plantilla.valor(), rol.usuario(), rol.contrasena()),
                            plantilla.esperaMaxima(),
                            plantilla.extensiones());
            String fallo =
                    ejecutarPaso(
                            cliente,
                            paso,
                            0,
                            "El paso " + plantilla.orden() + " del login",
                            reemplazar(plantilla.valor(), rol.usuario(), VALOR_OCULTO),
                            config,
                            traza);
            if (fallo != null) {
                return "No se pudo iniciar sesión con el rol " + rol.nombre() + ": " + fallo;
            }
        }
        traza.iniciarSesion();
        Map<String, Object> sesion = new LinkedHashMap<>();
        sesion.put("activa", true);
        sesion.put("rol", rol.nombre());
        sesion.put("usuario", rol.usuario());
        sesion.put("criterio", "pasos de login del proyecto terminados con OK");
        traza.motor(TipoEvento.SESION, 0, sesion);
        return null;
    }

    /**
     * Indica si un paso que no terminó con {@code OK} no se pudo alcanzar: el componente no existe
     * o no admite la acción, o la condición de un {@code ESPERAR} nunca se cumplió.
     */
    static boolean inalcanzable(Accion accion, CodigoResultado codigo) {
        return codigo == CodigoResultado.NO_ENCONTRADO
                || codigo == CodigoResultado.NO_ALCANZABLE
                || (accion == Accion.ESPERAR && codigo == CodigoResultado.TIEMPO_AGOTADO);
    }

    /** Reemplaza las variables de un valor de login; null se mantiene. */
    private static String reemplazar(String valor, String usuario, String contrasena) {
        return valor == null
                ? null
                : valor.replace(VARIABLE_USUARIO, usuario).replace(VARIABLE_CONTRASENA, contrasena);
    }

    /**
     * Ejecuta un paso; devuelve por qué falló, o null si terminó con {@code OK}.
     *
     * @param numero número de paso de los eventos: el orden del paso en el caso, o 0 en el login
     * @param nombre cómo se nombra el paso en el motivo de un fallo
     * @param valorTraza valor que se registra en el {@code PASO_INICIO}
     */
    private String ejecutarPaso(
            ClienteAgente cliente,
            Paso paso,
            int numero,
            String nombre,
            String valorTraza,
            ConfigEjecucion config,
            TrazaEnCurso traza) {
        int restantes = reintentosEspera;
        ResultadoPasoDto resultado;
        while (true) {
            resultado = ejecutarIntento(cliente, paso, numero, valorTraza, config, traza);
            if (paso.accion() != Accion.ESPERAR
                    || resultado.getCodigo() != CodigoResultado.TIEMPO_AGOTADO
                    || restantes == 0
                    || Thread.currentThread().isInterrupted()) {
                break;
            }
            restantes--;
        }
        traza.ultimoCodigo = resultado.getCodigo();
        if (resultado.getCodigo() == CodigoResultado.OK) {
            return null;
        }
        String objetivo =
                paso.objetivo() == null ? null : TraductorProtocolo.describir(paso.objetivo());
        return nombre
                + " ("
                + paso.accion()
                + (objetivo == null ? "" : " " + objetivo)
                + ") terminó con "
                + resultado.getCodigo()
                + (resultado.getDetalle() == null ? "" : ": " + resultado.getDetalle());
    }

    /** Ejecuta un intento y conserva todos sus eventos, incluso si termina por tiempo agotado. */
    private ResultadoPasoDto ejecutarIntento(
            ClienteAgente cliente,
            Paso paso,
            int numero,
            String valorTraza,
            ConfigEjecucion config,
            TrazaEnCurso traza) {
        PasoDto dto = TraductorProtocolo.aPasoDto(paso, config);
        String objetivo =
                paso.objetivo() == null ? null : TraductorProtocolo.describir(paso.objetivo());
        Map<String, Object> inicio = new LinkedHashMap<>();
        inicio.put("accion", dto.getAccion());
        poner(inicio, "objetivo", objetivo);
        poner(inicio, "valor", valorTraza);
        inicio.put("modo", dto.getModo());
        traza.motor(TipoEvento.PASO_INICIO, numero, inicio);
        notificar(
                traza.suite,
                traza.caso,
                ProgresoEjecucion.Tipo.PASO_INICIO,
                paso.orden(),
                numero == 0,
                null);

        long comienzo = System.nanoTime();
        ResultadoPasoDto resultado;
        Map<String, Object> captura = null;
        try {
            if (paso.accion() == Accion.CAPTURAR) {
                captura =
                        capturar(
                                cliente,
                                traza.caso.id(),
                                traza.intento,
                                paso,
                                numero == 0 ? "login-" + paso.orden() : String.valueOf(numero));
                resultado = new ResultadoPasoDto(CodigoResultado.OK, null, milisDesde(comienzo));
            } else {
                resultado = cliente.enviarPaso(dto);
            }
        } catch (IOException e) {
            resultado =
                    new ResultadoPasoDto(
                            CodigoResultado.ERROR, e.getMessage(), milisDesde(comienzo));
        }
        traza.agente(cliente.tomarEventos(), numero);
        if (captura != null) {
            traza.motor(TipoEvento.CAPTURA, numero, captura);
        }

        Map<String, Object> fin = new LinkedHashMap<>();
        fin.put("codigo", resultado.getCodigo().name());
        poner(fin, "detalle", resultado.getDetalle());
        fin.put("duracionMs", resultado.getDuracionMs());
        traza.motor(TipoEvento.PASO_FIN, numero, fin);
        notificar(
                traza.suite,
                traza.caso,
                ProgresoEjecucion.Tipo.PASO_FIN,
                paso.orden(),
                numero == 0,
                resultado.getCodigo());

        return resultado;
    }

    /**
     * Pide la captura al agente y la guarda en la carpeta de resultados.
     *
     * @return los datos del evento {@code CAPTURA}
     * @throws IOException si el agente no la toma, no hay carpeta o no se puede guardar
     */
    private Map<String, Object> capturar(
            ClienteAgente cliente, String idCaso, int intento, Paso paso, String sufijo)
            throws IOException {
        Optional<Path> carpeta = sesiones.carpetaResultados();
        if (carpeta.isEmpty()) {
            throw new IOException("No hay carpeta de resultados donde guardar la captura");
        }
        CapturaDto captura = cliente.pedirCaptura(ventanaACapturar(paso));
        if (!"png".equalsIgnoreCase(captura.getFormato())) {
            throw new IOException("El agente envió una captura en formato " + captura.getFormato());
        }
        byte[] imagen;
        try {
            imagen = Base64.getDecoder().decode(captura.getBase64());
        } catch (IllegalArgumentException e) {
            throw new IOException("El agente envió una captura que no está en Base64", e);
        }
        String nombre =
                nombreArchivo(idCaso)
                        + (intento > 1 ? "-intento" + intento : "")
                        + "-"
                        + sufijo
                        + ".png";
        Path capturas = carpeta.get().resolve(CARPETA_CAPTURAS);
        Files.createDirectories(capturas);
        Files.write(capturas.resolve(nombre), imagen);
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("archivo", CARPETA_CAPTURAS + "/" + nombre);
        datos.put("formato", "PNG");
        return datos;
    }

    /** Título o clase de la ventana que pide el paso, o null para la ventana activa. */
    private static String ventanaACapturar(Paso paso) {
        if (paso.objetivo() == null) {
            return null;
        }
        for (Criterio criterio : paso.objetivo().criterios()) {
            if (ESTRATEGIAS_VENTANA.contains(criterio.estrategia())) {
                return criterio.valor();
            }
        }
        return null;
    }

    /** Id del caso con solo letras ASCII, dígitos, punto, guion y guion bajo. */
    private static String nombreArchivo(String idCaso) {
        return idCaso.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static long milisDesde(long comienzo) {
        return Duration.ofNanos(System.nanoTime() - comienzo).toMillis();
    }

    private Manifiesto manifiesto(Suite suite, Instant fecha) {
        return new Manifiesto(
                Huellas.jar(proyecto.jar()),
                VersionMotor.motor(),
                VersionMotor.java(),
                VersionMotor.sistemaOperativo(),
                suite.config().semilla(),
                Huellas.suite(suite),
                fecha);
    }

    private void notificar(
            Suite suite,
            Caso caso,
            ProgresoEjecucion.Tipo tipo,
            int numeroPaso,
            boolean login,
            CodigoResultado codigo) {
        ProgresoEjecucion progreso =
                new ProgresoEjecucion(
                        tipo,
                        suite.nombre(),
                        suite.casos().size(),
                        caso == null ? null : caso.id(),
                        numeroPaso,
                        caso == null
                                ? 0
                                : (login ? proyecto.pasosLogin().size() : caso.pasos().size()),
                        login,
                        codigo);
        try {
            synchronized (bloqueoObservador) {
                observador.actualizar(progreso);
            }
        } catch (RuntimeException e) {
            REGISTRO.log(Level.WARNING, "Falló el observador de progreso", e);
        }
    }

    private static void poner(Map<String, Object> datos, String clave, Object valor) {
        if (valor != null) {
            datos.put(clave, valor);
        }
    }

    /** Eventos de la traza de un caso, numerados en orden de llegada. */
    private static final class TrazaEnCurso {

        private final Suite suite;
        private final Caso caso;
        private final int intento;
        private final List<Evento> eventos = new ArrayList<>();
        private final EvaluacionCaso evaluacion;
        private boolean sesionActiva;

        /** Código con el que terminó el último paso ejecutado; null si ninguno respondió. */
        private CodigoResultado ultimoCodigo;

        /** Si un paso del caso (no del login) no se pudo alcanzar. */
        private boolean pasoInalcanzable;

        TrazaEnCurso(Suite suite, Caso caso, int intento, EvaluacionCaso evaluacion) {
            this.suite = suite;
            this.caso = caso;
            this.intento = intento;
            this.evaluacion = evaluacion;
        }

        void motor(TipoEvento tipo, int numeroPaso, Map<String, Object> datos) {
            registrar(new Evento(eventos.size(), Instant.now(), tipo, contexto(numeroPaso), datos));
        }

        void agente(List<EventoDto> recibidos, int numeroPaso) {
            for (EventoDto dto : recibidos) {
                Evento evento;
                try {
                    evento = TraductorProtocolo.aEvento(dto, eventos.size(), contexto(numeroPaso));
                } catch (IllegalArgumentException e) {
                    REGISTRO.log(Level.WARNING, "Se descartó un evento del agente: " + dto, e);
                    continue;
                }
                registrar(evento);
            }
        }

        private void registrar(Evento evento) {
            evaluacion.registrarEvento(evento);
            eventos.add(evento);
        }

        /** Desde aquí los eventos llevan el rol del caso y {@code sesionActiva=true}. */
        void iniciarSesion() {
            sesionActiva = true;
        }

        Traza terminar() {
            return new Traza(caso.id(), eventos);
        }

        private ContextoEvento contexto(int numeroPaso) {
            return new ContextoEvento(
                    caso.id(), numeroPaso, sesionActiva ? caso.rol() : null, sesionActiva);
        }
    }
}
