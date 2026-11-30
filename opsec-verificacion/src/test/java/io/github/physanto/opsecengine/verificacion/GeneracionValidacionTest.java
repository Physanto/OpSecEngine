package io.github.physanto.opsecengine.verificacion;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.physanto.opsecengine.ataques.CargadorPayloads;
import io.github.physanto.opsecengine.ataques.Payload;
import io.github.physanto.opsecengine.ataques.TipoCampo;
import io.github.physanto.opsecengine.dominio.caso.Caso;
import io.github.physanto.opsecengine.dominio.caso.Enfoque;
import io.github.physanto.opsecengine.dominio.caso.Paso;
import io.github.physanto.opsecengine.dominio.caso.Suite;
import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.nucleo.extensiones.RegistroExtensiones;
import io.github.physanto.opsecengine.nucleo.generacion.GeneracionService;
import io.github.physanto.opsecengine.nucleo.proyecto.ProyectoService;
import io.github.physanto.opsecengine.oraculos.GeneradorValidacion;
import io.github.physanto.opsecengine.soporte.DatosEjemplo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Aceptación de la generación de casos (#26): con la biblioteca de payloads real, el mapa de la app
 * de práctica y el flujo conocido de su inicio de sesión, {@link GeneracionService} produce los
 * casos de validación con el generador real, descubierto por {@code ServiceLoader}.
 *
 * <p>Cómo se une todo está en {@link RecetaValidacion}; {@link GeneracionValidacionIT} ejecuta los
 * casos generados contra la app real.
 */
class GeneracionValidacionTest {

    private static final int PASO_USUARIO = RecetaValidacion.PASO_USUARIO;
    private static final int PASO_CONTRASENA = RecetaValidacion.PASO_CONTRASENA;

    @Test
    void generaCasosDeValidacionParaElInicioDeSesionDeLaAppDePractica(@TempDir Path carpeta)
            throws Exception {
        List<Payload> biblioteca = new CargadorPayloads().cargarIncluidos();
        Proyecto proyecto = proyectoConAdaptador(biblioteca);

        Suite suite =
                new GeneracionService(RegistroExtensiones.descubrir(), new ProyectoService())
                        .generar(
                                proyecto,
                                DatosEjemplo.mapaClientes(),
                                Set.of(Enfoque.VALIDACION),
                                List.of());

        long esperados =
                biblioteca.stream().filter(p -> p.sirvePara(TipoCampo.TEXTO)).count()
                        + biblioteca.stream()
                                .filter(p -> p.sirvePara(TipoCampo.CONTRASENA))
                                .count();
        assertThat(suite.enfoques()).containsExactly(Enfoque.VALIDACION);
        assertThat(suite.casos()).hasSize((int) esperados).isNotEmpty();
        assertThat(suite.casos().stream().map(Caso::id).collect(Collectors.toSet()))
                .as("ids únicos")
                .hasSize(suite.casos().size())
                .allMatch(id -> id.startsWith("VAL-"));
        assertThat(biblioteca.stream().filter(Payload::usaCanario).count()).isPositive();
        Set<Integer> camposVariados = new HashSet<>();
        for (Caso caso : suite.casos()) {
            assertThat(caso.pasos()).hasSize(5);
            int variado = camposDistintosDeLaBase(caso);
            camposVariados.add(variado);
            if (caso.canario() != null) {
                assertThat(caso.pasos().get(variado - 1).valor()).contains(caso.canario());
            }
        }
        assertThat(camposVariados).containsExactlyInAnyOrder(PASO_USUARIO, PASO_CONTRASENA);
        assertThat(suite.casos().stream().flatMap(c -> c.oraculos().stream()))
                .as("los payloads aportan sus oráculos")
                .contains("SQLI-CANARIO");

        Path archivo = carpeta.resolve("validacion.yaml");
        Suite guardada =
                new GeneracionService(RegistroExtensiones.descubrir(), new ProyectoService())
                        .guardar(suite, proyecto, archivo);
        assertThat(Files.readString(archivo)).contains("llenar", "VAL-");
        assertThat(guardada.casos()).hasSameSizeAs(suite.casos());
    }

    @Test
    void sinAdaptadorElGeneradorRealNoProduceCasos() throws Exception {
        Proyecto sinAdaptador = proyecto(Map.of());

        Suite suite =
                new GeneracionService(RegistroExtensiones.descubrir(), new ProyectoService())
                        .generar(
                                sinAdaptador,
                                DatosEjemplo.mapaClientes(),
                                Set.of(Enfoque.VALIDACION),
                                List.of());

        assertThat(suite.casos()).isEmpty();
        assertThat(GeneradorValidacion.EXTENSION).isEqualTo("validacion");
    }

    private static Proyecto proyectoConAdaptador(List<Payload> biblioteca) {
        return RecetaValidacion.conAdaptador(proyecto(Map.of()), biblioteca);
    }

    private static Proyecto proyecto(Map<String, Object> extensiones) {
        return new Proyecto(
                "clientes",
                Path.of("app.jar"),
                "app.Portada",
                null,
                null,
                null,
                null,
                null,
                null,
                extensiones);
    }

    /** Orden del único paso que el caso cambió respecto al flujo base. */
    private static int camposDistintosDeLaBase(Caso caso) {
        Caso base = RecetaValidacion.baseDeLogin();
        int distinto = 0;
        for (int i = 0; i < base.pasos().size(); i++) {
            Paso original = base.pasos().get(i);
            Paso generado = caso.pasos().get(i);
            assertThat(generado.accion()).isEqualTo(original.accion());
            assertThat(generado.objetivo()).isEqualTo(original.objetivo());
            if (!java.util.Objects.equals(original.valor(), generado.valor())) {
                assertThat(distinto).as("solo cambia un campo por caso").isZero();
                distinto = original.orden();
            }
        }
        assertThat(distinto).isPositive();
        return distinto;
    }
}
