package io.github.physanto.opsecengine.verificacion;

import io.github.physanto.opsecengine.ataques.Payload;
import io.github.physanto.opsecengine.ataques.TipoCampo;
import io.github.physanto.opsecengine.dominio.caso.Accion;
import io.github.physanto.opsecengine.dominio.caso.Caso;
import io.github.physanto.opsecengine.dominio.caso.Criterio;
import io.github.physanto.opsecengine.dominio.caso.EstrategiaLocalizacion;
import io.github.physanto.opsecengine.dominio.caso.Localizador;
import io.github.physanto.opsecengine.dominio.caso.Paso;
import io.github.physanto.opsecengine.dominio.configuracion.Proyecto;
import io.github.physanto.opsecengine.oraculos.AdaptadorValidacion;
import io.github.physanto.opsecengine.oraculos.GeneradorValidacion;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Receta que une la biblioteca de payloads de {@code opsec-ataques} con el flujo conocido del
 * inicio de sesión de la app de práctica, para que el {@link GeneradorValidacion} real produzca
 * casos.
 *
 * <p>Es lo que debe hacer quien llame a la generación (la CLI o una integración): el núcleo no
 * depende de {@code opsec-oraculos} ni de {@code opsec-ataques}, así que quien conoce los tres
 * módulos entrega el {@link AdaptadorValidacion} en {@code extensiones.validacion}. Sin estado;
 * segura entre hilos.
 */
final class RecetaValidacion {

    /** Ventana del formulario de inicio de sesión en el mapa de la app de práctica. */
    static final String VENTANA = "InicioSesion";

    /** Orden del paso que llena el usuario. */
    static final int PASO_USUARIO = 3;

    /** Orden del paso que llena la contraseña. */
    static final int PASO_CONTRASENA = 4;

    private RecetaValidacion() {}

    /**
     * Devuelve el proyecto con el adaptador de validación agregado a sus extensiones.
     *
     * @param proyecto proyecto de partida; sus demás datos se conservan
     * @param biblioteca payloads que se prueban en los campos del inicio de sesión
     * @return copia del proyecto con {@code extensiones.validacion}
     */
    static Proyecto conAdaptador(Proyecto proyecto, List<Payload> biblioteca) {
        Map<String, Object> extensiones = new HashMap<>(proyecto.extensiones());
        extensiones.put(GeneradorValidacion.EXTENSION, adaptador(biblioteca));
        return new Proyecto(
                proyecto.nombre(),
                proyecto.jar(),
                proyecto.clasePrincipal(),
                proyecto.argumentosJvm(),
                proyecto.javaApp(),
                proyecto.datos(),
                proyecto.roles(),
                proyecto.pasosLogin(),
                proyecto.sensibles(),
                proyecto.politica(),
                extensiones);
    }

    /**
     * Convierte la biblioteca en el adaptador del generador para el inicio de sesión.
     *
     * @param biblioteca payloads de {@code opsec-ataques}
     * @return adaptador con el formulario de inicio de sesión y los payloads convertidos
     */
    static AdaptadorValidacion adaptador(List<Payload> biblioteca) {
        List<AdaptadorValidacion.Payload> payloads =
                biblioteca.stream()
                        .map(p ->
                                new AdaptadorValidacion.Payload(
                                        p.id(),
                                        p.texto(),
                                        p.aplicaA().stream()
                                                .map(TipoCampo::name)
                                                .collect(Collectors.toSet()),
                                        p.usaCanario(),
                                        p.oraculos()))
                        .toList();
        AdaptadorValidacion.Formulario login =
                new AdaptadorValidacion.Formulario(
                        VENTANA,
                        baseDeLogin(),
                        5,
                        List.of(
                                new AdaptadorValidacion.Campo(PASO_USUARIO, "TEXTO"),
                                new AdaptadorValidacion.Campo(PASO_CONTRASENA, "CONTRASENA")));
        return new AdaptadorValidacion(List.of(login), payloads);
    }

    /**
     * Devuelve el flujo base del inicio de sesión con datos válidos.
     *
     * @return caso de cinco pasos; el quinto envía el formulario
     */
    static Caso baseDeLogin() {
        return new Caso(
                "LOGIN-BASE",
                "Inicio de sesión con datos válidos",
                null,
                List.of(
                        new Paso(
                                1,
                                Accion.PULSAR,
                                Localizador.porTexto("Avanzar"),
                                null,
                                null,
                                null),
                        new Paso(2, Accion.PULSAR, Localizador.porTexto("Nube"), null, null, null),
                        new Paso(3, Accion.LLENAR, campo("Usuario"), "Admin", null, null),
                        new Paso(4, Accion.LLENAR, campo("Contraseña"), "Admin#2026", null, null),
                        new Paso(
                                5,
                                Accion.PULSAR,
                                Localizador.porTexto("Iniciar Sesion"),
                                null,
                                null,
                                null)),
                null,
                null,
                null);
    }

    /** Un campo se localiza como lo hace el formato de suites: etiqueta y texto iguales. */
    private static Localizador campo(String etiqueta) {
        return new Localizador(
                List.of(
                        new Criterio(EstrategiaLocalizacion.ETIQUETA, etiqueta),
                        new Criterio(EstrategiaLocalizacion.TEXTO, etiqueta)));
    }
}
