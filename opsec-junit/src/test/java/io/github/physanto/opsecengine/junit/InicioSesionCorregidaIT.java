package io.github.physanto.opsecengine.junit;

import org.junit.jupiter.api.Test;

/**
 * Los mismos casos de {@link InicioSesionVulnerableIT} contra la app de práctica corregida: ahí
 * cumplen. Se omite sin pantalla.
 */
@PruebaSwing(proyecto = "../demo/sec-001/proyecto-corregido.yaml")
class InicioSesionCorregidaIT {

    @Test
    void laContrasenaNoQuedaEnLaConsola(MotorSwing motor) {
        motor.caso("JUNIT-F6")
                .pulsar("Avanzar")
                .pulsar("Nube")
                .llenar("Usuario", "Admin")
                .llenar("Contraseña", "Admin#2026")
                .pulsar("Iniciar Sesion")
                .ejecutar()
                .debeCumplir();
    }

    @Test
    void elUsuarioViajaComoParametro(MotorSwing motor) {
        motor.caso("JUNIT-F4")
                .pulsar("Avanzar")
                .pulsar("Nube")
                .llenar("Usuario", "Admin' -- {canario}")
                .llenar("Contraseña", "Prueba#2026")
                .pulsar("Iniciar Sesion")
                .oraculos("SQLI-CANARIO")
                .ejecutar()
                .debeCumplir();
    }
}
