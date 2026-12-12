# Modelos y assets

Esta carpeta es el índice de documentación de assets/modelos del proyecto. La lógica del plugin se encuentra en `src/main/java/com/corebound/thecore/`; este índice no declara que un modelo externo esté integrado en el juego.

## Índice

- [`matter_condenser/`](matter_condenser/) — documentación asignada a otro agente. Esta tarea no crea, revisa ni modifica archivos dentro de esa subcarpeta.
- [`matter_condenser_solar_forge/`](matter_condenser_solar_forge/) — skin cosmética **Solar Forge** en formato Java Block/Item (`matter_condenser_solar_forge.bbmodel`, `.json` y textura `64×64` `.png`) para el Condensador de Materia.
- [`pylon_astral_conduit/`](pylon_astral_conduit/) — skin cosmética **Astral Conduit** en formato Java Block/Item (`pylon_astral_conduit.bbmodel`, `.json` y textura `64×64` `.png`) para el Pilón de Resonancia.
- [`resonance_core/`](resonance_core/) — modelo **Resonance Core** en formato Java Block/Item (`resonance_core.bbmodel`, `.json` y textura `64×64` `.png`) para el Núcleo de Resonancia.

## Cómo documentar un asset nuevo

Indicar de forma verificable:

- propósito y nombre de archivo;
- escala/resolución y paleta;
- silueta y variantes visuales;
- animaciones/estados, si existen;
- ruta del asset y punto de integración con el plugin;
- dependencias o pasos necesarios para cargarlo en juego.

No afirmar que un asset existe, se muestra o está integrado sin comprobar el archivo y la ruta real de carga.
