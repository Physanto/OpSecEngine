package io.github.physanto.opsecengine.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.physanto.opsecengine.nucleo.ejecucion.ObservadorProgreso;
import io.github.physanto.opsecengine.nucleo.ejecucion.ProgresoEjecucion;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

/**
 * Pruebas de {@code opsec ejecutar} que no lanzan la aplicación: errores de configuración y el jar
 * del agente que trae la CLI. La ejecución de punta a punta está en las pruebas de integración.
 */
class ComandoEjecutarTest {

    private final StringWriter salida = new StringWriter();
    private final StringWriter errores = new StringWriter();

    @TempDir Path carpeta;

    @Test
    void sinSuitesTerminaConError() throws Exception {
        Path proyecto = escribir("proyecto.yaml", "app: {jar: app.jar}\n");

        assertThat(ejecutar("ejecutar", proyecto.toString()))
                .isEqualTo(ComandoEjecutar.CODIGO_ERROR);
        assertThat(errores.toString()).contains("No hay suites que ejecutar");
    }

    @Test
    void unProyectoInvalidoTerminaConError() throws Exception {
        Path proyecto = escribir("proyecto.yaml", "app: {}\n");

        assertThat(ejecutar("ejecutar", proyecto.toString()))
                .isEqualTo(ComandoEjecutar.CODIGO_ERROR);
        assertThat(errores.toString()).contains("'jar'");
    }

    @Test
    void unAgenteQueNoExisteTerminaConError() throws Exception {
        Path proyecto = escribir("proyecto.yaml", "app: {jar: app.jar}\n");
        Path suite =
                escribir(
                        "suite.yaml",
                        "suite: s\ncasos:\n  - id: A\n    pasos:\n      - esperar: 10\n");

        int codigo =
                ejecutar(
                        "ejecutar",
                        proyecto.toString(),
                        "--suite",
                        suite.toString(),
                        "--agente",
                        carpeta.resolve("no-existe.jar").toString());

        assertThat(codigo).isEqualTo(ComandoEjecutar.CODIGO_ERROR);
        assertThat(errores.toString()).contains("No existe el archivo").contains("no-existe.jar");
    }

    @Test
    void laCliTraeElJarDelAgente() throws Exception {
        Path jar = UbicadorAgente.ubicar(null);

        try (JarFile agente = new JarFile(jar.toFile())) {
            assertThat(agente.getManifest().getMainAttributes().getValue("Premain-Class"))
                    .endsWith(".agente.AgenteMain");
        }
    }

    @Test
    void laAyudaMuestraElComando() {
        assertThat(ejecutar()).isZero();
        assertThat(salida.toString()).contains("ejecutar");
    }

    @Test
    void laAyudaDeEjecutarDescribeLaOpcionFormato() {
        String ayuda =
                ComandoOpsec.linea()
                        .getSubcommands()
                        .get("ejecutar")
                        .getUsageMessage(CommandLine.Help.Ansi.OFF);

        assertThat(ayuda)
                .contains("-f, --formato=<formato>[,<formato>...]")
                .contains("Formatos del informe")
                .contains("html,json");
    }

    @Test
    void laAyudaDeEjecutarDescribeLaOpcionSinProgreso() {
        String ayuda =
                ComandoOpsec.linea()
                        .getSubcommands()
                        .get("ejecutar")
                        .getUsageMessage(CommandLine.Help.Ansi.OFF);

        assertThat(ayuda).contains("--sin-progreso").contains("salida de error");
    }

    @Test
    void porDefectoElAvanceSeMuestraEnLaSalidaDeError() {
        ComandoEjecutar comando = analizar("ejecutar", "proyecto.yaml");
        StringWriter destino = new StringWriter();

        ObservadorProgreso observador = comando.observadorProgreso(new PrintWriter(destino));
        observador.actualizar(
                new ProgresoEjecucion(
                        ProgresoEjecucion.Tipo.SUITE_INICIO, "login", 1, null, 0, 0, false, null));

        assertThat(observador).isInstanceOf(ProgresoConsola.class);
        assertThat(destino.toString()).contains("Ejecutando la suite login (1 caso)");
    }

    @Test
    void conSinProgresoNoSeMuestraElAvance() {
        ComandoEjecutar comando = analizar("ejecutar", "proyecto.yaml", "--sin-progreso");

        assertThat(comando.observadorProgreso(new PrintWriter(new StringWriter())))
                .isSameAs(ObservadorProgreso.VACIO);
    }

