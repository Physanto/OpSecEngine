# opsec-oraculos

Oráculos incluidos en el motor. Cada uno implementa `Oraculo` y decide hallazgos sobre la traza de un evento, un caso o una suite. El núcleo los descubre con `ServiceLoader`.

- **Dueño:** P2.
- **Paquete raíz:** `io.github.physanto.opsecengine.oraculos`

## Ejemplo de referencia

`OraculoExcepcionNoCapturada` (id `EXCEPCION-NO-CAPTURADA`, momento `EVENTO`) produce un hallazgo por cada evento `EXCEPCION` con `capturada=false`. Se registra en `src/main/resources/META-INF/services/io.github.physanto.opsecengine.dominio.extension.Oraculo`.

Su prueba, `OraculoExcepcionNoCapturadaTest`, carga con `CargadorTrazas` de `opsec-soporte-pruebas` una traza que lo activa (`src/test/resources/.../excepcion-no-capturada.jsonl`) y `caso-limpio.jsonl`, que no. Cada oráculo nuevo sigue el mismo patrón: al menos una traza que lo activa y una que no.

## Plantillas de suites (#46)

El JAR incluye tres recursos YAML en
`io/github/physanto/opsecengine/oraculos/plantillas/`:

| Recurso | Enfoque | Punto de partida |
|---|---|---|
| `funcional.yaml` | `FUNCIONAL` | Operación con datos válidos y espera de su resultado visible. |
| `validacion.yaml` | `VALIDACION` | Campo obligatorio vacío y valor que incumple una restricción conocida. |
| `seguridad.yaml` | `SEGURIDAD` | Login inválido y observación de exposiciones de información. |

El consumidor puede leerlos mediante `Class.getResourceAsStream` usando la ruta anterior con
`/` inicial. Copia el YAML elegido a las suites del proyecto y adapta la navegación, los
localizadores, datos de prueba y señales de resultado o rechazo a la aplicación. Prepara el
estado inicial y restablece los datos entre casos. Los nombres de ventana, botón y campo son
ejemplos; las plantillas no están listas para ejecutarse contra cualquier aplicación.

Validan contra el `suite.schema.json` oficial y solo referencian ids del catálogo de oráculos.
No requieren roles ni bibliotecas de payloads y no incluyen credenciales reales ni variables
pendientes de expansión. Usan `SEMANTICO`, sin reintentos y con una sesión a la vez; ajusta
la configuración según el proyecto. Las esperas comprueban señales visibles de ejemplo y
las capturas permiten revisarlas, pero no demuestran por sí solas el efecto sobre los datos.

Las plantillas no declaran `validacion`, `autenticacion`, `canario` ni `enumeracionUsuarios`
(contratos v1.2): esos datos dependen de cada aplicación y los agrega quien adapta la suite.
La de seguridad necesita que el emisor aporte los eventos que consumen sus oráculos.
Esta entrega aporta recursos para el consumidor de escritorio; no añade un selector gráfico,
un generador de casos ni una conexión nueva al núcleo o a la CLI.

## Oráculos incluidos

| Id | Clase | Momento | CWE | Qué detecta |
|---|---|---|---|---|
| `EXCEPCION-NO-CAPTURADA` | `OraculoExcepcionNoCapturada` | `EVENTO` | — | Un evento `EXCEPCION` con `capturada=false`. |
| `APP-TERMINADA` | `OraculoAppTerminada` | `EVENTO` | — | Un evento `APP_TERMINADA` con el booleano `esperada=false`, incluso con código de salida cero. Ignora cierres esperados, el cierre de ventanas y campos ausentes o mal tipados. El agente o el núcleo deben emitir el evento; el oráculo no observa procesos directamente. |
| `TRAZA-EN-DIALOGO` | `OraculoTrazaEnDialogo` | `EVENTO` | CWE-209 | El campo `texto` de un `DIALOGO` contiene una firma de excepción o una línea de pila Java. Detecta clases calificadas, excepciones sin paquete seguidas de dos puntos y marcos con archivo y línea, `Native Method` o `Unknown Source`. No copia el mensaje al hallazgo ni marca palabras genéricas como «error». |
| `CONTRASENA-EN-CONSOLA` | `OraculoContrasenaEnConsola` | `EVENTO` | CWE-532 | Una contraseña de un rol, un valor escrito en un campo de contraseña o el canario asociado a ese valor aparece en `CONSOLA`. Reconoce palabras del localizador y `JPasswordField` en `PASO_FIN.componente`. Ignora valores y marcas de menos de 4 caracteres. No copia valores, marcas, localizadores ni líneas de consola al hallazgo. Lo activa el fallo F6 de la app de práctica. |

