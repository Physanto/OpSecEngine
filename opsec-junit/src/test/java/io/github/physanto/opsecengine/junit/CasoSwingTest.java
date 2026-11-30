package io.github.physanto.opsecengine.junit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.physanto.opsecengine.dominio.caso.Accion;
import io.github.physanto.opsecengine.dominio.caso.Caso;
import io.github.physanto.opsecengine.dominio.caso.Criterio;
import io.github.physanto.opsecengine.dominio.caso.EstrategiaLocalizacion;
import io.github.physanto.opsecengine.dominio.caso.Localizador;
import io.github.physanto.opsecengine.dominio.caso.Paso;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class CasoSwingTest {

    @Test
    void construyeLosPasosComoElFormatoDeSuites() {
        Caso caso =
                new CasoSwing(null, "C1")
                        .descripcion("Inicio de sesión")
                        .comoRol("admin")
                        .pulsar("Avanzar")
                        .llenar("Usuario", "Admin' -- {canario}")
                        .seleccionar("Rol", "Cliente")
                        .marcar("Recordar")
                        .esperar("Menú")
                        .esperar(Duration.ofMillis(250))
                        .capturar()
                        .paso(Accion.PULSAR, Localizador.porTexto("Salir"), null)
                        .oraculos("SQLI-CANARIO", "TRAZA-EN-DIALOGO")
                        .canario("OPSEC1234")
                        .fallos("SQL_CONEXION:java.sql.SQLException:sin red")
                        .construir();

        assertThat(caso.id()).isEqualTo("C1");
        assertThat(caso.descripcion()).isEqualTo("Inicio de sesión");
        assertThat(caso.rol()).isEqualTo("admin");
        assertThat(caso.oraculos()).containsExactly("SQLI-CANARIO", "TRAZA-EN-DIALOGO");
        assertThat(caso.canario()).isEqualTo("OPSEC1234");
        assertThat(caso.fallos()).containsExactly("SQL_CONEXION:java.sql.SQLException:sin red");
        assertThat(caso.pasos()).extracting(Paso::orden).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        assertThat(caso.pasos())
                .extracting(Paso::accion)
                .containsExactly(
                        Accion.PULSAR,
                        Accion.LLENAR,
                        Accion.SELECCIONAR,
                        Accion.MARCAR,
                        Accion.ESPERAR,
                        Accion.ESPERAR,
                        Accion.CAPTURAR,
                        Accion.PULSAR);
        assertThat(caso.pasos().get(1).objetivo())
                .isEqualTo(
                        new Localizador(
                                List.of(
                                        new Criterio(EstrategiaLocalizacion.ETIQUETA, "Usuario"),
                                        new Criterio(EstrategiaLocalizacion.TEXTO, "Usuario"))));
        assertThat(caso.pasos().get(1).valor()).isEqualTo("Admin' -- {canario}");
        assertThat(caso.pasos().get(5).objetivo()).isNull();
        assertThat(caso.pasos().get(5).valor()).isEqualTo("250");
        assertThat(caso.pasos().get(6).objetivo()).isNull();
    }

    @Test
    void rechazaCasosSinIdSinPasosOSinMotor() {
        assertThatThrownBy(() -> new CasoSwing(null, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CasoSwing(null, "C1").construir())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no tiene pasos");
        assertThatThrownBy(() -> new CasoSwing(null, "C1").pulsar("Avanzar").ejecutar())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("motor");
        assertThatThrownBy(() -> new CasoSwing(null, "C1").esperar(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
