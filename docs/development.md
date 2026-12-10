# Desarrollo

## Requisitos del proyecto

- JDK 25; `build.gradle.kts` usa toolchain de Java 25.
- Gradle Wrapper y Gradle Kotlin DSL.
- API de Paper 26.2 (`paper-api:26.2.build.+` en compilación).
- FastAsyncWorldEdit/WorldEdit para el funcionamiento de esquemas `.schem`.
- PlaceholderAPI es opcional; se compila contra ella, pero es `softdepend` en `plugin.yml`.

## Comandos de trabajo

En Windows/PowerShell, desde la raíz:

```powershell
# Suite de pruebas JUnit 5
.\gradlew.bat test

# Pruebas y JAR beta local
.\gradlew.bat test jar "-PpluginVersion=0.1.0-beta.1"

# Servidor Paper local
.\gradlew.bat runServer
```

El JAR se escribe en `build/libs/`. La tarea `runServer` de `build.gradle.kts` configura Paper 26.2 y descarga FAWE y PlaceholderAPI para la instancia de prueba bajo `run/`. Acepte el EULA en `run/eula.txt` si el primer inicio lo solicita. **Estas tareas no se ejecutaron para redactar esta documentación.**

## Mapa del código

| Si se modifica... | Revisar también... |
|---|---|
| `TheCorePlugin` | Ciclo de vida, construcción/repositorios, registro de listeners, reload, PlaceholderAPI y guardado al apagar. |
| `command/CoreCommand.java` / `plugin.yml` | Sintaxis, permisos Bukkit, ejecución y tab-complete. |
| `island/` | Persistencia, permisos/rangos, seguridad, ubicaciones por grid y efectos al entrar. |
| `incremental/` | Servicio, record/repository, item/PDC, eventos y menú/config del sistema. |
| `gui/` | Inventario, holder, controles de clicks, archivos de layout y permisos de isla. |
| `src/main/resources/*.yml` | Copia inicial de recursos; verificar también los archivos instalados y defaults que carga cada servicio. |
| `lang/EN_en.yml`, `lang/ES_es.yml` | Paridad de claves visibles y traducciones. |

## Convenciones para cambios seguros

1. **Configuración:** añadir defaults razonables al YAML correcto; usar el patrón `ConfigFiles.load(...)` y validar límites/enum/materiales antes de adoptar valores.
2. **Recarga:** si una opción debe recargarse, conectar `reload()` del servicio o menú en `TheCorePlugin.reloadConfigurations()`. No confundir configuración con `data/*.yml`.
3. **Estado:** al añadir campos a records persistidos, usar defaults de lectura que mantengan compatibilidad y planear una migración no destructiva.
4. **Persistencia:** preservar snapshot, versiones/escrituras y `flush()`/`shutdown()` al apagar; registrar errores de I/O.
5. **Hilos:** ejecutar operaciones de entidad/región/mundo mediante el scheduler de Paper apropiado. Los schematics FAWE se procesan asincrónicamente.
6. **Interfaz:** cada GUI debe identificar su `InventoryHolder`, cancelar movimientos no permitidos y volver a validar contexto/permisos antes de cambiar el estado.
7. **Mensajes:** usar `Messages`; actualizar inglés y español y `config-translations` cuando aplique. MiniMessage es el formato preferido; mantener compatibilidad necesaria con colores heredados.
8. **Protección:** conservar validaciones de dueño/miembro, permiso, border, acceso a islas cerradas, ban y operaciones de borrado/teletransporte.
9. **Pruebas:** cubrir lógica pura (grid, records, cálculos, parsing, permisos) con pruebas unitarias, sin presuponer bootstrap de servidor salvo que se añada explícitamente.

## Pruebas existentes

Las pruebas viven en `src/test/java/com/corebound/thecore/`. Hay cobertura de grid/datos/repositorio de islas, records y repositorios incrementales, mensajes, configuración, formato de energía y tonos Shepard. JUnit 5 se activa en `build.gradle.kts`. La suite ordinaria es `test`; no levanta por sí sola un servidor Paper completo.

## Diagnóstico local

- Para problemas de creación de isla, revisar el log, disponibilidad FAWE, configuración de `world.default-schematic`, existencia del archivo en `plugins/Corebound/schematics/` y permisos del filesystem.
- Para fallos de reload, comprobar YAML, idioma, spacing y que no se intentó cambiar `world.name`.
- La carpeta `run/` pertenece al entorno local; sus datos no son valores canónicos de documentación ni deben copiarse a producción como configuración.
- Los archivos `plugins/Corebound/data/*.yml` son estado real. Respaldarlos antes de inspección manual o cambio.

## Documentación relacionada

- [Arquitectura](architecture.md)
- [Configuración](configuration.md)
- [Comandos](commands.md)
