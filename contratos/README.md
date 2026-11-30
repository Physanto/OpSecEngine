# Contratos de OpSecEngine

Esta carpeta guarda los contratos que comparten todos los módulos y quienes escriben proyectos, suites, payloads o reglas: los formatos de archivo, los catálogos de identificadores y los ejemplos. Junto con `opsec-dominio`, `opsec-protocolo` y el paquete `api` de `opsec-agente`, forman los contratos, hoy en la versión 1.9.

Todo lo que hay aquí es un contrato: se usa tal como está y los cambios se piden con una solicitud de cambio de contrato (ver más abajo). El módulo `opsec-verificacion` valida en cada build que los ejemplos cumplan sus esquemas y que los catálogos coincidan con el código.

## Contenido

### `esquemas/`

JSON Schema (draft 2020-12) de cada formato. Los archivos se escriben en YAML o JSON; el esquema se aplica igual a los dos.

| Archivo | Qué describe |
|---|---|
| `proyecto.schema.json` | `proyecto.yaml`: la app (JAR, clase principal, Java con que se lanza, argumentos de la JVM), los datos de prueba, los roles con sus credenciales, los pasos de login, las operaciones sensibles, la política de roles. |
| `suite.schema.json` | `suites/*.yaml`: nombre, versión, enfoques, configuración de ejecución y casos con sus pasos, ataques y oráculos. También define el formato de un paso y de un localizador. |
| `payload.schema.json` | `ataques/*.yaml`: una lista de payloads de la biblioteca de ataques. |
| `oraculo-regla.schema.json` | `oraculos/*.yaml`: una lista de reglas de oráculo simples, sin compilar nada. |
| `traza-evento.schema.json` | Una línea de `traza.jsonl`: un evento con su secuencia, instante ISO-8601, tipo, contexto y datos. |

Reglas comunes:

- Todos aceptan una propiedad `extensiones` libre, que el motor conserva sin interpretar. Cualquier otra propiedad desconocida es un error, para detectar errores de escritura.
- Los valores enumerados se escriben en MAYÚSCULAS, igual que en el dominio (`EVENTOS`, `SEGURIDAD`, `CONFIRMADO`). Los ids de oráculos y payloads van en MAYÚSCULAS con guiones (`SQLI-CANARIO`).
- Las rutas se escriben con `/` y son relativas a la carpeta del archivo que las contiene; el motor las convierte a la ruta del sistema operativo.
- Los tiempos van en milisegundos, en campos que terminan en `Ms`.

#### Pasos y localizadores

Un paso es un objeto con **una sola** acción como clave: `pulsar`, `llenar`, `seleccionar`, `marcar`, `esperar`, `ir_a`, `cerrar_ventana` o `capturar`. Puede llevar además `esperaMaximaMs` y `extensiones`.

```yaml
- pulsar: Avanzar                                    # localizador de texto simple
- pulsar: {nombreComponente: btnIniciarSesion, texto: Iniciar Sesion}
- llenar: {Usuario: Admin, Contraseña: "12345"}      # etiqueta → valor
- seleccionar: {Tipo: Cliente}
- esperar: {claseVentana: GUI_Admin.MenuAdministrador}
- cerrar_ventana: {claseVentana: javax.swing.JDialog}
- capturar:
```

- Un localizador de texto simple se busca primero como etiqueta asociada y, si no aparece, como texto visible.
- Un localizador objeto admite los criterios `etiqueta`, `texto`, `nombreAccesible`, `nombreComponente`, `tipo`, `ruta`, `tituloVentana` y `claseVentana`. Se prueban en el orden en que se escriben.
- `llenar` y `seleccionar` reciben un mapa campo → valor; cada entrada se convierte en un paso del dominio, en el mismo orden.
- `esperar` recibe un localizador o, si no hay otra opción, un número de milisegundos.
- `capturar` sin valor captura la ventana activa.

Variables que el motor reemplaza en los valores:

| Variable | Valor |
|---|---|
| `{usuario}`, `{contrasena}` | Credenciales del rol, en los pasos de `login` del proyecto. |
| `{payload}` | Cada payload de la lista `ataques` del caso; el caso se ejecuta una vez por payload. |
| `{canario}` | Marca única que genera el motor para rastrear un payload hasta SQL, Firestore o la consola. |

#### Acción bloqueada como corrección (v1.8)

Por defecto, si un paso del caso no se puede alcanzar, el caso queda `NO_CONCLUYENTE`: puede ser un localizador roto. Hay tres formas de no alcanzar un paso: el agente responde `NO_ENCONTRADO` o `NO_ALCANZABLE`, o un `esperar` agota el plazo. Cuando la corrección de un fallo consiste justamente en bloquear la acción, el caso lo declara con `siInalcanzable: CUMPLE`. Así, la versión corregida de la app, que ya no muestra el botón o la ventana, da `CUMPLE`. Por ejemplo, el menú de administrador sin sesión deja de abrirse:

