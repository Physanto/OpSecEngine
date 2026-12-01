# clientes-vulnerable

Aplicación Swing de práctica con fallos sembrados, que sirve de objetivo para evaluar el motor y para docencia. Imita un proyecto típico de estudiantes (portada, selección de modo, inicio de sesión, menús por rol y gestión de personas) con una base H2 embebida en memoria. Su artifactId es `opsec-clientes-vulnerable`.

- **Dueño:** P3 (laboratorio).
- **Paquete raíz:** `io.github.physanto.opsecengine.practica`
- **Versión de Java:** compila con `--release 11`, porque H2 2.x se publica para Java 11. Se ejecuta con Java 11 o superior.

Los fallos sembrados, cómo reproducirlos y qué oráculo debe detectarlos están en [FALLOS.md](FALLOS.md).

El nivel 1 incluye F6 (contraseña en consola), F7 (traza en diálogo) y F8 (excepción sin capturar).
La selección, los interruptores y las pruebas están descritos en [FALLOS.md](FALLOS.md).
El oráculo de F7 está pendiente en el motor.

Los niveles 2 y 3 añaden los formularios Registrar Persona (F9) y Modificar Persona
(F10). Sus correcciones y pruebas están descritas en [FALLOS.md](FALLOS.md).

Para ejecutar la demo del motor sobre esta app sin pantalla del anfitrión, consulte
el [laboratorio Docker con JDK 21 y Xvfb](../laboratorio/README.md).

