package io.github.physanto.opsecengine.junit;

import io.github.physanto.opsecengine.dominio.caso.Caso;
import io.github.physanto.opsecengine.dominio.caso.ConfigEjecucion;
import io.github.physanto.opsecengine.dominio.caso.Suite;
import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoSuite;
import io.github.physanto.opsecengine.nucleo.ejecucion.EjecucionService;
import io.github.physanto.opsecengine.nucleo.evaluacion.EvaluacionService;
import io.github.physanto.opsecengine.nucleo.sesion.SesionService;
import java.util.List;
import java.util.Objects;

/**
 * Punto de entrada de una prueba {@link PruebaSwing}: construye casos con {@link #caso(String)} y
 * los ejecuta contra la aplicación del proyecto.
 *
 * <p>Cada caso corre en una sesión nueva de la aplicación, con el agente, y su traza se evalúa con
 * los oráculos descubiertos por {@code ServiceLoader}. Lo crea y lo cierra {@link ExtensionSwing}.
 * Es seguro entre hilos: los casos de distintas pruebas pueden ejecutarse en paralelo.
 */
public final class MotorSwing implements AutoCloseable {

    private final Proyecto proyecto;
    private final SesionService sesiones;
    private final EjecucionService ejecucion;
    private final ConfigEjecucion config;

    /**
     * Crea el motor.
     *
     * @param proyecto proyecto de la aplicación probada
     * @param sesiones servicio que lanza la aplicación con el agente; el motor lo cierra
     * @param evaluacion servicio que aplica los oráculos
     * @param config configuración con la que se ejecuta cada caso
     * @throws NullPointerException si algún parámetro es null
     */
    MotorSwing(
            Proyecto proyecto,
            SesionService sesiones,
            EvaluacionService evaluacion,
            ConfigEjecucion config) {
        this.proyecto = Objects.requireNonNull(proyecto, "El proyecto es null");
        this.sesiones = Objects.requireNonNull(sesiones, "Las sesiones son null");
        this.config = Objects.requireNonNull(config, "La configuración es null");
        this.ejecucion =
                new EjecucionService(
                        proyecto,
                        sesiones,
                        Objects.requireNonNull(evaluacion, "La evaluación es null"));
    }

    /**
     * Devuelve el proyecto cargado de {@link PruebaSwing#proyecto()}.
     *
     * @return proyecto de la aplicación probada
     */
    public Proyecto proyecto() {
        return proyecto;
    }

    /**
     * Empieza un caso nuevo con una API fluida.
     *
     * @param id id del caso; aparece en la traza y en los mensajes de error
     * @return constructor del caso, sin pasos
     * @throws IllegalArgumentException si {@code id} es null o está en blanco
     */
    public CasoSwing caso(String id) {
        return new CasoSwing(this, id);
    }

    /**
     * Ejecuta un caso ya construido y evalúa su traza.
     *
     * @param caso caso que se ejecuta; si tiene rol, antes se inicia sesión con los pasos de login
     *     del proyecto
     * @return resultado con el veredicto y la traza
     * @throws NullPointerException si {@code caso} es null
     */
    public ResultadoPrueba ejecutar(Caso caso) {
        Objects.requireNonNull(caso, "El caso es null");
        Suite suite = new Suite("junit-" + caso.id(), "1", null, config, List.of(caso), null, null);
        ResultadoSuite resultado = ejecucion.ejecutar(suite);
        return new ResultadoPrueba(resultado.casos().get(0));
    }

    /** Cierra las sesiones que hayan quedado abiertas. */
    @Override
    public void close() {
        sesiones.close();
    }
}
