package io.github.physanto.opsecengine.junit;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Obtiene el jar del agente que se pasa a la aplicación probada con {@code -javaagent}.
 *
 * <p>El jar de esta extensión trae el agente como recurso ({@value #RECURSO}, junto a esta clase);
 * como la JVM necesita un archivo, se copia a un archivo temporal que se borra al terminar. No
 * tiene estado; es seguro entre hilos.
 */
final class UbicadorAgente {

    /** Nombre del recurso con el jar del agente, en el paquete de esta clase. */
    static final String RECURSO = "opsec-agente.jar";

    private UbicadorAgente() {}

    /**
     * Devuelve la ruta del jar del agente.
     *
     * @param propio jar indicado por quien escribe la prueba; si es null se usa el incluido
     * @return ruta de un archivo jar que existe
     * @throws NoSuchFileException si el jar indicado no existe
     * @throws IOException si la extensión no trae el agente o no se puede copiar
     */
    static Path ubicar(Path propio) throws IOException {
        if (propio != null) {
            if (!Files.isRegularFile(propio)) {
                throw new NoSuchFileException(propio.toString());
            }
            return propio;
        }
        try (InputStream recurso = UbicadorAgente.class.getResourceAsStream(RECURSO)) {
            if (recurso == null) {
                throw new IOException(
                        "Esta extensión no trae el jar del agente; indique uno en"
                                + " @PruebaSwing(agente = ...) o con -D"
                                + ExtensionSwing.PROPIEDAD_AGENTE);
            }
            Path temporal = Files.createTempFile("opsec-agente-", ".jar");
            temporal.toFile().deleteOnExit();
            Files.copy(recurso, temporal, StandardCopyOption.REPLACE_EXISTING);
            return temporal;
        }
    }
}
