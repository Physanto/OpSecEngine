package io.github.physanto.opsecengine.junit;

import io.github.physanto.opsecengine.dominio.caso.ModoAccion;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Marca una clase de pruebas que ejecuta casos del motor contra una aplicación Swing.
 *
 * <p>Antes de las pruebas de la clase se carga el proyecto indicado; cada método de prueba puede
 * recibir un {@link MotorSwing} como parámetro. Sin pantalla (entorno headless) todas las pruebas
 * de la clase se omiten.
 *
 * <pre>{@code
 * @PruebaSwing(proyecto = "pruebas/proyecto.yaml")
 * class InicioSesionTest {
 *     @Test
 *     void elAdministradorEntra(MotorSwing motor) {
 *         motor.caso("LOGIN-ADMIN")
 *                 .pulsar("Avanzar")
 *                 .llenar("Usuario", "Admin")
 *                 .llenar("Contraseña", "Admin#2026")
 *                 .pulsar("Iniciar Sesion")
 *                 .ejecutar()
 *                 .debeCumplir();
 *     }
 * }
 * }</pre>
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@ExtendWith(ExtensionSwing.class)
public @interface PruebaSwing {

    /**
     * Archivo {@code proyecto.yaml} de la aplicación probada, relativo a la carpeta de trabajo de
     * las pruebas (con Maven, la carpeta del módulo).
     *
     * @return ruta del proyecto
     */
    String proyecto();

    /**
     * Jar del agente. Vacío para usar la propiedad del sistema {@value
     * ExtensionSwing#PROPIEDAD_AGENTE} o, si tampoco está, el agente que trae esta extensión.
     *
     * @return ruta del jar del agente o texto vacío
     */
    String agente() default "";

    /**
     * Carpeta donde quedan la salida de la aplicación y las capturas, relativa a la carpeta de
     * trabajo. Dentro se crea una subcarpeta por clase de prueba.
     *
     * @return ruta de la carpeta de resultados
     */
    String resultados() default "target/opsec";

    /**
     * Modo de las acciones de los pasos.
     *
     * @return modo de acción; por defecto eventos sintéticos
     */
    ModoAccion modo() default ModoAccion.EVENTOS;

    /**
     * Espera máxima por paso, en milisegundos. El primer paso incluye el arranque de la aplicación.
     *
     * @return milisegundos; debe ser positivo
     */
    long esperaPasoMs() default 10_000;

    /**
     * Si es true, la aplicación corre en modo oculto: no toma el foco del escritorio.
     *
     * @return true para el modo oculto
     */
    boolean oculto() default false;
}
