package io.github.physanto.opsecengine.dominio.caso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.physanto.opsecengine.dominio.resultado.EstadoVeredicto;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CasoTest {

    private static Paso pulsar(int orden, String texto) {
        return new Paso(orden, Accion.PULSAR, Localizador.porTexto(texto), null, null, null);
    }

    @Test
    void lasColeccionesNullQuedanVacias() {
        Caso caso = new Caso("SEC-001", null, null, null, null, null, null);

        assertThat(caso.pasos()).isEmpty();
        assertThat(caso.ataques()).isEmpty();
        assertThat(caso.oraculos()).isEmpty();
        assertThat(caso.extensiones()).isEmpty();
    }

    @Test
    void siInalcanzablePorDefectoNoConcluyeYNoAdmiteNoCumple() {
        assertThat(new Caso("F2", null, null, null, null, null, null).siInalcanzable())
                .isEqualTo(EstadoVeredicto.NO_CONCLUYENTE);
        Caso bloqueo =
                new Caso(
                        "F2",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        EstadoVeredicto.CUMPLE);
        assertThat(bloqueo.siInalcanzable()).isEqualTo(EstadoVeredicto.CUMPLE);
        assertThatThrownBy(() ->
                        new Caso(
                                "F2",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                EstadoVeredicto.NO_CUMPLE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("siInalcanzable");
    }

    @Test
    void rolNullSignificaSinSesion() {
        assertThat(new Caso("N3", null, null, null, null, null, null).sinSesion()).isTrue();
        assertThat(new Caso("A1", null, "admin", null, null, null, null).sinSesion()).isFalse();
    }

    @Test
    void validaIdYRol() {
        assertThatThrownBy(() -> new Caso(null, null, null, null, null, null, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("id");
        assertThatThrownBy(() -> new Caso(" ", null, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Caso("A1", null, "", null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void esInmutable() {
        List<Paso> pasos = new ArrayList<>(List.of(pulsar(1, "Avanzar")));
        List<String> ataques = new ArrayList<>(List.of("sqli-basico"));
        Caso caso = new Caso("SEC-001", "Login", null, pasos, ataques, List.of(), null);

        pasos.add(pulsar(2, "Nube"));
        ataques.clear();

        assertThat(caso.pasos()).hasSize(1);
        assertThat(caso.ataques()).containsExactly("sqli-basico");
        assertThatThrownBy(() -> caso.pasos().add(pulsar(3, "Salir")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rechazaElementosNull() {
        List<String> oraculos = new ArrayList<>();
        oraculos.add(null);

        assertThatThrownBy(() -> new Caso("C1", null, null, null, null, oraculos, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void elConstructorDeLaV1DejaSinCanarioNiPoliticas() {
        Caso caso = new Caso("C1", null, null, null, null, null, null);

        assertThat(caso.canario()).isNull();
        assertThat(caso.validacion()).isNull();
        assertThat(caso.autenticacion()).isNull();
    }

    @Test
    void validaElCanario() {
        assertThat(caso("K7Q2").canario()).isEqualTo("K7Q2");

        assertThatThrownBy(() -> caso("K7Q"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("canario");
        assertThatThrownBy(() -> caso("{canario}")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> caso("K7 Q2")).isInstanceOf(IllegalArgumentException.class);
    }

    private static Caso caso(String canario) {
        return new Caso("C13", null, null, null, null, null, canario, null, null, null);
    }

    @Test
    void losFallosSonOpcionalesInmutablesYNoAdmitenTextoEnBlanco() {
        Caso sin = new Caso("A", null, null, null, null, null, null);
        List<String> origen =
                new ArrayList<>(List.of("SQL_CONEXION:java.sql.SQLException:sin red"));
        Caso con = new Caso("B", null, null, null, null, null, null, null, null, null, origen);
        origen.clear();

        assertThat(sin.fallos()).isEmpty();
        assertThat(con.fallos()).containsExactly("SQL_CONEXION:java.sql.SQLException:sin red");
        assertThatThrownBy(() ->
                        new Caso(
                                "C",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                List.of(" ")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
