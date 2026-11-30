package io.github.physanto.opsecengine.junit;

import io.github.physanto.opsecengine.dominio.caso.Accion;
import io.github.physanto.opsecengine.dominio.caso.Caso;
import io.github.physanto.opsecengine.dominio.caso.Criterio;
import io.github.physanto.opsecengine.dominio.caso.EstrategiaLocalizacion;
import io.github.physanto.opsecengine.dominio.caso.Localizador;
import io.github.physanto.opsecengine.dominio.caso.Paso;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Construye un caso paso a paso con una API fluida y lo ejecuta con {@link #ejecutar()}.
 *
 * <p>Los textos de los métodos localizan el componente igual que el formato de suites YAML: primero
 * por la etiqueta asociada y luego por el texto visible. Para otra estrategia se usa {@link
 * #paso(Accion, Localizador, String)}. Los pasos se numeran desde 1 en el orden de las llamadas.
 *
 * <p>No es seguro entre hilos: cada prueba construye su propio caso.
 */
public final class CasoSwing {

    private final MotorSwing motor;
    private final String id;
    private final List<Paso> pasos = new ArrayList<>();
    private final List<String> oraculos = new ArrayList<>();
    private final List<String> fallos = new ArrayList<>();
    private String descripcion;
    private String rol;
    private String canario;

    /**
     * Empieza un caso sin pasos.
     *
     * @param motor motor que lo ejecuta; puede ser null si solo se usa {@link #construir()}
     * @param id id del caso
     * @throws IllegalArgumentException si {@code id} es null o está en blanco
     */
    CasoSwing(MotorSwing motor, String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("El id del caso no puede estar vacío");
        }
        this.motor = motor;
        this.id = id;
    }

    /**
     * Describe el caso para las personas.
     *
     * @param texto descripción; puede ser null
     * @return este constructor
     */
    public CasoSwing descripcion(String texto) {
        this.descripcion = texto;
        return this;
    }

    /**
     * Ejecuta el caso con la sesión iniciada de un rol del proyecto.
     *
     * @param nombre nombre del rol en {@code proyecto.yaml}; null para no iniciar sesión
     * @return este constructor
     */
    public CasoSwing comoRol(String nombre) {
        this.rol = nombre;
        return this;
    }

    /**
     * Agrega un paso que pulsa un botón u otro componente.
     *
     * @param texto etiqueta o texto del componente
     * @return este constructor
     */
    public CasoSwing pulsar(String texto) {
        return paso(Accion.PULSAR, simple(texto), null);
    }

    /**
     * Agrega un paso que escribe en un campo.
     *
     * @param campo etiqueta o texto del campo
     * @param valor texto que se escribe; admite {@code {canario}}
     * @return este constructor
     */
    public CasoSwing llenar(String campo, String valor) {
        return paso(Accion.LLENAR, simple(campo), Objects.requireNonNull(valor, "valor"));
    }

    /**
     * Agrega un paso que elige una opción de una lista o combo.
     *
     * @param campo etiqueta o texto de la lista
     * @param opcion texto de la opción
     * @return este constructor
     */
    public CasoSwing seleccionar(String campo, String opcion) {
        return paso(Accion.SELECCIONAR, simple(campo), Objects.requireNonNull(opcion, "opcion"));
    }

    /**
     * Agrega un paso que marca o desmarca una casilla o botón de opción.
     *
     * @param texto etiqueta o texto del componente
     * @return este constructor
     */
    public CasoSwing marcar(String texto) {
        return paso(Accion.MARCAR, simple(texto), null);
    }

    /**
     * Agrega un paso que espera hasta que aparezca un componente.
     *
     * @param texto etiqueta o texto del componente
     * @return este constructor
     */
    public CasoSwing esperar(String texto) {
        return paso(Accion.ESPERAR, simple(texto), null);
    }

    /**
     * Agrega un paso que espera un tiempo fijo.
     *
     * @param duracion tiempo de espera; debe ser positivo
     * @return este constructor
     * @throws IllegalArgumentException si la duración no es positiva
     */
    public CasoSwing esperar(Duration duracion) {
        if (duracion == null || duracion.isZero() || duracion.isNegative()) {
            throw new IllegalArgumentException("La espera debe ser positiva: " + duracion);
        }
        return paso(Accion.ESPERAR, null, Long.toString(duracion.toMillis()));
    }

    /**
     * Agrega un paso que captura la ventana activa como imagen.
     *
     * @return este constructor
     */
    public CasoSwing capturar() {
        return paso(Accion.CAPTURAR, null, null);
    }

    /**
     * Agrega un paso con cualquier acción y localizador.
     *
     * @param accion acción del paso; no puede ser null
     * @param objetivo componente sobre el que actúa; null en las acciones que no lo necesitan
     * @param valor valor de la acción; null si no lleva
     * @return este constructor
     * @throws IllegalArgumentException si el paso no es válido para el dominio
     */
    public CasoSwing paso(Accion accion, Localizador objetivo, String valor) {
        pasos.add(new Paso(pasos.size() + 1, accion, objetivo, valor, null, null));
        return this;
    }

    /**
     * Pide oráculos explícitos además de los implícitos.
     *
     * @param ids ids del catálogo de oráculos
     * @return este constructor
     */
    public CasoSwing oraculos(String... ids) {
        oraculos.addAll(Arrays.asList(ids));
        return this;
    }

    /**
     * Fija la marca que reemplaza {@code {canario}} en los valores; si no se fija y algún valor la
     * usa, el motor genera una.
     *
     * @param marca canario del caso
     * @return este constructor
     */
    public CasoSwing canario(String marca) {
        this.canario = marca;
        return this;
    }

    /**
     * Pide inyectar fallos en la aplicación durante el caso.
     *
     * @param especificaciones fallos con el formato del contrato, por ejemplo {@code
     *     SQL_CONEXION:java.sql.SQLException:sin red}
     * @return este constructor
     */
    public CasoSwing fallos(String... especificaciones) {
        fallos.addAll(Arrays.asList(especificaciones));
        return this;
    }

    /**
     * Devuelve el caso del dominio con los pasos agregados.
     *
     * @return caso inmutable
     * @throws IllegalStateException si no tiene pasos
     * @throws IllegalArgumentException si los datos no son válidos para el dominio
     */
    public Caso construir() {
        if (pasos.isEmpty()) {
            throw new IllegalStateException("El caso " + id + " no tiene pasos");
        }
        return new Caso(
                id, descripcion, rol, pasos, null, oraculos, canario, null, null, null, fallos);
    }

    /**
     * Construye el caso y lo ejecuta contra la aplicación.
     *
     * @return resultado con el veredicto y la traza
     * @throws IllegalStateException si no tiene pasos o si se creó sin motor
     */
    public ResultadoPrueba ejecutar() {
        if (motor == null) {
            throw new IllegalStateException("Este caso no tiene motor; obténgalo de MotorSwing");
        }
        return motor.ejecutar(construir());
    }

    private static Localizador simple(String texto) {
        Objects.requireNonNull(texto, "El texto del componente es null");
        return new Localizador(
                List.of(
                        new Criterio(EstrategiaLocalizacion.ETIQUETA, texto),
                        new Criterio(EstrategiaLocalizacion.TEXTO, texto)));
    }
}
