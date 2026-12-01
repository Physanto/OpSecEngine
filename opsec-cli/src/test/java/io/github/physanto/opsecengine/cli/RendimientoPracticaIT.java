package io.github.physanto.opsecengine.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.dominio.resultado.EstadoVeredicto;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoCaso;
import io.github.physanto.opsecengine.dominio.resultado.Veredicto;
import io.github.physanto.opsecengine.dominio.traza.Evento;
import io.github.physanto.opsecengine.dominio.traza.TipoEvento;
import io.github.physanto.opsecengine.dominio.traza.Traza;
import io.github.physanto.opsecengine.nucleo.ejecucion.EjecucionService;
import io.github.physanto.opsecengine.nucleo.evaluacion.EvaluacionService;
import io.github.physanto.opsecengine.nucleo.extensiones.RegistroExtensiones;
import io.github.physanto.opsecengine.nucleo.proyecto.ProyectoService;
import io.github.physanto.opsecengine.nucleo.sesion.LanzadorProceso;
import io.github.physanto.opsecengine.nucleo.sesion.SesionService;
import io.github.physanto.opsecengine.oraculos.EvaluadorCalidadGui;
import io.github.physanto.opsecengine.oraculos.EvaluadorTiemposRespuesta;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Contrasta las dos variantes de F11–F13 con trazas de la aplicación real (#69). */
class RendimientoPracticaIT {
    private static final Duration ESPERA = Duration.ofSeconds(30);
    private static final int REPETICIONES = 3;
    private static final long UMBRAL_RESPUESTA_MS = 1500;

    @TempDir Path registros;
    private LanzadorProceso lanzador;

    @BeforeEach
    void prepararAgente() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "La prueba de rendimiento requiere pantalla");
        lanzador = new LanzadorProceso(UbicadorAgente.ubicar(null), registros);
    }

    @ParameterizedTest(name = "F11 corregido={0}")
    @ValueSource(booleans = {false, true})
    void detectaElBloqueoDelEdtConElOraculoRegistrado(boolean corregido) throws Exception {
        ResultadoCaso caso = ejecutar("f11", corregido);
        comprobarVeredicto(caso.veredicto(), corregido, "INTERFAZ-CONGELADA", 1);
        List<Evento> bloqueos =
                caso.traza().deTipo(TipoEvento.TIEMPO).stream()
                        .filter(evento -> evento.texto("medida").orElse("").equals("EDT_BLOQUEADO"))
                        .toList();
        assertThat(bloqueos).hasSize(corregido ? 0 : 1);
        for (Evento bloqueo : bloqueos) {
            long duracion = bloqueo.numero("duracionMs").orElseThrow().longValue();
            long umbral = bloqueo.numero("umbralMs").orElseThrow().longValue();
            assertThat(duracion).isGreaterThan(umbral);
            System.out.printf("F11: bloqueo de %d ms, umbral de %d ms%n", duracion, umbral);
        }
    }

    @ParameterizedTest(name = "F12 corregido={0}")
    @ValueSource(booleans = {false, true})
    void detectaVentanasRetenidasAntesDeCerrarLaApp(boolean corregido) throws Exception {
        ResultadoCaso caso = ejecutar("f12", corregido);
        long fin = caso.traza().deTipo(TipoEvento.PASO_FIN).getLast().secuencia();
        List<String> abiertas = new ArrayList<>();
        Map<String, EvaluadorCalidadGui.Ventana> cierres = new LinkedHashMap<>();
        for (Evento evento : caso.traza().entre(0, fin)) {
            if (!evento.texto("titulo").orElse("").equals("Ventana temporal")) continue;
            if (evento.tipo() == TipoEvento.VENTANA_ABIERTA) {
                abiertas.add(evento.texto("ventanaId").orElseThrow());
            } else if (evento.tipo() == TipoEvento.VENTANA_CERRADA) {
                String id = evento.texto("ventanaId").orElseThrow();
                boolean liberada = evento.booleano("liberada").orElseThrow();
                cierres.put(id, new EvaluadorCalidadGui.Ventana(id, !liberada, evento.secuencia()));
            }
        }
        assertThat(abiertas).hasSize(3).doesNotHaveDuplicates();
        assertThat(cierres.keySet()).containsExactlyInAnyOrderElementsOf(abiertas);
        Veredicto veredicto =
                new EvaluadorCalidadGui()
                        .evaluarLiberacion(abiertas, List.copyOf(cierres.values()));
        comprobarVeredicto(veredicto, corregido, "VENTANA-NO-LIBERADA", 3);
        System.out.printf(
                "F12 corregido=%s: %d de %d ventanas retenidas%n",
                corregido, veredicto.hallazgos().size(), abiertas.size());
    }

    @ParameterizedTest(name = "F13 corregido={0}")
    @ValueSource(booleans = {false, true})
    void detectaDemoraHastaLaConfirmacionSinConfundirlaConBloqueo(boolean corregido)
            throws Exception {
        List<Traza> muestras = new ArrayList<>();
        for (int i = 0; i < REPETICIONES; i++) {
            ResultadoCaso caso = ejecutar("f13", corregido);
            assertThat(caso.veredicto().estado()).isEqualTo(EstadoVeredicto.CUMPLE);
            muestras.add(medirRespuestaCompleta(caso.traza()));
        }
        var resultado =
                new EvaluadorTiemposRespuesta()
                        .evaluar(muestras, "F13-CASO", 2, REPETICIONES, UMBRAL_RESPUESTA_MS);
        comprobarVeredicto(resultado.veredicto(), corregido, "RESPUESTA-LENTA", 1);
        assertThat(resultado.resumen().muestras()).isEqualTo(REPETICIONES);
        System.out.printf(
                "F13 corregido=%s: mediana %s ms, p95 %d ms, umbral %d ms%n",
                corregido,
                resultado.resumen().medianaMs(),
                resultado.resumen().percentil95Ms(),
                UMBRAL_RESPUESTA_MS);
    }

    private ResultadoCaso ejecutar(String fallo, boolean corregido) throws Exception {
        Path raiz =
                Path.of(System.getProperty("opsec.demo")).toAbsolutePath().normalize().getParent();
        Path carpeta =
                raiz.resolve(
                        Path.of(
                                "apps-practica",
                                "clientes-vulnerable",
                                "ejemplos",
                                "rendimiento",
                                fallo));
        ProyectoService proyectos = new ProyectoService();
        Proyecto proyecto =
                proyectos.cargarProyecto(
                        carpeta.resolve(corregido ? "proyecto-corregido.yaml" : "proyecto.yaml"));
        var suite =
                proyectos.cargarSuite(
                        carpeta.resolve(Path.of("suites", fallo + ".yaml")), proyecto);
        ResultadoCaso caso;
        try (SesionService sesiones = new SesionService(lanzador, ESPERA, ESPERA)) {
            caso =
                    new EjecucionService(
                                    proyecto,
                                    sesiones,
                                    new EvaluacionService(RegistroExtensiones.descubrir()))
                            .ejecutar(suite)
                            .casos()
                            .getFirst();
        }
        assertThat(caso.traza().deTipo(TipoEvento.PASO_FIN))
                .as("Flujo de %s, corregido=%s", fallo, corregido)
                .hasSize(suite.casos().getFirst().pasos().size())
                .allSatisfy(paso -> assertThat(paso.datos().get("codigo")).isEqualTo("OK"));
        return caso;
    }

    private static void comprobarVeredicto(
            Veredicto veredicto, boolean corregido, String id, int cantidad) {
        assertThat(veredicto.estado())
                .as("%s, corregido=%s: %s", id, corregido, veredicto.motivo())
                .isEqualTo(corregido ? EstadoVeredicto.CUMPLE : EstadoVeredicto.NO_CUMPLE);
        assertThat(veredicto.hallazgos())
                .hasSize(corregido ? 0 : cantidad)
                .allSatisfy(hallazgo -> assertThat(hallazgo.oraculoId()).isEqualTo(id));
    }

    private static Traza medirRespuestaCompleta(Traza original) {
        Evento inicio =
                original.deTipo(TipoEvento.PASO_INICIO).stream()
                        .filter(paso -> paso.contexto().numeroPaso() == 2)
                        .findFirst()
                        .orElseThrow();
        Evento fin = original.deTipo(TipoEvento.PASO_FIN).getLast();
        assertThat(fin.contexto().numeroPaso()).isEqualTo(3);
        long duracion = Duration.between(inicio.instante(), fin.instante()).toMillis();
        assertThat(duracion).isNotNegative();
        // Muestra derivada de dos marcas del motor para la API local de tiempos.
        Evento medida =
                new Evento(
                        fin.secuencia(),
                        fin.instante(),
                        TipoEvento.TIEMPO,
                        inicio.contexto(),
                        Map.of("medida", "RESPUESTA_ACCION", "duracionMs", duracion));
        return new Traza(original.casoId(), List.of(medida));
    }
}
