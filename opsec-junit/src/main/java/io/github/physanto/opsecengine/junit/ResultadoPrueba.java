package io.github.physanto.opsecengine.junit;

import io.github.physanto.opsecengine.dominio.resultado.EstadoVeredicto;
import io.github.physanto.opsecengine.dominio.resultado.Hallazgo;
import io.github.physanto.opsecengine.dominio.resultado.ResultadoCaso;
import io.github.physanto.opsecengine.dominio.traza.Traza;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Resultado de un caso ejecutado desde JUnit, con aserciones que explican el veredicto.
 *
 * <p>Las aserciones lanzan {@link AssertionError}, que JUnit informa como prueba fallida; el
 * mensaje incluye el motivo y los hallazgos. Inmutable; seguro entre hilos.
 *
 * @param resultado resultado del caso según el núcleo
 */
public record ResultadoPrueba(ResultadoCaso resultado) {

    /**
     * Crea el resultado.
     *
     * @throws NullPointerException si {@code resultado} es null
     */
    public ResultadoPrueba {
        Objects.requireNonNull(resultado, "El resultado es null");
    }

    /**
     * Devuelve el estado del veredicto.
     *
     * @return {@code CUMPLE}, {@code NO_CUMPLE} o {@code NO_CONCLUYENTE}
     */
    public EstadoVeredicto estado() {
        return resultado.veredicto().estado();
    }

    /**
     * Devuelve los hallazgos de los oráculos.
     *
     * @return lista inmutable; vacía si el caso cumple
     */
    public List<Hallazgo> hallazgos() {
        return resultado.veredicto().hallazgos();
    }

    /**
     * Devuelve los ids de los oráculos que produjeron hallazgos, sin repetir.
     *
     * @return conjunto inmutable de ids
     */
    public Set<String> oraculos() {
        return hallazgos().stream()
                .map(Hallazgo::oraculoId)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Devuelve la traza del caso.
     *
     * @return traza con los eventos en orden
     */
    public Traza traza() {
        return resultado.traza();
    }

    /**
     * Comprueba que el caso cumple.
     *
     * @return este resultado, para encadenar
     * @throws AssertionError si el veredicto no es {@code CUMPLE}
     */
    public ResultadoPrueba debeCumplir() {
        if (estado() != EstadoVeredicto.CUMPLE) {
            throw new AssertionError(
                    "Se esperaba que el caso " + resultado.casoId() + " cumpliera" + detalle());
        }
        return this;
    }

    /**
     * Comprueba que el caso no cumple y que los oráculos indicados lo detectaron.
     *
     * @param ids oráculos que deben tener al menos un hallazgo; puede ir vacío
     * @return este resultado, para encadenar
     * @throws AssertionError si el veredicto no es {@code NO_CUMPLE} o falta algún oráculo
     */
    public ResultadoPrueba debeIncumplir(String... ids) {
        Set<String> faltantes =
                Arrays.stream(ids)
                        .filter(id -> !oraculos().contains(id))
                        .collect(Collectors.toCollection(TreeSet::new));
        if (estado() != EstadoVeredicto.NO_CUMPLE || !faltantes.isEmpty()) {
            throw new AssertionError(
                    "Se esperaba que el caso "
                            + resultado.casoId()
                            + " no cumpliera"
                            + (faltantes.isEmpty() ? "" : " por " + faltantes)
                            + detalle());
        }
        return this;
    }

    private String detalle() {
        StringBuilder texto = new StringBuilder("; veredicto ").append(estado());
        if (resultado.veredicto().motivo() != null) {
            texto.append(": ").append(resultado.veredicto().motivo());
        }
        for (Hallazgo hallazgo : hallazgos()) {
            texto.append(System.lineSeparator()).append("  - ").append(hallazgo.oraculoId());
            if (hallazgo.cwe() != null) {
                texto.append(" (").append(hallazgo.cwe()).append(')');
            }
            texto.append(": ").append(hallazgo.titulo());
        }
        return texto.toString();
    }
}