El canario se obtiene de `Caso.canario()` (sección `canario` del caso en YAML, o el que
fija el generador de la #37). Solo se rastrea tras observarlo dentro
del valor de un `LLENAR` sensible del mismo caso. Un canario escrito únicamente en usuario o
búsqueda no activa este oráculo. La evidencia del rastreo incluye las secuencias de escritura
y consola; los valores completos de contraseña conservan la secuencia de consola como evidencia.
Los nombres se separan por palabras y camelCase: `txtPassword` cuenta como sensible y `bypass`
no. Un `PASO_FIN` con `OK` y componente `JPasswordField` identifica también campos de nombre opaco.
Las variables deben llegar materializadas desde la ejecución; el oráculo no carga ni expande
la biblioteca de ataques. El rastreo por canario requiere los metadatos indicados.

## Canarios en SQL y Firestore (#42)

`OraculoSqliCanario` (`SQLI-CANARIO`) y `OraculoFirestoreRutaCanario`
(`FIRESTORE-RUTA-CANARIO`) se evalúan al terminar el caso, con CWE-89 y registro SPI.
Leen la marca exacta de `Caso.canario()` (contratos v1.2); el dominio ya garantiza al menos
cuatro caracteres, sin espacios ni llaves de plantilla. Primero deben observarla dentro del valor materializado de un
`LLENAR` del propio caso; solo después buscan coincidencias, distinguiendo mayúsculas.

SQL busca únicamente en `SQL.sql` cuando `tipoSentencia=STATEMENT`. Ignora `PREPARED`,
parámetros y mensajes de error como destinos. Firestore busca únicamente en `FIRESTORE.ruta`,
incluidas operaciones de lectura; la aparición en `campos` no activa el oráculo. Un evento
con error sigue demostrando propagación si la marca está en el destino correspondiente.
Cada coincidencia produce un hallazgo `PROBABLE` con las secuencias de entrada y backend,
sin copiar la marca, el payload, la consulta ni la ruta. No confirma explotación ni efectos
sobre datos, aunque haya filas afectadas. El rastreo parte de `PASO_INICIO`: no exige un
`PASO_FIN` exitoso, porque el backend puede ejecutarse durante la escritura del campo.

La traza oficial `c13-sqli-login.jsonl`, con `canario: K7Q2` declarado en el caso, da `NO_CUMPLE`
por F4; su variante con `PREPARED` no activa el oráculo. Sin metadatos o sin escritura previa
no hay hallazgos; una lista vacía no demuestra ausencia de inyección. El llamador debe aportar
la marca y los eventos JDBC o Firestore. Los oráculos no instrumentan la aplicación ni extraen
canarios de texto arbitrario.

## Enumeración de usuarios (#43)

`OraculoEnumeracionUsuarios` (`ENUMERACION-USUARIOS`, `SUITE`, CWE-204) compara los textos
ordenados de los diálogos de dos intentos de login fallidos. Lee la sección
`enumeracionUsuarios` de la suite (`Suite.enumeracionUsuarios()`, contratos v1.2): caso de
usuario inexistente y su paso de envío, caso de cuenta existente con contraseña incorrecta y su
paso de envío. Quien escribe la suite garantiza que los datos representan esos escenarios y
que ambos usan el mismo formulario. Para `c01-c02-mensajes.jsonl` la comparación es
`C01` paso 5 frente a `C02` paso 5 (ver `contratos/ejemplos/suites/login.yaml`); la prueba
produce `NO_CUMPLE` por F5.
La traza corregida con el mismo mensaje en ambos casos no activa el oráculo.

Cada caso debe pertenecer a la suite y tener una sola traza y un único inicio del paso de envío.
Solo se comparan diálogos del propio caso y paso entre `PASO_INICIO` con `PULSAR` y `PASO_FIN`
con `OK`. Se descartan intentos con sesión activa, respuestas sin texto, envíos incompletos,
acciones intercaladas, reintentos y diálogos del envío que llegan después de su finalización.
Compara contenido, cantidad y orden de los textos, omitiendo solo espacios exteriores;
no compara títulos, opciones, tipos de diálogo ni tiempos.

Las diferencias producen un hallazgo `PROBABLE`, sin copiar mensajes ni credenciales.
La explicación identifica los dos casos; la evidencia lista primero las secuencias de diálogos
del usuario inexistente y luego las de contraseña incorrecta. Sin configuración o evidencia
suficiente no hay hallazgos: el `CUMPLE` del evaluador existente no acredita entonces ausencia
de enumeración. No se infieren escenarios desde ids,
descripciones, nombres de usuario ni frases propias de una aplicación.

## Credenciales débiles y bloqueo de login (#44)

`OraculoCredencialesDebiles` (`CREDENCIALES-DEBILES`, CWE-521) y `OraculoSinBloqueo`
(`SIN-BLOQUEO`, CWE-307) se registran por SPI y se evalúan al terminar el caso.
Leen la sección `autenticacion` del caso (`Caso.autenticacion()`, contratos v1.2), con:

- `intentos`: lista ordenada de `IntentoLogin(pasoUsuario, pasoContrasena, pasoEnvio, usuario,
  contrasena, debil)`. Los valores ya deben estar materializados; pueden estar vacíos.
- `fallosPermitidos`: N rechazos consecutivos antes de exigir protección.
- `retardoMinimoMs`: milisegundos considerados protección desde el último rechazo.
- `rechazo` y `bloqueo`: listas no vacías de `Senal`, con igualdades sobre datos de eventos.
  Quien escribe la suite define su significado para la aplicación.

El rastreador exige dos `LLENAR` de campos distintos con los valores declarados y sus finales
`OK`, sin sobrescrituras, sesión previa ni envíos intermedios. El envío debe ser un `PULSAR`
único con final `OK`. Solo atribuye respuestas al mismo caso y paso, antes de la siguiente
acción; descarta respuestas tardías o contradictorias. Un `OK` o un rol no prueban
autenticación: debe observarse `SESION` con `activa=true` o una señal de `aceptacion` de la
política (contratos v1.9). El motor solo emite `SESION` tras el login de un rol, así que un caso
que escribe las credenciales por su cuenta declara la señal que la app da al aceptarlas, por
ejemplo `{tipo: VENTANA_ABIERTA, campos: {titulo: Menú administrador}}`. Si un `SESION` aporta
`usuario`, debe coincidir exactamente con el payload.

La aceptación de un payload declarado débil produce un hallazgo `CONFIRMADO`. Las trazas de
F1 prueban `soporte` / `soporte123` aceptado y rechazado; esas credenciales no están fijadas
en el código del oráculo. La declaración `debil` procede de la biblioteca o política del
llamador; no se infiere fortaleza ni se leen los payloads de `opsec-ataques`.

`SIN-BLOQUEO` requiere N rechazos observados seguidos del mismo usuario y una aceptación
posterior antes del retardo mínimo, sin bloqueo observado. Produce un hallazgo `PROBABLE`.
Un cambio de usuario, intento incompleto, bloqueo, sesión o reinicio intermedio, envío no
declarado, intervalo al menos igual al umbral o tiempos no monótonos rompen la serie.
El intervalo se mide desde el rechazo anterior hasta la respuesta siguiente, incluyendo la
escritura y la espera del cliente: puede ocultar una falta de protección, pero no atribuye
una pausa del cliente a un fallo del servidor. La política debe describir el mismo ámbito
de bloqueo sin reinicios que borren su contador. N no se fija en cinco ni se confunde con
`ConfigEjecucion.reintentos`, que repite casos completos.

Los hallazgos solo referencian secuencias; no copian credenciales ni mensajes de la aplicación.
Sin política o evidencia suficiente no hay hallazgos y el `CUMPLE` del evaluador no demuestra
seguridad.

## Contraseñas visibles y cifrado JDBC (#45)

`OraculoContrasenaEnCampoVisible` (`CONTRASENA-EN-CAMPO-VISIBLE`, `CASO`, CWE-549) correlaciona
un `LLENAR` no vacío con su `PASO_FIN` correcto, antes de otra acción, y exige una clase de
componente conocida: `JTextField`, `JTextArea`, `JTextPane` o `JEditorPane`, con nombre corto
o paquete `javax.swing`. Identifica la contraseña por las mismas palabras y reglas de camelCase
de `CONTRASENA-EN-CONSOLA`, o por el paso y valor de contraseña de `PoliticaAutenticacion` (#44).
Un campo de usuario o búsqueda no se clasifica por contener un valor parecido a una contraseña.
El hallazgo es `PROBABLE` y referencia escritura y final sin copiar valores ni localizadores.
Ignora clases desconocidas, escrituras fallidas o vacías y `JPasswordField`. No conoce el carácter
de eco: un `JPasswordField` configurado para mostrar texto requiere más datos del emisor.

`OraculoJdbcSinCifrado` (`JDBC-SIN-CIFRADO`, `EVENTO`, CWE-319) examina `SQL.conexion` de eventos
del propio caso sin error de backend. Produce un hallazgo `PROBABLE` por evento cuando la URL
conocida desactiva TLS o permite texto claro, sin copiar URL, consultas ni credenciales:

- MySQL (`jdbc:mysql://`): `sslMode=DISABLED` o `PREFERRED`, `useSSL=false`, o ausencia de una
  exigencia de TLS. Un `sslMode` explícito prevalece sobre las opciones heredadas. `REQUIRED`,
  `VERIFY_CA` y `VERIFY_IDENTITY` no activan. Sin `sslMode`, `requireSSL=true` o
  `verifyServerCertificate=true` descartan el hallazgo salvo `useSSL=false`.
- PostgreSQL (`jdbc:postgresql://`): `sslmode=disable`, `allow` o `prefer`, o ausencia de
  exigencia de TLS. Un `sslmode` explícito prevalece sobre `ssl`. `require`, `verify-ca`,
  `verify-full` y `ssl=true` o `ssl` sin valor no activan.
- SQL Server (`jdbc:sqlserver://`): solo `encrypt=false` explícito. No infiere un valor
  predeterminado sin conocer la versión del driver.
- H2: `jdbc:h2:tcp://` activa; `jdbc:h2:ssl://` y las URLs locales o en memoria no activan.
  `CIPHER=AES` cifra archivos y no convierte TCP en TLS.

El análisis se limita a esas formas de URL. Se abstiene ante drivers desconocidos, opciones
TLS no reconocidas, parámetros repetidos, escapes inválidos, llaves y formas MySQL de host
con paréntesis. Decodifica los parámetros de consulta MySQL/PostgreSQL y conserva sus nombres
exactos; las claves SQL Server no distinguen mayúsculas. No determina el TLS negociado,
propiedades suministradas aparte ni validación de certificados. Un resultado sin hallazgos
no certifica el canal. La app de práctica usa `JPasswordField` y H2 en memoria y no activa
estos oráculos; las pruebas incluyen trazas positivas y negativas independientes.

La interpretación sigue las referencias oficiales de
[MySQL Connector/J](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html),
[pgJDBC](https://jdbc.postgresql.org/documentation/ssl/),
[SQL Server JDBC](https://learn.microsoft.com/en-us/sql/connect/jdbc/setting-the-connection-properties)
y [H2](https://h2database.github.io/html/features.html).
Ambos oráculos se registran por SPI; el emisor debe aportar la clase de componente y la URL
de conexión. No instrumentan la aplicación ni cambian la integración pendiente del núcleo.

## Rendimiento, robustez y accesibilidad (#47)

`OraculoInterfazCongelada` (`INTERFAZ-CONGELADA`, `EVENTO`, sin CWE) se descubre por SPI.
Exige `TIEMPO.medida=EDT_BLOQUEADO`, una duración entera no negativa y `umbralMs` entero
positivo. Solo activa si la duración supera el umbral; la igualdad no activa. Rechaza cadenas,
fracciones, valores no finitos y números fuera de `long`, sin redondear. Produce un hallazgo
`CONFIRMADO` con la secuencia de la medida. Una respuesta lenta no demuestra bloqueo del EDT;
la ausencia de umbral no se sustituye por un valor supuesto.

Las demás capacidades de la §6.6 se evalúan mediante APIs locales, porque el catálogo y los
eventos todavía no cubren todos sus datos. No se registran por SPI; el llamador debe conservar
sus veredictos completos y obtener observaciones fiables del ámbito que se prueba:

- `EvaluadorTiemposRespuesta.evaluar(repeticiones, casoId, paso, minimoRepeticiones, umbralP95Ms)`
  exige al menos dos repeticiones comparables y una medida `TIEMPO.RESPUESTA_ACCION` por traza
  para el caso y paso elegidos. Devuelve muestra, mediana exacta y p95 por rango más próximo:
  posición `ceil(0,95*n)` en la lista ordenada, empezando en uno. Un p95 superior al umbral
  produce `RESPUESTA-LENTA`, probable. Datos inválidos, insuficientes o ambiguos dejan el
  resultado `NO_CONCLUYENTE`, sin descartar muestras silenciosamente. La evidencia sigue
  el orden de las trazas de repetición, aunque sus secuencias se reinicien.
- `EvaluadorCalidadGui.evaluarLiberacion(esperadas, observadas)` requiere ids estables de
  ventanas que debían liberarse y observaciones finales `Ventana(id, displayable, secuencia)`.
  Una ventana aún displayable produce `VENTANA-NO-LIBERADA`, probable. No equipara ocultación
  o `VENTANA_CERRADA` con `dispose`, ni demuestra una fuga de memoria. Si falta una observación
  esperada, devuelve `NO_CONCLUYENTE`.
- `EvaluadorCalidadGui.evaluarEtiquetas(controles)` recibe una instantánea completa del ámbito.
  Un `Control` interactivo, visible y habilitado sin etiqueta asociada ni nombre accesible
  produce `CONTROL-SIN-ETIQUETA`, probable. El llamador identifica los controles interactivos
  y las asociaciones reales; no se deducen a partir de textos cercanos.
- `EvaluadorCalidadGui.evaluarTeclado(recorrido)` compara el orden real de foco con un orden
  explícito, incluido el cierre de ciclo si se exige, y las activaciones de teclado acreditadas
  con las esperadas. Produce `ORDEN-TABULACION` o `ACCION-TECLADO-NO-ALCANZADA`, probables.
  Un recorrido incompleto es `NO_CONCLUYENTE`. Una acción semántica no demuestra uso con teclado.
- `EvaluadorEscenarioRobustez.evaluar(traza, pasoInicio, pasoFinal, esperado, fallo)` recibe
  señales `Senal` del dominio y pasos sin reintentos ambiguos. Evalúa el intervalo
  desde el primer paso hasta la acción posterior al último, si existe. Conserva excepciones
  sin capturar y cierres inesperados; una señal explícita de fallo produce
  `RESULTADO-ROBUSTEZ-INCORRECTO`, probable. Solo devuelve `CUMPLE` con todas las acciones del
  intervalo terminadas en `OK` y una respuesta controlada del paso final. La falta de evidencia
  o respuestas tardías deja incertidumbre. El llamador acredita el doble clic, cierre o fallo
  inyectado; el evaluador no ejecuta estímulos ni inyecta errores desde el agente.

Sus ids están reservados en el catálogo desde contratos v1.2. Todavía no se registran por SPI:
las observaciones de accesibilidad, teclado, liberación de ventanas y robustez las emitirá el
agente en la v0.5 (el campo `liberada` de `VENTANA_CERRADA` ya existe). Mientras tanto, sus
observaciones de GUI referencian un registro local de evidencia. Los resultados no certifican
accesibilidad completa, ausencia de fugas ni rendimiento estable en otros entornos.

## Evaluación por momento

`OraculoSinSesion` (id `SIN-SESION`, momento `CASO`, CWE-306) detecta operaciones SQL o
Firestore incluidas en `Proyecto.sensibles()` cuyo contexto declara `sesionActiva=false`.
Respeta las listas vacías y compara operaciones sin distinguir mayúsculas. Si SQL no aporta
`operacion`, usa su primera palabra, omitiendo espacios y comentarios iniciales; no analiza
sentencias compuestas ni resuelve escrituras dentro de un `WITH`. En esos casos el emisor debe
aportar `operacion`. No interpreta roles, ventanas ni un inicio de sesión posterior como prueba
de autenticación de una escritura anterior. Ignora eventos de otros casos y errores de backend.

El hallazgo es confirmado cuando SQL informa una cantidad entera positiva de `filasAfectadas`;
sin esa prueba es probable, incluso con cero filas. Firestore produce hallazgos probables porque
su evento no confirma el efecto. Los eventos `ESTADO` no se asocian automáticamente a escrituras.
La evidencia referencia la secuencia de la operación sin copiar consultas, rutas ni valores.
Las pruebas comprueban `n3-local-sin-login.jsonl` (NO_CUMPLE), `a1-admin-elimina.jsonl` (CUMPLE)
y la apertura directa de F3, incluida su denegación corregida. El emisor debe aportar eventos de
backend y un contexto de sesión correcto; el oráculo no instrumenta la aplicación.

`OraculoAutorizacionDiferencial` (id `AUTORIZACION-DIFERENCIAL`, momento `SUITE`, CWE-862)
compara las operaciones observadas en `Contexto.trazasSuite()` con `Proyecto.politica()`.
Una operación se identifica por el título de una `VENTANA_ABIERTA` o por el objetivo `texto=...`
de un `PULSAR` que produce SQL o Firestore sensible en ese mismo paso, antes de `PASO_FIN`
o de la siguiente acción. Compara nombres completos sin distinguir mayúsculas y omitiendo espacios
exteriores; los nombres de rol conservan su escritura exacta. Usa el rol del evento solo si
`sesionActiva=true`; el rol previsto del caso no acredita una sesión.

Una operación reservada a otro rol produce un hallazgo probable; SQL con filas afectadas enteras
positivas en el mismo paso lo confirma. Ignora errores de backend y no vincula escrituras de pasos
posteriores con una ventana anterior. F2 se detecta como probable en N3 al abrir «Eliminar persona»;
A1 admin no lo activa. Un clic terminado en `OK` o un diálogo de denegación no acreditan acceso.
Con política parcial, omite operaciones no declaradas. Sin política, informa candidatos `INFO`
cuando la misma operación aparece en contextos distintos, sin inferir jerarquías ni declarar fallos.
Los candidatos pueden incluir ventanas públicas: requieren revisión y una política explícita.
El evaluador existente devuelve `CUMPLE` si solo hay hallazgos `INFO`; ese resultado no acredita
la autorización de las operaciones cuando falta la política.
La evidencia contiene secuencias del caso identificado en la explicación; no copia consultas ni
valores. Solo considera trazas de casos de la suite y eventos cuyo caso coincide con su traza.
El núcleo debe invocar la evaluación de suite y aportar contextos correctos; el oráculo no
instrumenta la aplicación ni resuelve equivalencias entre títulos y clases de ventanas.

`EvaluadorOraculos` recibe los oráculos registrados. `iniciarCaso(contexto)` crea una sesión
independiente: `registrarEvento(evento)` evalúa los oráculos `EVENTO` con el prefijo observado y
`terminar(motivoIncompleto)` evalúa los de `CASO`. Los veredictos acumulan hallazgos sin repetirlos;
un error de un oráculo queda como motivo no concluyente. `traza()` devuelve una copia inmutable.
Al terminar la suite, `evaluarSuite(Contexto.deSuite(...))` evalúa únicamente los de `SUITE`.
Cada sesión de caso se usa desde un solo hilo y recibe secuencias estrictamente crecientes.

El prefijo conserva la detección de contraseñas obtenidas de `PASO_INICIO`, aunque puede requerir
trabajo cuadrático con trazas largas. El núcleo todavía debe conectar estas llamadas a su ejecución;
esta implementación no modifica `EvaluacionService` ni `EjecucionService`.

## Entrada inválida aceptada (#38)

`OraculoEntradaInvalidaAceptada` (`ENTRADA-INVALIDA-ACEPTADA`, `CASO`, CWE-20) se registra por
SPI y aplica a los casos con sección `validacion` (`Caso.validacion()`, contratos v1.2): paso
`LLENAR` con el valor declarado inválido, paso posterior `PULSAR` que lo envía y señales
explícitas de aceptación y de rechazo. Cada `Senal` combina un tipo de evento con igualdades
sobre sus datos. Las señales deben describir la semántica de la app; un `PASO_FIN` con `OK` no
demuestra aceptación de la entrada.

Sobrescribe `evaluarResultado`: exige que la escritura termine correctamente y considera solo
respuestas del caso y paso de envío, posteriores a este y anteriores a la siguiente acción. La
aceptación produce `NO_CUMPLE` con un hallazgo `PROBABLE`; el rechazo explícito con envío
terminado produce `CUMPLE`. La falta de evidencia produce `NO_CONCLUYENTE`, que el núcleo
conserva con su motivo. No copia el valor probado ni los mensajes de la app al hallazgo. Una
señal de aceptación tardía atribuida al envío, después de comenzar otra acción, también deja el
resultado no concluyente si todavía no se había observado una aceptación dentro del intervalo.

## Generación de validación

`GeneradorValidacion` implementa `GeneradorCasos` para el enfoque `VALIDACION`. El constructor
`GeneradorValidacion(adaptador)` recibe un `AdaptadorValidacion` con formularios y payloads ya cargados:

- `Formulario(ventanaId, base, pasoEnvio, campos)`: caso base con la navegación conocida, valores
  válidos y envío. No admite ataques pendientes de expansión. `pasoEnvio` identifica un `PULSAR`.
- `Campo(ordenPaso, tipo)`: identifica un paso `LLENAR` anterior al envío y su tipo de campo.
- `Payload(id, texto, tiposCampo, usaCanario, oraculos)`: proyección local de una entrada de la
  biblioteca. Los tipos son los nombres de `TipoCampo`, sin importar clases de `opsec-ataques`.

El generador selecciona las ventanas presentes en el mapa y produce una variante por campo y
payload compatible. Conserva los demás valores, pasos y rol del caso base. Sustituye `{canario}`
cuando corresponde, deja `ataques` vacío y combina los ids de oráculos sin repetirlos. Ordena por
id de caso base, orden del campo e id de payload; genera ids y canarios deterministas. El canario
queda en `Caso.canario()` y el origen de la variante en `Caso.extensiones().get("validacion")`.
Un objetivo de campo limita la variación a ese campo; un objetivo de botón de envío incluye todos
los campos del formulario. Omite ventanas ausentes y roles no declarados en el proyecto.

Para la instancia descubierta con `ServiceLoader`, el integrador debe proporcionar una **instancia
Java** de `AdaptadorValidacion` en `Proyecto.extensiones().get("validacion")`. Sin ella devuelve una
lista vacía. Los formularios salen del mapa de la app y los payloads de la biblioteca de ataques:
los arma `GeneracionService` del núcleo, que crea el generador con `GeneradorValidacion(adaptador)`.
Este módulo no descubre campos ni lee la biblioteca. La generación
no ejecuta ni comprueba en la GUI los casos base aportados.

## Proveedor de evaluación (#23)

`ProveedorEvaluacionOraculos` implementa `ProveedorEvaluacion` de dominio y está registrado
en `META-INF/services/io.github.physanto.opsecengine.dominio.extension.ProveedorEvaluacion`.
El consumidor lo descubre con `ServiceLoader` sin importar clases de este módulo. Solo se
registra la fábrica: `EvaluadorOraculos` implementa `Evaluador` y su sesión implementa
`EvaluacionCaso`, conservando los métodos y el tipo de sesión anteriores.

La fábrica recibe los oráculos registrados y una carpeta opcional de reglas. Con null no
lee archivos. Con una carpeta vacía no agrega reglas; una carpeta indicada pero ausente
o ilegible produce `IOException`. Las reglas se cargan en UTF-8 y orden de archivo mediante
`CargadorReglas`; se agregan después de los oráculos Java y se rechazan ids duplicados en
todo el conjunto. Cada llamada copia la colección y devuelve un evaluador nuevo.

La evaluación usa `Oraculo.evaluarResultado`, incluidos sus hallazgos y motivos. Una falta
provisional de evidencia de un oráculo EVENTO se reemplaza por su evaluación más reciente;
un error de ejecución o un id solicitado ausente persisten. Los hallazgos se acumulan sin
repetidos y un fallo confirmado o probable tiene prioridad sobre los motivos no concluyentes.
El motivo de ejecución incompleta se conserva al terminar. El contexto y la secuencia de
cada evento se validan antes de incorporarlo, y el cierre de cada sesión es único.

`ProveedorEvaluacionOraculosTest` verifica el descubrimiento, las reglas de los tres momentos,
la copia de los oráculos, las carpetas vacías o ausentes, los ids duplicados y las reglas
inválidas. `EvaluadorOraculosTest` verifica además los veredictos completos de caso y suite,
la recuperación de falta de evidencia, los errores persistentes y los veredictos nulos.
La conexión de este proveedor a la ejecución del núcleo sigue siendo el paso posterior de #23.

## Reglas YAML

`new CargadorReglas().cargarCarpeta(ruta)` carga los archivos `*.yaml` de una carpeta en orden de
nombre y devuelve una lista de `Oraculo`; `leer(archivo)` carga un solo archivo. Las reglas se
validan con el esquema oficial empaquetado, sin acceso a la red, y rechazan ids reservados,
duplicados y CWE ajenos al catálogo. La lista puede combinarse con los oráculos Java al crear
`EvaluadorOraculos`. No se registra cada regla con `ServiceLoader` ni se cambia la CLI.

`texto_contiene` busca cualquiera de sus fragmentos, distinguiendo mayúsculas, en el campo indicado
o en todos los campos de texto si no hay `campo`. Se combina con `tipo` e `igual_a` mediante AND.
Se produce un hallazgo por evento en `EVENTO`, por caso en `CASO` y por suite en `SUITE` si hay
coincidencias. Un campo ausente no equivale a un valor null. Los archivos inválidos lanzan
`IllegalArgumentException` con el origen y los errores; los fallos de lectura lanzan `IOException`.

### Pendiente para el dueño del módulo (P2)

Ordenado según `PLAN_DE_TRABAJO.md` (sprints 1 a 6):

1. Convertir en oráculos registrados por SPI las APIs locales de calidad de la #47 cuando el
   agente emita sus observaciones (v0.5).
2. Proveedor de IA local opcional (`opsec-ia`, #48, v0.6).

## Dependencias permitidas

- `opsec-dominio`.
- Solo para pruebas: `opsec-soporte-pruebas`.

No puede depender del núcleo, del agente ni del protocolo.

## Pruebas

Desde la raíz del repositorio:

```sh
./mvnw -B -pl opsec-oraculos -am verify
```

En Windows:

```bat
mvnw.cmd -B -pl opsec-oraculos -am verify
```
