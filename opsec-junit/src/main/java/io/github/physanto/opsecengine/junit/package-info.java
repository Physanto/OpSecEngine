/**
 * Extensión de JUnit para escribir casos del motor como pruebas JUnit.
 *
 * <p>Una clase anotada con {@link io.github.physanto.opsecengine.junit.PruebaSwing} recibe un
 * {@link io.github.physanto.opsecengine.junit.MotorSwing} en sus métodos de prueba. Con él se
 * construye un caso paso a paso ({@link io.github.physanto.opsecengine.junit.CasoSwing}), se
 * ejecuta contra la aplicación real con el agente y se comprueba su veredicto ({@link
 * io.github.physanto.opsecengine.junit.ResultadoPrueba}). Es una presentación: solo usa los
 * servicios del núcleo.
 */
package io.github.physanto.opsecengine.junit;
