# Comandos y permisos

Las declaraciones oficiales están en `src/main/resources/plugin.yml`; el despacho y autocompletado están en `src/main/java/com/corebound/thecore/command/CoreCommand.java`. El permiso `thecore.island` se declara para `/is`; la mayoría de sus subcomandos requieren que el emisor sea jugador y muchos comprueban además permisos internos de isla.

## `/core`

| Sintaxis | Requisito | Función |
|---|---|---|
| `/core reload` | `thecore.admin` | Valida y recarga configuración/idioma/menús/servicios recargables. No recarga `plugins/Corebound/data/*.yml`; cambiar `world.name` exige reinicio. |
| `/core eco <give\|take\|set\|remove> <jugador> <cantidad>` | `thecore.admin` | Modifica el saldo de un jugador. `remove` deja el saldo en cero; `set` acepta cero. |

El comando de consola puede ejecutar `/core reload` y `/core eco`, sujeto al permiso admin; `/is`, `/pay`, `/balance` y `/shop` requieren jugador. Un uso inválido produce el mensaje de uso. Los errores se registran en log y se comunican al emisor.

## `/spawn` y `/setspawn`

| Sintaxis | Requisito | Función |
|---|---|---|
| `/spawn` | `thecore.spawn` (por defecto todos) | Inicia un teletransporte al spawn global configurado, conservando el ángulo guardado. Aplica el warmup de `teleport.warmup-seconds` (0 = instantáneo) con cuenta atrás en la actionbar y se cancela al cambiar de bloque. Avisa si el spawn no está configurado o si su mundo no está cargado. |
| `/setspawn` | `thecore.admin` | Guarda en `config.yml` el mundo, coordenadas y ángulos actuales como spawn global. También actualiza el spawn vanilla del mundo para los respawns. |

El spawn global vive en la sección `spawn:` de `config.yml` y sobrevive a `/core reload` y a los reinicios. Un `world` vacío significa que no está configurado. Es el destino de las primeras conexiones, de las expulsiones de isla (eliminación, cierre, kick o baneo) cuando el jugador no tiene isla propia, y del respawn de jugadores baneados.

## `/tpa`, `/tpaccept`, `/tpdeny` y `/tptoggle`

| Sintaxis | Requisito | Función |
|---|---|---|
| `/tpa <jugador>` | `thecore.tpa` | Envía una solicitud de teletransporte a un jugador conectado. Respeta el toggle del destino y expira a los `tpa.request-seconds` (60 por defecto). Una solicitud pendiente por emisor y destino. |
| `/tpaccept <jugador>` | `thecore.tpa` | Acepta la solicitud pendiente de ese emisor y teletransporta al emisor hasta tu posición actual con el warmup de `teleport.*`. |
| `/tpdeny [jugador]` | `thecore.tpa` | Rechaza la solicitud del emisor indicado. Sin argumento rechaza la única solicitud pendiente; con varias exige el nombre. |
| `/tptoggle` | `thecore.tpa` | Activa o desactiva la recepción de solicitudes. Se guarda en `plugins/Corebound/data/preferences.yml` y solo afecta a recibir solicitudes, no a enviarlas. |

Las solicitudes viven en memoria: no se persisten y se descartan al reiniciar. La expiración avisa a emisor y receptor, igual que aceptar o rechazar. Si el emisor se desconecta, la solicitud y cualquier warmup pendiente se cancelan.

Los teletransportes con espera comparten la sección `teleport:` de `config.yml`:

```yaml
teleport:
  warmup-seconds: 3   # 0 = instantáneo
  cancel-on-move: true
  sounds:              # solo las oye el jugador que se teletransporta
    enabled: true
    start: BLOCK_NOTE_BLOCK_PLING     # al iniciar la espera (warmup > 0)
    success: ENTITY_ENDERMAN_TELEPORT # al completarse
    cancel: BLOCK_NOTE_BLOCK_BASS     # al cancelarse
    volume: 0.8
    pitch: 1.0
tpa:
  request-seconds: 60
```

Durante la espera se muestra una cuenta atrás en la actionbar cada segundo (`teleport-countdown`). Cambiar de bloque o desconectarse cancela el teletransporte; girar la cabeza no cuenta. Un jugador solo puede tener un teletransporte pendiente a la vez. Un sonido inválido cae a su valor por defecto y se avisa una vez en consola. Con `warmup-seconds: 0` solo suena el de éxito.

## `/sethome`, `/home`, `/delhome` y `/homes`

