# opsec-verificacion

Pruebas que hacen fallar el build si se rompe un contrato, y pruebas de aceptación que unen varios módulos. No contiene clases principales: todo su código está en `src/test/java`.

- `ReglasDependenciaTest`: reglas de dependencia entre módulos, con ArchUnit.
- `EsquemasTest`: los esquemas de `contratos/esquemas/` son JSON Schema 2020-12 válidos, sus valores enumerados coinciden con el dominio y rechazan los errores típicos.
- `EjemplosTest`: cada archivo de `contratos/ejemplos/` cumple su esquema y sus referencias (roles, oráculos, ataques, CWE, campos de eventos) existen.
- `TrazasSoporteTest`: las trazas de ejemplo de `opsec-soporte-pruebas` cumplen el esquema de línea de traza y el catálogo de eventos.
- `GeneracionValidacionTest` (#26): con la biblioteca de payloads real, el mapa de la app de práctica y el flujo conocido de su inicio de sesión, `GeneracionService` produce con el `GeneradorValidacion` real (descubierto por `ServiceLoader`) un caso por cada payload compatible con cada campo, y la suite se guarda y se vuelve a leer válida.
- `RecetaValidacion`: la receta para quien llame a la generación (la CLI): el núcleo no depende de `opsec-oraculos` ni de `opsec-ataques`, así que quien conoce los tres módulos convierte la biblioteca en un `AdaptadorValidacion` y lo entrega al proyecto en `extensiones.validacion`.
- `GeneracionValidacionIT` (#26, prueba de integración): genera los casos de inyección SQL, los guarda, los vuelve a leer y los ejecuta con el agente real contra la app de práctica de `demo/sec-001`. Con la app vulnerable todos dan `NO_CUMPLE` por `SQLI-CANARIO` (F4) y con la corregida todos dan `CUMPLE`. Se omite sin pantalla.
- `CatalogosTest`: los catálogos de `contratos/catalogos/` se leen sin errores y coinciden con el dominio (`TipoEvento`, `Accion`, `ModoAccion`, `Momento`) y con el protocolo (`CodigoResultado`).

- **Dueño:** líder (L).
- **Paquete raíz:** `io.github.physanto.opsecengine.verificacion`

## Dependencias permitidas

- Todos los módulos del motor, solo con `<scope>test</scope>`.
- ArchUnit (`archunit-junit5`), solo para pruebas.
- `json-schema-validator` y Jackson (`jackson-databind`, `jackson-dataformat-yaml`), solo para pruebas.

La app de práctica y el jar del agente (clasificador `agente`) solo ordenan el reactor y se pasan a las pruebas de integración; no entran en el classpath de pruebas.

## Pruebas

Desde la raíz del repositorio:

```sh
./mvnw -B -pl opsec-verificacion -am verify
```

En Windows:

```bat
mvnw.cmd -B -pl opsec-verificacion -am verify
```
