# Menús e interfaces

Las GUI son inventarios cuyo `InventoryHolder` propio conserva el contexto (isla, página o ID de estructura). Los manejadores cancelan clics/arrastres del inventario superior y vuelven a verificar permisos y registros antes de ejecutar cambios. Títulos y mensajes se resuelven con `Messages`; los YAML de `src/main/resources/` aportan layouts/texto cuando existe un archivo dedicado.

## Navegación resumida

```mermaid
flowchart TD
    IS[/is ...] --> ST[Settings / Members / Permissions]
    IS --> TOP[Island Top]
    IS --> UP[Island Upgrades]
    IS --> BANK[Island Bank]
    IS --> ESS[Essence sacrifice values]
    ESS --> ET[Choose essence type]
    ET --> EV[Island-specific material values]
    SHOP[/shop] --> SS[Shop Sections]
    SS --> SI[Section Items]
    SI --> SQ[Quantity]
    SQ --> STK[Stacks 1-9]
    CORE[Interacción con Resonance Core] --> CM[Core Menu]
    CM --> CU[Core Upgrades]
    CM --> AT[Astral Tree]
    CM --> PY[Pylon forge/compra]
    CM --> CD[Compra de condenser]
    CM --> CG[Compra de crop generator]
    CM --> BA[Compra de battery]
    PY --> PM[Pylon Menu al interactuar]
    CD --> DM[Condenser Menu]
    DM --> DR[Condenser Runes]
    CG --> GM[Crop Generator Menu]
    GM --> GR[Crop Generator Runes]
    BA --> BM[Battery Menu]
    BM --> BR[Battery Runes]
    PK[PickaxeService: right-click with pickaxe] --> PKM[Pickaxe Mastery]
    HO[HoeService: right-click with hoe] --> HOM[Hoes Mastery]
```

No hay evidencia de un menú general único `/is`: sus subcomandos abren vistas concretas. El `CoreMenu` es el centro de navegación de la progresión incremental.

## Menús de isla

| Interfaz | Clase / recurso | Cómo se abre | Acciones |
|---|---|---|---|
| Ajustes | `gui/IslandMenuManager.java`; `is/is_settings.yml` | `/is settings` | Alterna PvP, clima/tiempo, explosiones, fluidos, redstone, mobs, spawners y daño según opciones del modelo. Persiste el cambio y refresca el entorno. Requiere `settings`. |
| Miembros | `gui/IslandMenuManager.java`; `is/is_members.yml` | `/is members` | Lista miembros con paginación. El comando requiere tener isla (la interfaz restringe la gestión al propietario cuando corresponde). |
| Permisos | `gui/IslandMenuManager.java`; `is/is_perms.yml` | `/is perms` o `/is perms <jugador>` | Define rango mínimo por permiso o override por miembro; requiere `manage-perms`. |
| Confirmación de borrado | `gui/IslandMenuManager.java` y Dialog API | `/is delete` | Confirmación nativa antes de eliminar la isla; requiere `delete`. |
| Confirmación de transferencia | `gui/IslandMenuManager.java` y Dialog API | `/is transfer <jugador>` | Confirma el cambio de dueño a un miembro válido. |
| Clasificación y nivel de isla | `gui/IslandTopMenu.java`; `is/is_top.yml`; `data/island_levels.yml` | `/is top` | Ordena por nivel de núcleo, energía, saldo bancario o nivel de isla. Clic derecho sobre una isla en el ranking de nivel abre el desglose de bloques colocados, con flecha para regresar. El nivel suma ponderaciones configurables de bloques de carbón, hierro, cobre, diamante, redstone, lapislázuli, oro, amatista y netherite; romperlos resta su contribución. |
| Mejoras de isla | `gui/IslandUpgradeMenu.java`; `config.yml` | `/is upgrades` | Compra niveles de radio, capacidad de miembros o hoppers con esencias; requiere `manage-upgrades`. |
| Banco de isla | `gui/IslandBankMenu.java`; `is/bank.yml` | `/is bank` | Marco exterior de vidrio gris y espacios interiores vacíos; libros en 19–21 y 23–25, lingote de oro en 22 y botón de cierre en 40. Ofrece depósitos/retiros completos, mitad o cantidad personalizada mediante diálogo (muestra el saldo actual); el interés se acredita por ciclos. Requiere `bank-deposit` o `bank-withdraw` para la operación correspondiente. |
| Valores de sacrificio | `gui/EssenceInfoMenu.java`; `gui/essences/*.yml` | `/is essences` | Permite a cualquier dueño o miembro, independientemente de su rango/permisos, consultar los cuatro tipos y los materiales aceptados. La vista paginada muestra valores base, estado oferta/demanda de esa isla, precio actual y fluctuación. |

