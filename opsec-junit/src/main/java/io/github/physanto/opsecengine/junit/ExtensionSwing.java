package io.github.physanto.opsecengine.junit;

import io.github.physanto.opsecengine.dominio.caso.ConfigEjecucion;
import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.nucleo.evaluacion.EvaluacionService;
import io.github.physanto.opsecengine.nucleo.extensiones.RegistroExtensiones;
import io.github.physanto.opsecengine.nucleo.proyecto.ProyectoService;
import io.github.physanto.opsecengine.nucleo.sesion.LanzadorProceso;
import io.github.physanto.opsecengine.nucleo.sesion.SesionService;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;

/**
 * Extensión de JUnit que registra {@link PruebaSwing}: carga el proyecto una vez por clase y
 * entrega un {@link MotorSwing} a los métodos de prueba que lo piden como parámetro.
 *
 * <p>El motor se guarda en el almacén de la clase y JUnit lo cierra al terminarla. Sin pantalla las
 * pruebas de la clase se omiten con una suposición fallida. No tiene estado propio; JUnit puede
 * usar la misma instancia desde varios hilos.
 */
public final class ExtensionSwing implements BeforeAllCallback, ParameterResolver {

    /** Propiedad del sistema con la ruta del jar del agente, si la anotación no la indica. */
    public static final String PROPIEDAD_AGENTE = "opsec.agente.jar";

    private static final ExtensionContext.Namespace ESPACIO =
            ExtensionContext.Namespace.create(ExtensionSwing.class);
    private static final String CLAVE_MOTOR = "motor";
    private static final Duration ESPERA_SALUDO = Duration.ofSeconds(30);

    /** Crea la extensión; JUnit la instancia a partir de {@link PruebaSwing}. */
    public ExtensionSwing() {}

    /**
     * Omite la clase sin pantalla y, si hay pantalla, crea el motor de la clase.
     *
     * @param contexto contexto de la clase de prueba
     * @throws ExtensionConfigurationException si la clase no tiene {@link PruebaSwing} o si el
     *     proyecto o el agente no se pueden cargar
     */
    @Override
    public void beforeAll(ExtensionContext contexto) {
        Assumptions.assumeFalse(
                GraphicsEnvironment.isHeadless(), "Las pruebas de @PruebaSwing necesitan pantalla");
        contexto.getStore(ESPACIO).computeIfAbsent(CLAVE_MOTOR, k -> crearMotor(contexto));
    }

    /**
     * Indica si el parámetro es un {@link MotorSwing}.
     *
     * @param parametro parámetro del método de prueba
     * @param contexto contexto de la prueba
     * @return true si su tipo es {@link MotorSwing}
     */
    @Override
    public boolean supportsParameter(ParameterContext parametro, ExtensionContext contexto) {
        return parametro.getParameter().getType() == MotorSwing.class;
    }

    /**
     * Devuelve el motor de la clase de prueba.
     *
     * @param parametro parámetro del método de prueba
     * @param contexto contexto de la prueba
     * @return motor creado en {@link #beforeAll(ExtensionContext)}
     */
    @Override
    public Object resolveParameter(ParameterContext parametro, ExtensionContext contexto) {
        return contexto.getStore(ESPACIO)
                .computeIfAbsent(CLAVE_MOTOR, k -> crearMotor(contexto), MotorSwing.class);
    }

    private static MotorSwing crearMotor(ExtensionContext contexto) {
        Class<?> clase = contexto.getRequiredTestClass();
        PruebaSwing anotacion =
                AnnotationSupport.findAnnotation(clase, PruebaSwing.class)
                        .orElseThrow(() ->
                                new ExtensionConfigurationException(
                                        clase.getName() + " no tiene @PruebaSwing"));
        if (anotacion.esperaPasoMs() <= 0) {
            throw new ExtensionConfigurationException(
                    "@PruebaSwing(esperaPasoMs) debe ser positiva en " + clase.getName());
        }
        try {
            Proyecto proyecto = new ProyectoService().cargarProyecto(Path.of(anotacion.proyecto()));
            Path agente = UbicadorAgente.ubicar(agenteIndicado(anotacion));
            Path resultados =
                    Files.createDirectories(
                            Path.of(anotacion.resultados())
                                    .toAbsolutePath()
                                    .resolve(clase.getSimpleName()));
            ConfigEjecucion config =
                    new ConfigEjecucion(
                            anotacion.modo(),
                            anotacion.oculto(),
                            Duration.ofMillis(anotacion.esperaPasoMs()),
                            0,
                            0,
                            1);
            SesionService sesiones =
                    new SesionService(
                            new LanzadorProceso(agente, resultados), ESPERA_SALUDO, ESPERA_SALUDO);
            return new MotorSwing(
                    proyecto,
                    sesiones,
                    new EvaluacionService(RegistroExtensiones.descubrir()),
                    config);
        } catch (Exception e) {
            throw new ExtensionConfigurationException(
                    "No se pudo preparar @PruebaSwing de "
                            + clase.getName()
                            + ": "
                            + e.getMessage(),
                    e);
        }
    }

    private static Path agenteIndicado(PruebaSwing anotacion) {
        if (!anotacion.agente().isBlank()) {
            return Path.of(anotacion.agente());
        }
        String propiedad = System.getProperty(PROPIEDAD_AGENTE);
        return propiedad == null || propiedad.isBlank() ? null : Path.of(propiedad);
    }
}
