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
| `/spawn` | `thecore.spawn` (por defecto todos) | Teletransporta al spawn global configurado, conservando el ángulo guardado. Avisa si el spawn no está configurado, si su mundo no está cargado o si el teletransporte falla. |
| `/setspawn` | `thecore.admin` | Guarda en `config.yml` el mundo, coordenadas y ángulos actuales como spawn global. También actualiza el spawn vanilla del mundo para los respawns. |

El spawn global vive en la sección `spawn:` de `config.yml` y sobrevive a `/core reload` y a los reinicios. Un `world` vacío significa que no está configurado. Es el destino de las primeras conexiones, de las expulsiones de isla (eliminación, cierre, kick o baneo) cuando el jugador no tiene isla propia, y del respawn de jugadores baneados.

## `/shop`, `/pay` y `/balance`

| Sintaxis | Requisito | Función |
|---|---|---|
| `/shop` | Ninguno | Abre la tienda por secciones. El flujo es sección → artículo → cantidad (`-64/-32/-16/-1`, `+1/+16/+32/+64`, compra y cancelar) → compra por stacks de 1 a 9. |
| `/pay <jugador> <cantidad>` | Ninguno | Transfiere puntos de tu saldo a otro jugador conocido. Rechaza autopagos, saldo insuficiente e importes inválidos. |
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
| `/is create <nombre>` | Un nombre de 3–16 caracteres `[A-Za-z0-9_]` | `thecore.island`; no tener ya una isla | Crea y asigna isla/esquema. |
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
| `thecore.admin` | `op` | Acceso administrativo y `/core reload`. |
| `thecore.build` | `false` | Bypass de parte de la protección de construcción/interacción. |
| `thecore.bypass` | `op` | Acceso de visita a islas cerradas cuando el modo bypass está activo. |
| `thecore.economy.balance.others` | `op` | Permite `/balance <jugador>`. |
| `thecore.*` | `false` | Agrupa los permisos hijos declarados en `plugin.yml`. |

Estos permisos no reemplazan `IslandPermission`: el permiso Bukkit habilita la entrada al comando/función global, mientras que los permisos internos determinan qué puede hacer un jugador en una isla concreta.

## Autocompletado y ejemplos

`CoreCommand` sugiere subcomandos de `/is`; jugadores en línea para `invite`, `kick`, `ban` y `unban`; invitadores pendientes para `accept`; y miembros para `transfer`, `promote`, `demote` y `perms`. Para `/core` sugiere `reload`/`eco` a quien tenga permiso; `EconomyCommand` completa `/pay` y `/balance <jugador>`.

```text
/is create MiIsla
/is invite Steve
/is accept Alex
/is perms Steve
/is transfer Steve
/is setspawn
/core reload
```

El Core y las estructuras se administran principalmente mediante interacción con sus entidades/menús, no mediante subcomandos `/is`. Véanse [Menús](menus.md) y [Estructuras](structures.md).
