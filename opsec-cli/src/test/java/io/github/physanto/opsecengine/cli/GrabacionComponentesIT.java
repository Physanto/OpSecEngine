package io.github.physanto.opsecengine.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import io.github.physanto.opsecengine.dominio.caso.Accion;
import io.github.physanto.opsecengine.dominio.caso.Paso;
import io.github.physanto.opsecengine.dominio.caso.Suite;
import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoCaso;
import io.github.physanto.opsecengine.dominio.traza.TipoEvento;
import io.github.physanto.opsecengine.nucleo.ejecucion.EjecucionService;
import io.github.physanto.opsecengine.nucleo.evaluacion.EvaluacionService;
import io.github.physanto.opsecengine.nucleo.extensiones.RegistroExtensiones;
import io.github.physanto.opsecengine.nucleo.generacion.SuiteYaml;
import io.github.physanto.opsecengine.nucleo.grabacion.GrabacionService;
import io.github.physanto.opsecengine.nucleo.grabacion.ResultadoGrabacion;
import io.github.physanto.opsecengine.nucleo.proyecto.ProyectoService;
import io.github.physanto.opsecengine.nucleo.sesion.ClienteAgente;
import io.github.physanto.opsecengine.nucleo.sesion.LanzadorProceso;
import io.github.physanto.opsecengine.nucleo.sesion.SesionService;
import io.github.physanto.opsecengine.protocolo.dto.CodigoResultado;
import io.github.physanto.opsecengine.protocolo.dto.CriterioDto;
import io.github.physanto.opsecengine.protocolo.dto.LocalizadorDto;
import io.github.physanto.opsecengine.protocolo.dto.PasoDto;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Graba, valida y reproduce los controles de navegación de la app de práctica (#68). */
class GrabacionComponentesIT {
    private static final Duration ESPERA = Duration.ofSeconds(30);

    @Test
    void grabaLaNavegacionLaListaYLosDialogosYReproduceLaSuite() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "La grabadora requiere pantalla");
        Path raiz =
                Path.of(System.getProperty("opsec.demo")).toAbsolutePath().normalize().getParent();
        Path proyectoYaml =
                raiz.resolve(
                        Path.of(
                                "apps-practica",
                                "clientes-vulnerable",
                                "ejemplos",
                                "componentes",
                                "proyecto.yaml"));
        ProyectoService configuracion = new ProyectoService();
        Proyecto proyecto = configuracion.cargarProyecto(proyectoYaml);
        Path registros = Files.createTempDirectory(Path.of("target"), "grabacion-componentes-");
        LanzadorProceso lanzador = new LanzadorProceso(UbicadorAgente.ubicar(null), registros);
        GrabacionService grabadora = new GrabacionService();

        ResultadoGrabacion grabado;
        try (SesionService sesiones = new SesionService(lanzador, ESPERA, ESPERA)) {
            ClienteAgente cliente = sesiones.abrir(proyecto, false);
            grabadora.iniciarGrabacion(cliente);
            pulsar(cliente, "Componentes");
            pulsar(cliente, "Ver tabla");
            pulsar(cliente, "Siguiente persona");
            paso(cliente, "ESPERAR", "TEXTO", "Persona seleccionada: P002", null);
            pulsar(cliente, "Ver lista");
            paso(cliente, "SELECCIONAR", "ETIQUETA", "Categorías", "Soporte");
            paso(cliente, "ESPERAR", "TEXTO", "Categoría seleccionada: Soporte", null);
            pulsar(cliente, "Abrir detalle");
            paso(cliente, "ESPERAR", "TITULO_VENTANA", "Detalle de práctica", null);
            pulsar(cliente, "Abrir confirmación");
            paso(cliente, "ESPERAR", "TITULO_VENTANA", "Confirmación de práctica", null);
            pulsar(cliente, "Aceptar confirmación");
            pulsar(cliente, "Cerrar detalle");
            grabado = grabadora.terminarGrabacion(cliente, "componentes-grabados", "COMPONENTES");
        }

        assertThat(grabado.advertencias()).isEmpty();
        List<Paso> pasos = grabado.suite().casos().getFirst().pasos();
        assertThat(pasos)
                .extracting(Paso::accion)
                .containsExactly(
                        Accion.PULSAR,
                        Accion.PULSAR,
                        Accion.PULSAR,
                        Accion.PULSAR,
                        Accion.SELECCIONAR,
                        Accion.PULSAR,
                        Accion.PULSAR,
                        Accion.PULSAR,
                        Accion.PULSAR);
        assertThat(pasos.get(4).valor()).isEqualTo("Soporte");

        Path suiteYaml = registros.resolve("componentes-grabados.yaml");
        SuiteYaml.guardar(grabado.suite(), suiteYaml);
        Suite suite = configuracion.cargarSuite(suiteYaml, proyecto);
        ResultadoCaso resultado;
        try (SesionService sesiones = new SesionService(lanzador, ESPERA, ESPERA)) {
            resultado =
                    new EjecucionService(
                                    proyecto,
                                    sesiones,
                                    new EvaluacionService(RegistroExtensiones.descubrir()))
                            .ejecutar(suite)
                            .casos()
                            .getFirst();
        }
        assertThat(resultado.traza().deTipo(TipoEvento.PASO_FIN))
                .hasSize(pasos.size())
                .allSatisfy(evento -> assertThat(evento.datos().get("codigo")).isEqualTo("OK"));
        assertThat(resultado.traza().deTipo(TipoEvento.VENTANA_ABIERTA))
                .extracting(evento -> evento.texto("titulo").orElse(""))
                .containsSubsequence(
                        "Componentes de práctica",
                        "Detalle de práctica",
                        "Confirmación de práctica");
    }

    private static void pulsar(ClienteAgente cliente, String texto) throws IOException {
        paso(cliente, "PULSAR", "TEXTO", texto, null);
    }

    private static void paso(
            ClienteAgente cliente, String accion, String estrategia, String objetivo, String valor)
            throws IOException {
        LocalizadorDto localizador =
                new LocalizadorDto(List.of(new CriterioDto(estrategia, objetivo)));
        var resultado =
                cliente.enviarPaso(new PasoDto(accion, localizador, valor, "EVENTOS", 10_000));
        assertThat(resultado.getCodigo())
                .as("%s %s: %s", accion, objetivo, resultado.getDetalle())
                .isEqualTo(CodigoResultado.OK);
    }
}
