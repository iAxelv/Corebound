# Glosario

| Término (inglés/código) | Español recomendado | Significado en Corebound |
|---|---|---|
| Island | Isla | Unidad de espacio y propiedad de juego en el mundo vacío. |
| Island index | Índice de isla | Identificador de posición lógica en la espiral `IslandGrid`; se vincula a registros y estructuras. |
| Owner | Propietario / dueño | Jugador propietario con controles de gestión reservados. |
| Member | Miembro | Jugador registrado en otra isla, con rango/permisos. |
| Coop / trusted member | Coop / miembro de confianza | Acceso de confianza diferenciado de miembro; checks concretos dependen del contexto. |
| Resonance Core / Core | Núcleo de resonancia / Core | Estructura golpeable que genera y almacena energía, origen de progresión. |
| Energy | Energía | Recurso producido por golpes y sistemas pasivos, gastado en mejoras/operaciones. |
| Combo | Combo | Cadena temporal de golpes que afecta la producción/feedback del Core. |
| Shepard scale / Shepard tone | Escala/tono Shepard (aproximado) | Efecto sonoro ascendente que reinicia periódicamente su fase; configura `sound.shepard` en `core/core.yml`. |
| Overcharge | Sobrecarga | Mejora vinculada al comportamiento/límite del combo. |
| Critical Hit | Golpe crítico | Golpe con resultado de energía multiplicado cuando se activa la probabilidad configurada/mejorada. |
| Core Capacity | Capacidad del Core | Límite de energía almacenable por el Core. |
| Hit Yield | Rendimiento por golpe | Mejora de energía producida mediante golpes. |
| Pylon Resonance | Resonancia de pylons | Mejora de la producción de energía de pylons. |
| Offline Storage | Almacenamiento offline | Mejora que interviene en el límite de operación offline de baterías. |
| Pylon | Pylon / pilón | Estructura que produce pulsos pasivos de energía para el Core. |
| Cell | Celda | Ítem instalable en pylon: `FIRE`, `LIGHTNING`, `VOID` o `ENERGY`. |
| Rune | Runa | Ítem de dispositivo para condenser, crop generator o battery; tipo compatible específico. |
| Matter Condenser | Condensador de materia | Estructura que puede convertir resultados `COBBLESTONE`/`STONE` en mineral según coste, nivel y configuración. |
| Crop Generator / Crop Catalyst | Generador / catalizador de cultivos | Estructura que produce intentos de crecimiento en pulsos. |
| Battery | Batería | Almacena energía y participa en transferencia/excedentes y producción offline. |
| Essence | Esencia | Recurso obtenido al sacrificar materiales y usado por mejoras. |
| Mineral Essence | Esencia mineral | Balance asociado a los materiales configurados en la categoría `ores`. |
| Vegetal Essence | Esencia vegetal | Balance asociado a los materiales configurados en `vegetals`; también puede otorgarse por drops elegibles de cosechas naturales en islas. |
| Pickaxe Mastery | Maestría de pico | Mejoras del pico compradas con esencia y ligadas al ítem. |
| Hoe Mastery | Maestría de azada | Mejoras de cosecha ligadas por PDC a cualquier azada; cosecha cultivos maduros, replanta y puede ampliar el área. [`HoeService.java`](../src/main/java/com/corebound/thecore/incremental/HoeService.java), [`HoeUpgrade.java`](../src/main/java/com/corebound/thecore/incremental/HoeUpgrade.java), [`mastery/hoes.yml`](../src/main/resources/mastery/hoes.yml). |
| Fracture / Dimensional Fracture | Fractura / fractura dimensional | Reinicio de progreso del Core al nivel requerido, que concede progreso de prestigio. |
| Prestige | Prestigio | Número de fracturas y base de requisitos/bonus persistentes. |
| Core Fragments | Fragmentos de Core | Moneda de habilidades del árbol astral. |
| Astral Tree / Astral Fracture Tree | Árbol astral / árbol de fractura astral | Mejoras permanentes compradas con fragmentos y requisitos de prestigio. |
| Astral Resonance | Resonancia astral | Habilidad astral relacionada con energía por golpe. |
| Pylon Attunement | Sintonización de pylons | Habilidad astral relacionada con producción de pylons. |
| Spawn | Punto de aparición | Posición de teletransporte a la isla configurada por defecto o con `/is setspawn`. |
| Bypass | Bypass | Excepción de acceso/protección sujeta a permisos y al contexto de uso. |
| FAWE / WorldEdit | FAWE / WorldEdit | API y plugin usados en el pegado de archivos `.schem`. |
| PlaceholderAPI | PlaceholderAPI | Integración opcional que expone placeholders de la expansión `thecore`. |
| PDC | Persistent Data Container | Metadata de Bukkit usada para identificar ítems/entidades especiales y sus datos. |
| `flush()` | Vaciado/guardado inmediato | Escritura explícita de snapshot, especialmente importante al apagar. |

Véanse también [Visión general](overview.md), [Estructuras](structures.md) y [Arquitectura](architecture.md).