```yaml
- id: F2-CASO
  oraculos: [SIN-SESION]
  siInalcanzable: CUMPLE
  pasos:
    - pulsar: Avanzar
    - pulsar: Local
    - pulsar: Eliminar Persona
```

Los hallazgos de los oráculos siguen mandando: si la traza muestra el fallo, el caso no cumple. Los pasos del login y las respuestas `ERROR` siguen dando `NO_CONCLUYENTE`. Solo admite `CUMPLE` y `NO_CONCLUYENTE`.

#### Canario, políticas y comparación de login (v1.2)

Algunos oráculos necesitan saber qué espera quien escribe la suite; sin esos datos se abstienen. Los números de paso empiezan en 1 y cuentan cada campo de un `llenar` como un paso (el mismo número que lleva `contexto.numeroPaso` en la traza). El motor comprueba que cada número apunte a un paso con la acción correcta.

| Sección | Dónde | Oráculos | Qué declara |
|---|---|---|---|
| `canario` | caso | `SQLI-CANARIO`, `FIRESTORE-RUTA-CANARIO`, `CONTRASENA-EN-CONSOLA` | La marca exacta que el caso escribe (al menos 4 caracteres, sin espacios ni llaves). Si el caso usa `{canario}`, el motor la genera y la guarda aquí. |
| `validacion` | caso | `ENTRADA-INVALIDA-ACEPTADA` | El paso `llenar` con el valor inválido, el paso `pulsar` que lo envía y las señales de aceptación y de rechazo. |
| `autenticacion` | caso | `CREDENCIALES-DEBILES`, `SIN-BLOQUEO` | Los intentos de login (pasos de usuario, contraseña y envío, valores y si la contraseña es débil), los fallos permitidos, el retardo mínimo, las señales de rechazo y de bloqueo y, opcionalmente, las de aceptación (v1.9). |
| `enumeracionUsuarios` | suite | `ENUMERACION-USUARIOS` | Los dos casos que se comparan (usuario inexistente y contraseña incorrecta) y el paso `pulsar` de cada envío. |

Una **señal** es un evento de la traza con ciertos valores en sus datos, sin depender de los textos de la app:

```yaml
rechazo:
  - {tipo: DIALOGO, campos: {tipoMensaje: ERROR}}
aceptacion:
  - {tipo: SESION, campos: {activa: true}}
```

Un login aceptado se reconoce por un evento `SESION` con `activa: true`, no por un paso que termina en `OK`. La suite `ejemplos/suites/login.yaml` usa las cuatro secciones.

El motor emite `SESION` solo cuando inicia sesión con un rol del proyecto (`rol:` en el caso). Si el propio caso escribe las credenciales, `autenticacion` declara desde la v1.9 sus señales de `aceptacion`, por ejemplo la ventana que la app abre tras un login correcto. Deben ser distintas de las de rechazo y bloqueo:

```yaml
autenticacion:
  intentos:
    - {pasoUsuario: 3, pasoContrasena: 4, pasoEnvio: 5, usuario: soporte, contrasena: soporte123, debil: true}
  fallosPermitidos: 3
  retardoMinimoMs: 1000
  rechazo:
    - {tipo: DIALOGO, campos: {tipoMensaje: ERROR}}
  bloqueo:
    - {tipo: DIALOGO, campos: {tipoMensaje: ADVERTENCIA}}
  aceptacion:
    - {tipo: VENTANA_ABIERTA, campos: {titulo: Menú administrador}}
```

### `catalogos/`

| Archivo | Qué contiene |
|---|---|
| `eventos.yaml` | Por cada `TipoEvento`, quién lo emite y los campos de su mapa `datos`: nombre, tipo, si es obligatorio, valores posibles y descripción. |
| `oraculos.yaml` | Ids de oráculos reservados por el motor, con su momento (`EVENTO`, `CASO`, `SUITE`), su CWE y una descripción corta. |
| `codigos-resultado.yaml` | Códigos de resultado de un paso (`OK`, `NO_ENCONTRADO`, `NO_ALCANZABLE`, `TIEMPO_AGOTADO`, `ERROR`) y su significado. |
| `cwe.yaml` | Debilidades CWE usadas por los oráculos y los payloads: nombre, explicación en español sencillo y recomendación de corrección. |

Los catálogos tienen un campo `version` y una lista de entradas. Agregar una entrada o un campo opcional es un cambio aditivo.

### `ejemplos/`

Un proyecto de pruebas completo de la app de clientes original, con la misma estructura de carpetas que usa el motor:

| Archivo | Esquema |
|---|---|
| `proyecto.yaml` | `proyecto.schema.json`; roles `cliente` y `admin`. |
| `suites/login.yaml` | `suite.schema.json`; casos C01, C02, C04, C13 y C15 de SEC-001. |
| `ataques/inyeccion-sql.yaml` | `payload.schema.json` |
| `oraculos/mensaje-sql-en-dialogo.yaml` | `oraculo-regla.schema.json` |
| `resultados/2026-10-30_1530/traza.jsonl` | `traza-evento.schema.json`, una línea por evento. |

### `protocolo/`

