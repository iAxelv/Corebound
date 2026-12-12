# Documentación de Corebound

Documentación funcional y técnica del plugin **Corebound**, un modo incremental de islas para Paper. El texto está en español; se conservan en inglés los nombres exactos de clases, rutas, comandos, claves y conceptos del juego para poder localizarlos en el repositorio.

## Índice

| Documento | Contenido |
|---|---|
| [Visión general](overview.md) | Propósito, ciclo de juego, etapas de progreso e integraciones. |
| [Arquitectura](architecture.md) | Paquetes, composición en `TheCorePlugin`, persistencia, schedulers y recarga. |
| [Menús](menus.md) | GUI de islas y sistemas incrementales, entradas y acciones. |
| [Convenciones de tools](tool-ui-conventions.md) | Estilo común de tooltips, GUI de mejoras, efectos activos y traducciones para herramientas actuales y futuras. |
| [Estructuras y sistemas](structures.md) | Resonance Core, pylons, runas/celdas, Matter Condenser, cultivos, baterías y árbol astral. |
| [Configuración](configuration.md) | Recursos predeterminados, archivos de datos, claves y restricciones. |
| [Comandos](commands.md) | Sintaxis y permisos de `/is`, `/clan` y `/core`. |
| [Clanes](clans.md) | Comandos, rangos, puntos, niveles, alianzas, PvP y placeholders de clanes. |
| [Rangos y beneficios](ranks-benefits.md) | Orden de rangos, permisos reales, capacidad de homes y qué se puede vender (y qué no). |
| [Desarrollo](development.md) | Requisitos, compilación, pruebas, servidor local y pautas de cambio. |
| [Modelos](models/README.md) | Índice de documentación de assets/modelos. |
| [Glosario](glossary.md) | Vocabulario inglés/español del juego y del código. |

## Referencias rápidas

- Clase principal: `src/main/java/com/corebound/thecore/TheCorePlugin.java`.
- Descriptor Bukkit: `src/main/resources/plugin.yml`.
- Recursos empaquetados: `src/main/resources/`.
- Persistencia de ejecución: `plugins/Corebound/data/*.yml`; no es configuración recargable.
- Dependencia obligatoria: FastAsyncWorldEdit; integración opcional: PlaceholderAPI.

> Los valores, opciones de interfaz y reglas descritas corresponden a los valores predeterminados y al código actual del repositorio. Los administradores pueden cambiar parte de ellos en los YAML instalados. Las notas marcadas como **Por verificar** evitan presentar una inferencia como contrato estable.