## Tienda

| Interfaz | Clase / recurso | Cómo se abre | Acciones |
|---|---|---|---|
| Secciones | `economy/ShopMenu.java`; `shop/sections.yml` | `/shop` | Abre en una cuadrícula de 5 filas con marco gris, categorías agrupadas en 20–24 y flecha para cerrar en 40; las ranuras interiores restantes quedan vacías. |
| Artículos | `economy/ShopMenu.java`; `shop/items/<sección>.yml` | Clic en una sección | Lista artículos comprables con precio dinámico; solo permite comprar, no vender. |
| Cantidad | `economy/ShopMenu.java`; `shop/layout.yml` | Clic en un artículo | Controles de cantidad agrupados en 18–26, cancelar/stacks/comprar en 30–32 y marco gris con flecha para cerrar en 49. El lore de compra muestra el total. |
| Stacks | `economy/ShopMenu.java`; `shop/layout.yml` | Botón de stacks | Abre dos filas: la primera muestra el artículo con cantidades de 1–9 stacks y la segunda queda con paneles, excepto la flecha de volver en 13. Cada opción muestra el total antes de comprar. |

## Menús incrementales

| Interfaz | Clase / recurso | Entrada y función |
|---|---|---|
| Core | `incremental/CoreMenu.java`; `core/core_menu.yml` | Clic derecho en su entidad. Abre upgrades/árbol astral, compras y opciones de progresión. El acceso verifica isla y capacidad de construcción. |
| Upgrades del Core | `incremental/CoreUpgradesMenu.java`; `core/core_upgrades.yml` | Acceso desde el menú del Core; mejoras de combo, críticos, capacidad, rendimiento por golpe, pylons y horas offline. |
| Árbol astral | `incremental/AstralTreeMenu.java`; `core/astral_tree.yml` | Desde el Core; compra habilidades con Core Fragments. La mejora está restringida al dueño y requiere el prestigio definido para cada nivel. |
| Pylon | `incremental/PylonMenu.java`; textos localizados | Clic derecho en la entidad del pylon; consulta y mejora tier, gestiona celdas y participa en la forja. |
| Matter Condenser | `incremental/CondenserMenu.java`; `core/condenser.yml` y mensajes | Clic derecho en la entidad; estado, mejora, gestión/pickup cuando las reglas lo permiten y acceso al menú de runas. |
| Runas del condenser | `incremental/CondenserRuneMenu.java`; `core/condenser.yml` | Inserta y recupera runas compatibles en slots desbloqueados por nivel. |
| Crop Generator | `incremental/CropGeneratorMenu.java`; `core/crop_generator.yml` | Clic derecho; estado `ACTIVE`/`IDLE`/`DISABLED`, mejora y acceso a runas. |
| Runas del Crop Generator | `incremental/CropGeneratorRuneMenu.java`; `core/crop_generator.yml` | Inserta/retira runas de cosecha o eficiencia energética. |
| Battery | `incremental/BatteryMenu.java`; textos localizados y `core/battery.yml` | Clic derecho; muestra capacidad y energía, permite transferir energía al Core, mejorar tier y gestionar runas. Tiene vista de runas integrada en `BatteryMenu`. |
| Maestría de pico | `incremental/PickaxeService.java`; `mastery/pickaxes.yml` | Clic derecho con un pico; ofrece mejoras compradas con esencia. |
| Maestría de azada | `incremental/HoeService.java`, `incremental/HoeUpgrade.java`; `mastery/hoes.yml` | Clic derecho con cualquier azada; configura eficiencia de cosecha, reparación, durabilidad, telequinesis y cosecha en área. Cosechar a la izquierda un cultivo maduro lo replanta incluso sin mejoras. |

## Detalles útiles

- Los layouts configurables de `is/` y `core/` se cargan al inicio y se recargan cuando el servicio correspondiente lo implementa.
- Los menús transaccionales vuelven a comprobar la estructura/isla actual al hacer clic; cerrar o conservar un inventario viejo no otorga permisos.
- La capacidad exacta, costos y niveles de desbloqueo dependen de la configuración instalada. Consúltese [Configuración](configuration.md) y [Estructuras](structures.md).
- Los textos de interfaz suelen estar en `lang/EN_en.yml` y `lang/ES_es.yml`, aunque algunos nombres/layouts se definen en los YAML del subsistema.
- [Comandos](commands.md) describe qué comandos abren las interfaces de isla; el Core se abre desde la entidad, no desde un comando.
