package io.github.physanto.opsecengine.junit;

import org.junit.jupiter.api.Test;

/**
 * Ejemplo de {@link PruebaSwing} con la app de práctica vulnerable de {@code demo/sec-001}: las
 * pruebas afirman que el motor detecta sus fallos sembrados. Se omite sin pantalla.
 */
@PruebaSwing(proyecto = "../demo/sec-001/proyecto.yaml")
class InicioSesionVulnerableIT {

    @Test
    void laContrasenaDelAdministradorQuedaEnLaConsola(MotorSwing motor) {
        motor.caso("JUNIT-F6")
                .descripcion("Inicio de sesión válido del administrador")
                .pulsar("Avanzar")
                .pulsar("Nube")
                .llenar("Usuario", "Admin")
                .llenar("Contraseña", "Admin#2026")
                .pulsar("Iniciar Sesion")
                .ejecutar()
                .debeIncumplir("CONTRASENA-EN-CONSOLA");
    }

    @Test
    void elUsuarioLlegaConcatenadoALaSentenciaSql(MotorSwing motor) {
        motor.caso("JUNIT-F4")
                .descripcion("Inyección SQL con canario en el usuario")
                .pulsar("Avanzar")
                .pulsar("Nube")
                .llenar("Usuario", "Admin' -- {canario}")
                .llenar("Contraseña", "Prueba#2026")
                .pulsar("Iniciar Sesion")
                .oraculos("SQLI-CANARIO")
                .ejecutar()
                .debeIncumplir("SQLI-CANARIO");
    }
}