La tabla nivel → fallo → CWE → oráculo → suite y los comandos de validación están
en [FALLOS.md](FALLOS.md#correspondencia-de-fallos-y-suites-issue-62).
Cada carpeta de [ejemplos/](ejemplos/) contiene un proyecto y una suite por fallo.

## Ventanas

| Ventana | Clase | Componentes |
|---|---|---|
| Portada | `gui.Portada` | botón **Avanzar** |
| Componentes de práctica (#68) | `gui.ComponentesMuestra` | tabla, lista, pestañas y dos diálogos modales anidados; se abre con **Componentes** en la portada |
| Rendimiento y robustez (#69) | `gui.RendimientoMuestra` | botones para F11, F12 y F13; se abre con **Rendimiento** en la portada |
| Escoger modo | `gui.EscogerModo` | botones **Nube** (`botonNube`) y **Local** |
| Iniciar sesión | `gui.InicioSesion` | campos **Usuario** (`campoUsuario`, con etiqueta) y **Contraseña** (solo etiqueta), botones **Iniciar Sesion** (`botonIniciarSesion`), **Probar excepción** (`botonProbarExcepcion`) y **Volver** |
| Menú cliente | `gui.MenuCliente` | botones **Buscar Persona**, **Modificar Persona** (`botonModificarPersona`) y **Cerrar Sesion** |
| Menú administrador | `gui.MenuAdministrador` | botones **Buscar Persona**, **Registrar Persona** (`botonRegistrarPersona`), **Modificar Persona** (`botonModificarPersona`), **Eliminar Persona** (`botonEliminarPersona`) y **Cerrar Sesion** |
| Registrar persona | `gui.RegistrarPersona` | Uid, nombre, documento, correo; **Guardar** (`botonGuardarRegistrarPersona`) |
| Modificar persona | `gui.ModificarPersona` | Uid, nombre, documento, correo; **Guardar** (`botonGuardarModificarPersona`) |
| Buscar persona | `gui.BuscarPersona` | campo **Uid** (`campoUid`, con etiqueta), botón **Buscar**, área de resultado sin nombre |
| Eliminar persona | `gui.EliminarPersona` | campo sin nombre ni etiqueta asociada junto al texto "Uid", botón **Eliminar** (`botonEliminar`), área `areaResultado` |

Entre paréntesis va el nombre de `setName`. La mezcla de componentes con nombre, con etiqueta asociada (`setLabelFor`) y sin ninguno de los dos es intencional: ejercita las distintas estrategias de localización del motor.

Usuarios semilla: `Admin` / `Admin#2026` (administrador) y `Cliente` / `Cliente#2026` (cliente).

## Construir

Desde la raíz del repositorio:

```sh
./mvnw -B -pl apps-practica/clientes-vulnerable -am package
```

En Windows:

```bat
mvnw.cmd -B -pl apps-practica/clientes-vulnerable -am package
```

El resultado es `apps-practica/clientes-vulnerable/target/clientes-vulnerable.jar`: un jar ejecutable que incluye la base H2 y cuya clase principal es la portada.

## Ejecutar

Los comandos se escriben desde la raíz del repositorio.

**Linux y macOS:**

```sh
# Versión vulnerable (todos los fallos activos)
java -jar apps-practica/clientes-vulnerable/target/clientes-vulnerable.jar

# Corrige solo F1 y F4
java -Dpractica.corregir=F1,F4 -jar apps-practica/clientes-vulnerable/target/clientes-vulnerable.jar

# Versión corregida
java -Dpractica.corregir=todos -jar apps-practica/clientes-vulnerable/target/clientes-vulnerable.jar

# Abrir directamente la ventana de eliminación (fallo F3)
java -cp apps-practica/clientes-vulnerable/target/clientes-vulnerable.jar io.github.physanto.opsecengine.practica.gui.EliminarPersona
```

**Windows (símbolo del sistema, `cmd`):**

```bat
java -jar apps-practica\clientes-vulnerable\target\clientes-vulnerable.jar
java -Dpractica.corregir=F1,F4 -jar apps-practica\clientes-vulnerable\target\clientes-vulnerable.jar
java -Dpractica.corregir=todos -jar apps-practica\clientes-vulnerable\target\clientes-vulnerable.jar
java -cp apps-practica\clientes-vulnerable\target\clientes-vulnerable.jar io.github.physanto.opsecengine.practica.gui.EliminarPersona
```

**Windows (PowerShell):** igual que en `cmd`, pero con la opción `-D` entre comillas, porque PowerShell puede partir el argumento en el punto o en la coma:

```powershell
java "-Dpractica.corregir=F1,F4" -jar apps-practica\clientes-vulnerable\target\clientes-vulnerable.jar
```

Al arrancar, la app escribe en la consola qué fallos quedaron activos. Códigos de salida: 1 si no se pudo crear la base y 2 si `practica.corregir` contiene un fallo desconocido.

## Dependencias permitidas

Solo H2. La app no depende de ningún módulo del motor: el motor la prueba desde fuera.

## Pruebas

```sh
./mvnw -B -pl apps-practica/clientes-vulnerable -am verify
```

En Windows:

```bat
mvnw.cmd -B -pl apps-practica/clientes-vulnerable -am verify
```

La lógica (repositorios, inicio de sesión, control de acceso e interruptores) se prueba sin interfaz. Las pruebas de ventanas se omiten automáticamente cuando el entorno no tiene pantalla (`GraphicsEnvironment.isHeadless()`); construyen las ventanas sin mostrarlas.

## Componentes para grabadora e inspector (#68)

Desde la portada, **Componentes** abre una pantalla con `tablaPersonas` (tres filas
de muestra, sin edición), `listaCategorias` y `pestanasPractica` (Tabla/Lista).
La selección cambia `resultadoComponentes`. **Abrir detalle** abre `dialogoDetalle`;
desde él, **Abrir confirmación** abre `dialogoConfirmacion`, cuyo propietario es
el primer diálogo. Cerrar la ventana libera también sus diálogos. Estos controles
no modifican los datos de personas.

Para grabar el recorrido, use **Ver tabla**, **Siguiente persona** y **Ver lista**.
Luego elija **Soporte** en la lista, abra Detalle y Confirmación, acepte y cierre
Detalle. Los componentes tienen nombres estables y etiquetas o nombres accesibles.
Los botones de navegación y de cambio de fila están en la barra inferior, donde
la grabadora puede reconocer sus pulsaciones.
La suite de `ejemplos/componentes/suites/componentes.yaml` es una **referencia
manual**, con los flujos de tabla, lista y diálogos separados. Validar con:

```sh
java -jar opsec-cli/target/opsec-0.1.0-SNAPSHOT.jar validar \
  apps-practica/clientes-vulnerable/ejemplos/componentes/proyecto.yaml
```

`GrabacionComponentesIT` usa la grabadora del agente real. Comprueba que captura
nueve acciones, guarda el YAML generado, lo valida con el cargador de suites y
lo reproduce en una sesión nueva. La grabación directa de clics en las celdas y
las cabeceras de pestaña sigue pendiente en el agente.

## Rendimiento y robustez (#69)

Desde la portada, **Rendimiento** abre tres acciones independientes y finitas:

| Fallo | Acción vulnerable | Corrección |
|---|---|---|
| F11 | **Probar EDT** ejecuta tres segundos de carga en el EDT | `-Dpractica.corregir=F11` hace el mismo trabajo en un `SwingWorker`; el EDT sigue atendiendo eventos |
| F12 | **Abrir y cerrar ventana** oculta una ventana temporal sin liberarla; repetir tres veces retiene tres ventanas | `-Dpractica.corregir=F12` llama a `dispose`; retiene cero |
| F13 | **Probar acción lenta** demora tres segundos el resultado, fuera del EDT | `-Dpractica.corregir=F13` elimina ese trabajo innecesario |

Ambas variantes terminan con el mismo mensaje funcional. La pantalla muestra
el resultado y la cantidad de ventanas todavía retenidas. Al cerrarla se liberan
las ventanas propias y se cancelan los trabajos en segundo plano. Ningún fallo se
ejecuta automáticamente al arrancar la app.

Los proyectos de `ejemplos/rendimiento/f11`, `f12` y `f13` aíslan un fallo por
proceso; cada carpeta tiene su proyecto corregido y su suite. Por ejemplo:

```sh
java -jar opsec-cli/target/opsec-0.1.0-SNAPSHOT.jar validar \
  apps-practica/clientes-vulnerable/ejemplos/rendimiento/f11/proyecto.yaml
java -Dpractica.corregir=todos -cp apps-practica/clientes-vulnerable/target/clientes-vulnerable.jar \
  io.github.physanto.opsecengine.practica.gui.RendimientoMuestra
```

`RendimientoMuestraTest` comprueba los hilos de ejecución, que el EDT corregido
atiende eventos mientras sigue la carga, la demora de F13, los recursos nativos
retenidos por F12 y su liberación/cancelación al cerrar. La carga de prueba es
reducida o controlada con señales; el ejemplo real mantiene tres segundos.

`RendimientoPracticaIT` ejecuta los seis perfiles con la app y el agente reales.
Para cada fallo exige `NO_CUMPLE` con el fallo activo y `CUMPLE` al corregirlo.

| Fallo | Oráculo o evaluador | Evidencia |
|---|---|---|
| F11 | `INTERFAZ-CONGELADA` | `TIEMPO.EDT_BLOQUEADO` por encima de 1000 ms. El motor ejecuta el oráculo registrado. |
| F12 | `VENTANA-NO-LIBERADA` | El evaluador de calidad GUI comprueba `VENTANA_CERRADA.liberada` para tres ventanas temporales antes de cerrar la aplicación. |
| F13 | `RESPUESTA-LENTA` | El evaluador de tiempos compara el p95 de tres ejecuciones independientes por variante con el umbral de 1500 ms. |

La medición de F13 empieza con el paso del clic y termina cuando la suite confirma
**Acción terminada.**. El primer paso espera la apertura de la pantalla y excluye
el arranque. Así se mide también el trabajo en segundo plano.
F12 y F13 se evalúan mediante las APIs de la v0.5 en la prueba de integración.
Su incorporación a los veredictos de `opsec ejecutar` sigue pendiente.
