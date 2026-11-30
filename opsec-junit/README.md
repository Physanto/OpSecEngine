# opsec-junit

Extensión de JUnit (Jupiter 5 o posterior) para escribir casos del motor como pruebas JUnit: la anotación `@PruebaSwing` y una API fluida que construye los pasos. Es una presentación: solo habla con los servicios del núcleo.

- **Dueño:** líder (L).
- **Paquete raíz:** `io.github.physanto.opsecengine.junit`

## Uso

```java
@PruebaSwing(proyecto = "pruebas/proyecto.yaml")
class InicioSesionTest {

    @Test
    void elUsuarioLlegaComoParametro(MotorSwing motor) {
        motor.caso("LOGIN-SQLI")
                .pulsar("Avanzar")
                .pulsar("Nube")
                .llenar("Usuario", "Admin' -- {canario}")
                .llenar("Contraseña", "Prueba#2026")
                .pulsar("Iniciar Sesion")
                .oraculos("SQLI-CANARIO")
                .ejecutar()
                .debeCumplir();
    }
}
```

- `@PruebaSwing` carga el `proyecto.yaml` (ruta relativa a la carpeta de trabajo de las pruebas; con Maven, la del módulo) una vez por clase, y cada método de prueba puede recibir un `MotorSwing`. Sin pantalla, las pruebas de la clase se omiten.
- `MotorSwing.caso(id)` devuelve un `CasoSwing`. Sus métodos son `pulsar`, `llenar`, `seleccionar`, `marcar`, `esperar` (un componente o un tiempo), `capturar` y `paso` para cualquier acción y localizador. Además están `comoRol` (inicia sesión antes con los pasos de login del proyecto), `oraculos`, `canario` y `fallos`. Los textos localizan el componente igual que el formato de suites YAML: primero por la etiqueta y luego por el texto.
- `ejecutar()` corre el caso en una sesión nueva de la aplicación, con el agente, y evalúa la traza con los oráculos implícitos y los pedidos. Devuelve un `ResultadoPrueba` con `estado()`, `hallazgos()`, `oraculos()` y `traza()`, y con dos aserciones:
  - `debeCumplir()` falla si el veredicto no es `CUMPLE`.
  - `debeIncumplir(ids...)` falla si el veredicto no es `NO_CUMPLE` o si alguno de esos oráculos no tiene hallazgos.

  El mensaje de error trae el motivo y los hallazgos.
- `construir()` devuelve el `Caso` del dominio sin ejecutarlo.

Atributos opcionales de `@PruebaSwing`:

| Atributo | Por defecto | Qué hace |
|---|---|---|
| `agente` | vacío | Jar del agente. Si está vacío se usa la propiedad del sistema `opsec.agente.jar` y, si tampoco está, el agente que trae esta extensión como recurso. |
| `resultados` | `target/opsec` | Carpeta de la salida de la aplicación y las capturas; dentro se crea una subcarpeta por clase. |
| `modo` | `EVENTOS` | Modo de las acciones (`SEMANTICO`, `EVENTOS`, `ROBOT`). |
| `esperaPasoMs` | `10000` | Espera máxima por paso; el primero incluye el arranque de la aplicación. |
| `oculto` | `false` | Modo oculto: la aplicación no toma el foco del escritorio. |

Los oráculos llegan como dependencia de tiempo de ejecución (`opsec-oraculos`) y el núcleo los descubre con `ServiceLoader`.

## Ejemplo con la app de práctica

`InicioSesionVulnerableIT` e `InicioSesionCorregidaIT` usan los proyectos de `demo/sec-001`:

- Con la app vulnerable, un inicio de sesión válido da `NO_CUMPLE` por `CONTRASENA-EN-CONSOLA` (F6), y un usuario con canario da `NO_CUMPLE` por `SQLI-CANARIO` (F4).
- Con la app corregida, los dos casos cumplen.

No indican el agente, así que prueban también el agente incluido.

## Dependencias permitidas

- `opsec-nucleo` (y a través de él `opsec-dominio`).
- `junit-jupiter-api`.
- `opsec-oraculos`, solo en tiempo de ejecución.
- Para pruebas: el jar del agente y la app de práctica (solo ordenan el reactor), JUnit y AssertJ.

## Pruebas

Desde la raíz del repositorio:

```sh
./mvnw -B -pl opsec-junit -am verify
```

En Windows:

```bat
mvnw.cmd -B -pl opsec-junit -am verify
```