    /** Analiza los argumentos sin ejecutar el comando y devuelve el subcomando ya configurado. */
    private static ComandoEjecutar analizar(String... argumentos) {
        CommandLine.ParseResult resultado = ComandoOpsec.linea().parseArgs(argumentos);
        return (ComandoEjecutar) resultado.subcommand().commandSpec().userObject();
    }

    @Test
    void unFormatoDesconocidoTerminaConCodigoDeArgumentoInvalido() {
        int codigo = ejecutar("ejecutar", carpeta.resolve("proyecto.yaml").toString(), "-f", "pdf");

        assertThat(codigo).isEqualTo(2);
        assertThat(errores.toString())
                .contains("Formato desconocido: pdf")
                .contains("los disponibles son")
                .contains("json");
    }

    @Test
    void unFormatoDesconocidoEntreVariosSeRechazaAntesDeCargarElProyecto() {
        int codigo =
                ejecutar(
                        "ejecutar",
                        carpeta.resolve("no-existe.yaml").toString(),
                        "--formato",
                        "json,pdf");

        assertThat(codigo).isEqualTo(2);
        assertThat(errores.toString())
                .contains("Formato desconocido: pdf")
                .doesNotContain("No existe el archivo");
    }

    @Test
    void losFormatosValidosPasanLaValidacionEnMayusculasYRepetidos() throws Exception {
        Path proyecto = escribir("proyecto.yaml", "app: {jar: app.jar}\n");

        int codigo = ejecutar("ejecutar", proyecto.toString(), "-f", "JSON,json", "-f", "json");

        assertThat(codigo).isEqualTo(ComandoEjecutar.CODIGO_ERROR);
        assertThat(errores.toString())
                .contains("No hay suites que ejecutar")
                .doesNotContain("Formato");
    }

    @Test
    void sinFormatoSeUsaJson() {
        assertThat(ComandoEjecutar.resolverFormatos(List.of(), Set.of("json", "html")))
                .containsExactly("json");
    }

    @Test
    void losFormatosSeNormalizanSinRepetirYEnElOrdenPedido() {
        assertThat(
                        ComandoEjecutar.resolverFormatos(
                                List.of("HTML", " json ", "html", "Json"), Set.of("json", "html")))
                .containsExactly("html", "json");
    }

    @Test
    void unFormatoVacioSeRechaza() {
        assertThatThrownBy(() ->
                        ComandoEjecutar.resolverFormatos(List.of("json", " "), Set.of("json")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("vacío");
    }

    @Test
    void elMensajeDeFormatoDesconocidoListaLosDisponibles() {
        assertThatThrownBy(() ->
                        ComandoEjecutar.resolverFormatos(
                                List.of("Xml"), new TreeSet<>(Set.of("json", "html"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Formato desconocido: Xml; los disponibles son html, json");
    }

    @Test
    void sinReporteroDeJsonElFormatoPorDefectoTambienSeRechaza() {
        assertThatThrownBy(() -> ComandoEjecutar.resolverFormatos(List.of(), Set.of("html")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Formato desconocido: json");
    }

    private Path escribir(String nombre, String contenido) throws Exception {
        return Files.writeString(carpeta.resolve(nombre), contenido, StandardCharsets.UTF_8);
    }

    private int ejecutar(String... argumentos) {
        CommandLine linea = ComandoOpsec.linea();
        linea.setColorScheme(CommandLine.Help.defaultColorScheme(CommandLine.Help.Ansi.OFF));
        linea.setOut(new PrintWriter(salida, true));
        linea.setErr(new PrintWriter(errores, true));
        return linea.execute(argumentos);
    }

    @Test
    void losHallazgosDeSuiteCuentanComoIncumplimiento() {
        assertThat(ComandoEjecutar.codigoSalida(0, 0, 0)).isZero();
        assertThat(ComandoEjecutar.codigoSalida(0, 0, 1))
                .isEqualTo(ComandoEjecutar.CODIGO_NO_CUMPLE);
        assertThat(ComandoEjecutar.codigoSalida(0, 2, 1))
                .isEqualTo(ComandoEjecutar.CODIGO_NO_CUMPLE);
        assertThat(ComandoEjecutar.codigoSalida(1, 0, 0))
                .isEqualTo(ComandoEjecutar.CODIGO_NO_CUMPLE);
        assertThat(ComandoEjecutar.codigoSalida(0, 1, 0))
                .isEqualTo(ComandoEjecutar.CODIGO_NO_CONCLUYENTE);
    }
}
