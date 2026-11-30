package io.github.physanto.opsecengine.verificacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import io.github.physanto.opsecengine.ataques.CargadorPayloads;
import io.github.physanto.opsecengine.ataques.CategoriaPayload;
import io.github.physanto.opsecengine.ataques.Payload;
import io.github.physanto.opsecengine.ataques.TipoCampo;
import io.github.physanto.opsecengine.dominio.caso.ConfigEjecucion;
import io.github.physanto.opsecengine.dominio.caso.Enfoque;
import io.github.physanto.opsecengine.dominio.caso.ModoAccion;
import io.github.physanto.opsecengine.dominio.caso.Suite;
import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.dominio.resultado.EstadoVeredicto;
import io.github.physanto.opsecengine.dominio.resultado.Hallazgo;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoCaso;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoSuite;
import io.github.physanto.opsecengine.nucleo.ejecucion.EjecucionService;
import io.github.physanto.opsecengine.nucleo.evaluacion.EvaluacionService;
import io.github.physanto.opsecengine.nucleo.extensiones.RegistroExtensiones;
import io.github.physanto.opsecengine.nucleo.generacion.GeneracionService;
import io.github.physanto.opsecengine.nucleo.proyecto.ProyectoService;
import io.github.physanto.opsecengine.nucleo.sesion.LanzadorProceso;
import io.github.physanto.opsecengine.nucleo.sesion.SesionService;
import io.github.physanto.opsecengine.soporte.DatosEjemplo;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Cierre de #26: los casos de inyección SQL que genera el {@link
 * io.github.physanto.opsecengine.oraculos.GeneradorValidacion} real se guardan, se vuelven a leer y
 * se ejecutan con el agente real contra la app de práctica.
 *
 * <p>Con la app vulnerable (F4 concatena usuario y contraseña en un {@code Statement}) todos los
 * casos dan {@code NO_CUMPLE} por {@code SQLI-CANARIO}, desde cada campo al que aplica el payload;
 * con la corregida ({@code PreparedStatement}) ninguno lo da. Es decir, la generación automática
 * encuentra el fallo sin que nadie escriba el caso. La ejecuta failsafe; se omite sin pantalla. Usa
 * los proyectos de {@code demo/sec-001}.
 */
class GeneracionValidacionIT {

    private static final Duration ESPERA = Duration.ofSeconds(30);
    private static final int SESIONES = 2;

    /** Holgada: el primer paso incluye el arranque de la app, con varias JVM a la vez. */
    private static final Duration ESPERA_PASO = Duration.ofSeconds(20);

    @Test
    void losCasosGeneradosDetectanLaInyeccionSqlSoloEnLaAppVulnerable() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "necesita pantalla");
        List<Payload> sql =
                new CargadorPayloads()
                        .cargarIncluidos().stream()
                                .filter(p -> p.categoria() == CategoriaPayload.INYECCION_SQL)
                                .toList();
        assertThat(sql).isNotEmpty().allMatch(Payload::usaCanario);
        long esperados =
                sql.stream().filter(p -> p.sirvePara(TipoCampo.TEXTO)).count()
                        + sql.stream().filter(p -> p.sirvePara(TipoCampo.CONTRASENA)).count();

        ResultadoSuite vulnerable = generarYEjecutar("proyecto.yaml", sql);
        assertThat(vulnerable.casos()).hasSize((int) esperados);
        assertThat(vulnerable.casos())
                .allSatisfy(caso -> {
                    assertThat(caso.veredicto().estado())
                            .as(caso.casoId())
                            .isEqualTo(EstadoVeredicto.NO_CUMPLE);
                    assertThat(oraculos(caso)).as(caso.casoId()).contains("SQLI-CANARIO");
                });

        ResultadoSuite corregida = generarYEjecutar("proyecto-corregido.yaml", sql);
        assertThat(corregida.casos()).hasSize((int) esperados);
        assertThat(corregida.casos())
                .allSatisfy(caso -> {
                    assertThat(oraculos(caso)).as(caso.casoId()).doesNotContain("SQLI-CANARIO");
                    assertThat(caso.veredicto().estado())
                            .as(caso.casoId())
                            .isEqualTo(EstadoVeredicto.CUMPLE);
                });
    }

    private static List<String> oraculos(ResultadoCaso caso) {
        return caso.veredicto().hallazgos().stream().map(Hallazgo::oraculoId).toList();
    }

    /**
     * Genera la suite de validación para el proyecto de {@code demo/sec-001}, la guarda en YAML, la
     * vuelve a leer, como haría la CLI, y la ejecuta con el agente real.
     */
    private static ResultadoSuite generarYEjecutar(String archivoProyecto, List<Payload> payloads)
            throws Exception {
        Path jarAgente = Path.of(System.getProperty("opsec.agente.jar"));
        Path carpetaDemo = Path.of("..", "demo", "sec-001").toAbsolutePath().normalize();
        ProyectoService proyectos = new ProyectoService();
        Proyecto proyecto =
                RecetaValidacion.conAdaptador(
                        proyectos.cargarProyecto(carpetaDemo.resolve(archivoProyecto)), payloads);
        assertThat(proyecto.jar())
                .as("Construir también la app de práctica con -am")
                .isRegularFile();
        Path salida =
                Files.createDirectories(
                        Path.of("target", "registros-it", "validacion-" + System.nanoTime())
                                .toAbsolutePath());

        GeneracionService generacion =
                new GeneracionService(RegistroExtensiones.descubrir(), proyectos);
        Suite generada =
                generacion.generar(
                        proyecto,
                        DatosEjemplo.mapaClientes(),
                        Set.of(Enfoque.VALIDACION),
                        List.of());
        Suite leida = generacion.guardar(generada, proyecto, salida.resolve("validacion.yaml"));
        Suite suite =
                new Suite(
                        leida.nombre(),
                        leida.version(),
                        leida.enfoques(),
                        new ConfigEjecucion(ModoAccion.EVENTOS, false, ESPERA_PASO, 0, 0, SESIONES),
                        leida.casos(),
                        leida.enumeracionUsuarios(),
                        leida.extensiones());

        try (SesionService sesiones =
                new SesionService(new LanzadorProceso(jarAgente, salida), ESPERA, ESPERA)) {
            return new EjecucionService(
                            proyecto,
                            sesiones,
                            new EvaluacionService(RegistroExtensiones.descubrir()))
                    .ejecutar(suite);
        }
    }
}