| Sintaxis | Requisito | Función |
|---|---|---|
| `/sethome <nombre>` | `thecore.homes`; estar en una isla existente del mundo de islas | Guarda un home en la posición actual. El nombre admite 1–16 caracteres `[A-Za-z0-9_-]` y no distingue mayúsculas. Si ya existe lo sobrescribe sin gastar capacidad; si es nuevo y se alcanzó el límite responde `sethome-limit-reached`. |
| `/home [nombre]` | `thecore.homes` | Teletransporta al home indicado con el warmup de `teleport.*`. Sin nombre usa el único home; con varios muestra el uso y la lista. |
| `/delhome [nombre]` | `thecore.homes` | Elimina el home indicado. Sin nombre borra el único home existente; con varios exige el nombre. |
| `/homes` | `thecore.homes` | Lista los nombres de tus homes. |

Los homes se persisten en `plugins/Corebound/data/homes.yml`; cada alta o baja escribe el archivo de forma inmediata. Solo se crean sobre una isla existente (`islandService.islandAt`), y el destino guarda mundo, coordenadas y ángulos. Si el mundo del home no está cargado, `/home` avisa con `home-world-missing` y no teletransporta.

### Capacidad comprable

Cada jugador empieza con `homes.default-limit` homes (1 por defecto). La capacidad extra se vende otorgando permisos `thecore.homes.limit.<n>`, con `n` de 2 a `homes.max-limit` (15 por defecto); si el jugador tiene varios, se usa el mayor. Esos permisos no se declaran en `plugin.yml`: los concede la tienda o LuckPerms al comprar. La tabla recomendada por rango está en [Rangos y beneficios](ranks-benefits.md).

```yaml
homes:
  default-limit: 1
  max-limit: 15
```

```text
lp user Steve permission set thecore.homes.limit.3 true   # 3 homes
lp user Steve permission unset thecore.homes.limit.3     # vuelve al límite por defecto
```

`thecore.homes` (por defecto `true`) habilita los cuatro comandos; `/core reload` reaplica `homes.*` sin reiniciar.

## `/shop`, `/pay` y `/balance`

| Sintaxis | Requisito | Función |
|---|---|---|
| `/shop` | Ninguno | Abre la tienda por secciones. El flujo es sección → artículo → cantidad (`-64/-32/-16/-1`, `+1/+16/+32/+64`, compra y cancelar) → compra por stacks de 1 a 9. |
| `/pay <jugador> <cantidad>` | Ninguno | Transfiere dinero de tu saldo a otro jugador conocido. Rechaza autopagos, saldo insuficiente e importes inválidos. |
| `/balance` | Ninguno | Muestra tu propio saldo. |
| `/balance <jugador>` | `thecore.economy.balance.others` o `thecore.admin` | Muestra el saldo de otro jugador. |

Los importes aceptan `1000`, `1000.50`, `1.000,50` y `400,32`. La presentación usa punto para miles y coma para decimales (`1.000,00`); los placeholders compactos usan `1k` y `1M`.

## `/is`

`plugin.yml` declara el árbol general:

```text
/is <create|home|visit|invite|accept|open|close|settings|members|upgrades|top|kick|ban|unban|delete|leave|bypass|chat|perms|transfer|promote|demote|setspawn|rename|bank|essences>
```