Un ejemplo JSON por tipo de mensaje del protocolo motor ↔ agente. Ver `protocolo/README.md`.

## Evaluación por evento, caso y suite (v1.3)

Las interfaces `ProveedorEvaluacion`, `Evaluador` y `EvaluacionCaso`, en dominio,
permiten descubrir un proveedor de evaluación con `ServiceLoader` sin que el núcleo
dependa de clases concretas de oráculos. El proveedor y su integración
en el núcleo se detallan en [EVALUACION.md](EVALUACION.md). El proveedor y la conexión a los
eventos de ejecución ya están implementados.

## Versiones

| Versión | Etiqueta | Cambios |
|---|---|---|
| 1 | `contratos-v1` | Versión inicial. |
| 1.1 | `contratos-v1.1` | Aditivo: campo opcional `app.java` en `proyecto.yaml` (carpeta del JDK o JRE con que se lanza la app) y componente `javaApp` del record `Proyecto`, que conserva el constructor de la v1. |
| 1.2 | `contratos-v1.2` | Aditivo (#38, #42, #43, #44, #47): secciones opcionales `canario`, `validacion` y `autenticacion` del caso y `enumeracionUsuarios` de la suite, con sus records (`Senal`, `PoliticaValidacion`, `IntentoLogin`, `PoliticaAutenticacion`, `ComparacionLogin`); `Caso` y `Suite` conservan los constructores anteriores. Método por defecto `Oraculo.evaluarResultado`, que permite responder `NO_CONCLUYENTE`. Oráculo `ENTRADA-INVALIDA-ACEPTADA` y `CWE-20`; ids reservados de calidad de la interfaz (`RESPUESTA-LENTA`, `VENTANA-NO-LIBERADA`, `CONTROL-SIN-ETIQUETA`, `ORDEN-TABULACION`, `ACCION-TECLADO-NO-ALCANZADA`, `RESULTADO-ROBUSTEZ-INCORRECTO`); campo opcional `liberada` en `VENTANA_CERRADA`. |
| 1.3 | `contratos-v1.3` | Aditivo (#23): interfaces `ProveedorEvaluacion`, `Evaluador` y `EvaluacionCaso` para descubrimiento del evaluador, reglas YAML opcionales y evaluación por evento, caso y suite. Se conservan los contratos anteriores. |
| 1.5 | `contratos-v1.5` | Aditivo (#15): campo opcional `sensible` en los eventos `SQL` y `FIRESTORE`; el agente responde `CONFIG_GANCHOS` con un `RESULTADO_PASO` `OK` y la misma correlación. |
| 1.6 | `contratos-v1.6` | Aditivo (#16): sección opcional `fallos` del caso (campo `fallos` del record `Caso`, que conserva el constructor anterior) y formato de `fallosInyectados` en `CONFIG_GANCHOS`; evento `ESTADO` con `fallo`. |
| 1.7 | `contratos-v1.7` | Aditivo (#17): mensaje `MODO_INTERACCION` (motor → agente, cuerpo `ModoInteraccionDto`) y eventos `COMPONENTE_INSPECCIONADO` y `ACCION_GRABADA` (valores nuevos de `TipoEvento`), para el inspector y la grabadora del agente. |
| 1.8 | `contratos-v1.8` | Aditivo (#67): campo opcional `siInalcanzable` del caso (`CUMPLE` o `NO_CONCLUYENTE`, por defecto `NO_CONCLUYENTE`; componente `siInalcanzable` del record `Caso`, que conserva el constructor anterior). Con `CUMPLE`, un paso que no se puede alcanzar sin hallazgos de los oráculos da `CUMPLE`: la acción bloqueada es la corrección esperada. |
| 1.9 | `contratos-v1.9` | Aditivo (#67): lista opcional `aceptacion` de la política `autenticacion` (componente `aceptacion` del record `PoliticaAutenticacion`, que conserva el constructor anterior). Sus señales cuentan como login aceptado, además de `SESION` con `activa: true`, para los casos que inician sesión por su cuenta. |

## Cambiar un contrato

1. Quien necesita el cambio abre un issue con la plantilla **Solicitud de cambio de contrato** e indica:
   - qué cambia,
   - por qué,
   - si es **aditivo** (agrega un campo, un tipo de evento, un mensaje, una entrada de catálogo) o **rompe** algo (renombra, elimina, cambia un tipo),
   - qué módulos afecta.
2. El líder responde:
   - **Cambios aditivos:** en un día hábil como máximo. Se aprueban casi siempre.
   - **Cambios que rompen:** se discuten en la reunión semanal y se aplican al inicio del siguiente sprint, nunca a mitad.
3. El líder, o quien autorice, hace el cambio, sube la versión de los contratos (`contratos-v1.1`, `contratos-v2`) y avisa al equipo.
4. Mientras tanto, quien lo pidió no se bloquea: trabaja con un adaptador local en su módulo y lo elimina cuando llega el cambio.

Todo PR que modifique esta carpeta lleva la etiqueta `contrato` y enlaza su solicitud aprobada.
