package io.github.physanto.opsecengine.junit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.physanto.opsecengine.dominio.resultado.Confianza;
import io.github.physanto.opsecengine.dominio.resultado.EstadoVeredicto;
import io.github.physanto.opsecengine.dominio.resultado.Hallazgo;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoCaso;
import io.github.physanto.opsecengine.dominio.resultado.Veredicto;
import io.github.physanto.opsecengine.dominio.traza.Traza;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultadoPruebaTest {

    private static final Hallazgo SQLI =
            new Hallazgo(
                    "SQLI-CANARIO",
                    "CWE-89",
                    Confianza.PROBABLE,
                    "Canario de entrada en SQL concatenado",
                    "explicación",
                    List.of(3L));

    @Test
    void unCasoQueCumplePasaDebeCumplirYFallaDebeIncumplir() {
        ResultadoPrueba resultado =
                resultado(new Veredicto(EstadoVeredicto.CUMPLE, List.of(), null));

        assertThat(resultado.debeCumplir()).isSameAs(resultado);
        assertThat(resultado.oraculos()).isEmpty();
        assertThatThrownBy(resultado::debeIncumplir)
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("C1 no cumpliera")
                .hasMessageContaining("CUMPLE");
    }

    @Test
    void unCasoQueNoCumpleExplicaSusHallazgos() {
        ResultadoPrueba resultado =
                resultado(new Veredicto(EstadoVeredicto.NO_CUMPLE, List.of(SQLI), null));

        assertThat(resultado.debeIncumplir("SQLI-CANARIO")).isSameAs(resultado);
        assertThat(resultado.oraculos()).containsExactly("SQLI-CANARIO");
        assertThatThrownBy(resultado::debeCumplir)
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("SQLI-CANARIO (CWE-89): Canario de entrada en SQL");
        assertThatThrownBy(() -> resultado.debeIncumplir("TRAZA-EN-DIALOGO"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("por [TRAZA-EN-DIALOGO]");
    }

    @Test
    void unCasoNoConcluyenteMuestraSuMotivo() {
        ResultadoPrueba resultado =
                resultado(
                        new Veredicto(
                                EstadoVeredicto.NO_CONCLUYENTE, List.of(), "paso 1 sin respuesta"));

        assertThatThrownBy(resultado::debeCumplir).hasMessageContaining("paso 1 sin respuesta");
        assertThatThrownBy(resultado::debeIncumplir).hasMessageContaining("NO_CONCLUYENTE");
    }

    private static ResultadoPrueba resultado(Veredicto veredicto) {
        return new ResultadoPrueba(
                new ResultadoCaso(
                        "C1", veredicto, new Traza("C1", List.of()), Duration.ZERO, 1, false));
    }
}