| Comando | Argumentos | Permiso interno o condición notable | Resultado |
|---|---|---|---|
| `/is create <nombre>` | Un nombre de 3–16 caracteres `[A-Za-z0-9_]` | `thecore.island`; no tener ya una isla | Crea y asigna isla/esquema. Sin nombre o con argumentos de más muestra `is-create-usage`. |
| `/is home` | Ninguno | Dueño o miembro registrado | Teletransporta a la isla propia. |
| `/is visit <nombre-isla\|dueño>` | Nombre de isla o propietario | Isla abierta, miembro/coop, o bypass; prohibido para baneados | Visita una isla existente. |
| `/is invite <jugador>` | Jugador conectado | `invite` | Envía invitación. |
| `/is accept <invitador>` | Nombre del invitador | Invitación pendiente | Acepta invitación. |
| `/is open` / `/is close` | Ninguno | `open-close` | Abre/cierra visitas; cerrar expulsa visitantes no autorizados. |
| `/is settings` | Ninguno | `settings` | Abre el menú de ajustes. |
| `/is members` | Ninguno | Isla existente (vista para propietario) | Abre lista de miembros. |
| `/is upgrades` | Ninguno | `manage-upgrades` | Abre mejoras de radio, miembros y hoppers. |
| `/is top` | Ninguno | Uso de `/is` | Abre la clasificación por nivel del núcleo, energía, saldo bancario o nivel de isla. En la clasificación de nivel, clic derecho en una entrada muestra el detalle de bloques y datos de la isla. |
| `/is kick <jugador>` | Miembro | `kick-users` | Retira miembro y acceso asociado. |
| `/is ban <jugador>` | Jugador/nombre conocido | `kick-users` | Banea y expulsa si corresponde. |
| `/is unban <jugador>` | Jugador baneado | `kick-users` | Quita el ban. |
| `/is delete` | Ninguno | `delete` | Abre diálogo de confirmación, no borra directamente. |
| `/is leave` | Ninguno | Miembro no propietario | Abandona la isla. |
| `/is bypass` | Ninguno | `thecore.bypass` además del permiso base del comando | Activa/desactiva bypass personal de acceso a islas cerradas. |
| `/is chat` | Ninguno | Miembro/propietario en isla | Alterna chat de isla. |
| `/is perms [jugador]` | Opcional: miembro | `manage-perms` | Gestiona rangos mínimos o permisos individuales. |
| `/is transfer <jugador>` | Miembro | Propietario de la isla | Abre confirmación de transferencia. |
| `/is promote <jugador>` / `/is demote <jugador>` | Miembro | `promote` | Cambia rango según jerarquía. |
| `/is setspawn` | Ninguno | `set-spawn` | Guarda la posición actual como spawn de isla. |
| `/is rename <nombre>` | Nuevo nombre | `rename` | Cambia nombre si es válido y único. |
| `/is bank` | Ninguno | Dueño o miembro; depósito usa `bank-deposit`, retiro usa `bank-withdraw` | Abre el banco compartido de la isla. |
| `/is essences` | Ninguno | Dueño o miembro registrado, sin permiso de construcción | Consulta los cuatro tipos de esencia y los precios de sacrificio actuales de la isla. La Esencia Vegetal también se concede al cosechar drops elegibles de bloques naturales en islas; los bloques colocados por jugadores y las herramientas con Toque de Seda no cuentan. |

Los nombres de permisos internos se representan en `IslandPermission` como `INVITE`, `DELETE`, `RENAME`, `KICK_USERS`, `OPEN_CLOSE`, `PROMOTE`, `SET_SPAWN`, `MANAGE_PERMS`, `SETTINGS`, `MANAGE_UPGRADES`, `BANK_DEPOSIT` y `BANK_WITHDRAW`; las claves visibles/configurables incluyen `manage-perms`, `bank-deposit` y `bank-withdraw`. Los permisos bancarios requieren Administrador por defecto. El propietario conserva controles propios adicionales. La definición de acceso se puede personalizar por rango y override.

## Permisos Bukkit

| Permiso | Predeterminado | Alcance |
|---|---|---|
| `thecore.island` | `true` | Acceso al comando `/is`. |
| `thecore.spawn` | `true` | Acceso al comando `/spawn`. |
| `thecore.tpa` | `true` | Acceso a `/tpa`, `/tpaccept`, `/tpdeny` y `/tptoggle`. |
| `thecore.homes` | `true` | Acceso a `/sethome`, `/home`, `/delhome` y `/homes`. La capacidad extra se concede con `thecore.homes.limit.<n>`. |
| `thecore.admin` | `op` | Acceso administrativo y `/core reload`. |
| `thecore.build` | `false` | Bypass de parte de la protección de construcción/interacción. |
| `thecore.bypass` | `op` | Acceso de visita a islas cerradas cuando el modo bypass está activo. |
| `thecore.economy.balance.others` | `op` | Permite `/balance <jugador>`. |
| `thecore.*` | `false` | Agrupa los permisos hijos declarados en `plugin.yml`. |

Estos permisos no reemplazan `IslandPermission`: el permiso Bukkit habilita la entrada al comando/función global, mientras que los permisos internos determinan qué puede hacer un jugador en una isla concreta.

## Autocompletado y ejemplos

`CoreCommand` sugiere subcomandos de `/is`; jugadores en línea para `invite`, `kick`, `ban` y `unban`; invitadores pendientes para `accept`; y miembros para `transfer`, `promote`, `demote` y `perms`. Para `/core` sugiere `reload`/`eco` a quien tenga permiso; `EconomyCommand` completa `/pay` y `/balance <jugador>`. `TeleportCommand` completa jugadores en línea en `/tpa` (excluyendo al emisor) y emisores con solicitud pendiente en `/tpaccept` y `/tpdeny`; `/tptoggle` no sugiere argumentos. `HomeCommand` completa los nombres existentes en `/home`, `/delhome` y `/sethome` (este último para sobrescribir).

```text
/is create MiIsla
/is invite Steve
/is accept Alex
/is perms Steve
/is transfer Steve
/is setspawn
/tpa Steve
/tpaccept Steve
/sethome base
/home base
/core reload
```

El Core y las estructuras se administran principalmente mediante interacción con sus entidades/menús, no mediante subcomandos `/is`. Véanse [Menús](menus.md) y [Estructuras](structures.md).
