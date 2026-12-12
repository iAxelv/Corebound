# Convenciones de presentación de tools

Este documento define una presentación común para las herramientas con mejoras de Corebound. Se usa como referencia al ajustar las azadas y los picos, y al añadir futuras herramientas.

## Tooltip de la herramienta

El tooltip mantiene el nombre y la información vanilla del objeto. Corebound agrega el resumen de mejoras al lore sin reemplazar el lore base:

1. El separador configurado en `menu.active-header` aparece antes del listado de mejoras activas y nuevamente antes de sus descripciones.
2. Cada mejora con nivel mayor que cero muestra `menu.active-line` con su nombre y nivel máximo; todas las mejoras se agrupan antes de las descripciones.
3. Las líneas configuradas en `items.<mejora>.active-description` se agrupan después del segundo separador, describiendo los efectos activos y sus valores actuales.
4. Las líneas de descripción usan la paleta Flora: etiquetas en `<#CACACA>`, texto en `<#F2F2F2>` y valores importantes en `<#FFC352>`. El nombre del nivel usa `<#CACACA>` + `<#FF9100>`. No se usan colores con nombre (`<gray>`, `<green>`, `<yellow>`, etc.).

Paleta Flora completa: primario `<#FF3D00>`, secundario `<#FF9100>`, oro `<#FFC352>`, peligro `<#FF5555>`, blanco `<#F2F2F2>`, muted `<#CACACA>`, etiqueta `<#555555>` y CTA `<#FCE83F>`. Los mensajes al jugador siguen la anatomía `" <icono> <gradient:...>Frase corta</gradient> <#F2F2F2>Explicación."` (✔ éxito, ✘ error, ⚠ aviso, ℹ info).

`active-description` siempre es una lista para permitir una o varias líneas. Los placeholders disponibles dependen del servicio que calcula la mejora: actualmente el pico ofrece `%level%`, `%max%` y `%chance%`; la azada ofrece `%level%`, `%max%`, `%chance%` y `%area%`. Si una mejora introduce otro valor dinámico, el servicio debe calcularlo y añadirlo al contexto antes de usarlo en el lore.

Ejemplo:

```yaml
items:
  extra-drop:
    active-description:
      - "<#CACACA>Chance to duplicate block drops: <#FFC352>%chance%%"
```

Al refrescar el lore, el servicio debe conservar las líneas base y reemplazar su propio resumen, no volver a agregarlo al final. Las mejoras vanilla mantienen sus efectos reales; una mejora personalizada no debe recibir un encantamiento vanilla ficticio solo para cambiar su apariencia. Si requiere brillo visual, debe usar un override de glint condicionado a que la mejora esté activa.

## GUI de mejoras

- Usa seis filas y un borde decorativo configurable mediante `menu.panel`.
- Reserva la ranura 49 para una flecha (`ARROW`) con nombre de cierre localizado.
- Ubica los ítems de mejora mediante `items.<mejora>.slot`; no reutilices una ranura ocupada por el botón de cierre.
- Mantén iguales entre herramientas el título, el borde, el botón de cierre y el formato de los nombres/lore. Los materiales de panel pueden variar como acento visual si el diseño lo requiere.
- El lore de cada mejora en el menú explica el costo y el efecto antes de comprarla; el `active-description` del objeto resume el efecto que ya está activo.

## Traducciones

Los textos predeterminados de maestrías se escriben en inglés en `mastery/*.yml` (armadura: `mastery/armor/{helmet,chestplate,leggings,boots}.yml`). Toda línea nueva debe tener su traducción en `config-translations` de `lang/ES_es.yml`; mantener el inglés como texto fuente para `EN_en`. Preservar placeholders y etiquetas MiniMessage en ambas versiones.

## Al añadir otra herramienta

1. Implementa sus mejoras y cálculos en su servicio, sin duplicar la lógica de otra herramienta.
2. Añade `active-description` a cada mejora que deba aparecer en el tooltip y proporciona los placeholders dinámicos que use.
3. Aplica el resumen al comprar una mejora y al refrescar una herramienta que ya tenga niveles, de forma idempotente.
4. Mantén el formato común del tooltip y la GUI, y localiza todos los textos.
5. Valida con `.\gradlew.bat test` y revisa una herramienta con mejoras activas y otra sin mejoras.

## Implementaciones de referencia

- [PickaxeService](../src/main/java/com/corebound/thecore/incremental/PickaxeService.java) y [pickaxes.yml](../src/main/resources/mastery/pickaxes.yml)
- [HoeService](../src/main/java/com/corebound/thecore/incremental/HoeService.java) y [hoes.yml](../src/main/resources/mastery/hoes.yml)
- Armadura: [ArmorMasteryService](../src/main/java/com/corebound/thecore/incremental/ArmorMasteryService.java) carga un archivo separado por pieza desde [mastery/armor](../src/main/resources/mastery/armor/)
