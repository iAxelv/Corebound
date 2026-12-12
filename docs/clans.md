# Clanes

Las declaraciones oficiales están en `src/main/resources/plugin.yml`; el despacho y autocompletado están en `src/main/java/com/corebound/thecore/command/ClanCommand.java`, y la lógica en `src/main/java/com/corebound/thecore/clan/ClanService.java`. Un clan agrupa jugadores con rangos internos, suma puntos por bajas PvP, sube de nivel con `/clan rankup`, puede formar alianzas con otros clanes y dispone de chat privado.

## `/clan`

El comando requiere el permiso Bukkit `thecore.clan` (por defecto `true`) y solo puede ejecutarlo un jugador; sin argumentos muestra el uso.

| Sintaxis | Rango mínimo requerido | Función |
|---|---|---|
| `/clan create <nombre>` | Cualquiera sin clan | Crea el clan con nivel 0 y 0 puntos. El nombre admite hasta 12 caracteres `[A-Za-z0-9_]` (`clans.name-max-length`) y debe ser único. El creador queda como Líder. |
| `/clan delete` | Líder | Abre un diálogo de confirmación (como `/is delete`); al confirmar, borra el clan y expulsa a todos sus miembros. |
| `/clan invite <jugador>` | Moderador | Envía una invitación a un jugador conectado sin clan, si el clan no alcanzó su capacidad. |
| `/clan kick <jugador>` | Moderador | Expulsa a un miembro de rango inferior al tuyo. |
| `/clan chat` | Miembro | Alterna el chat de clan: tus mensajes pasan a ser privados para los miembros en línea. |
| `/clan promote <jugador>` / `/clan demote <jugador>` | Administrador | Sube/baja un rango a un miembro de rango inferior. `promote` llega hasta Administrador; el Líder solo cambia con `/clan transfer`. |
| `/clan join <clan>` | Cualquiera con invitación pendiente | Acepta la invitación de ese clan. La invitación caduca a los `clans.invite-seconds` (300 por defecto). |
| `/clan alliance <clan>` | Líder | Envía una solicitud de alianza al clan indicado. |
| `/clan accept <clan>` | Líder | Acepta la solicitud de alianza pendiente de ese clan; la alianza queda formada en ambos clanes. |
| `/clan broke <clan>` | Líder | Rompe la alianza con ese clan; puede ejecutarlo el líder de cualquiera de los dos clanes. |
| `/clan pvp` | Administrador | Alterna el PvP entre miembros del mismo clan. Por defecto desactivado: sin activarlo no podéis dañaros entre vosotros. |
| `/clan pvpalliance <clan>` | Administrador | Alterna el PvP con un clan aliado para ambos clanes a la vez. Por defecto desactivado. |
| `/clan members` | Miembro | Abre la lista paginada de miembros con su rango y fecha de unión. |
| `/clan rename <nombre>` | Administrador | Cambia el nombre del clan si es válido, distinto del actual y único. |
| `/clan leave` | Miembro (salvo el Líder) | Abandona el clan. El Líder debe usar `/clan transfer` o `/clan delete`. |
| `/clan rankup` | Administrador | Gasta los `required-points` del nivel actual y sube de nivel. Si faltan puntos, indica cuántos faltan. |
| `/clan info [clan]` | Miembro (sin argumento) | Abre la ficha del clan: tag, líder, estado de PvP, nivel, miembros, puntos y alianzas. Sin argumento muestra tu clan; con argumento, el clan indicado. |
| `/clan transfer <jugador>` | Líder | Pasa el liderazgo a un miembro de tu clan; el antiguo Líder queda como Administrador. |
| `/clan tag <tag>` | Administrador | Fija el tag visible del clan: 1–4 caracteres visibles (`clans.tag-max-length`), admite códigos `&` y MiniMessage. |

El autocompletado sugiere los subcomandos, jugadores en línea para `invite`, miembros de tu clan para `kick`, `promote`, `demote` y `transfer`, el clan de tu invitación pendiente para `join`, el clan con solicitud pendiente para `accept` y los clanes existentes para `alliance`, `broke` y `pvpalliance`.

## Rangos

| Rango | Qué permite |
|---|---|
| Líder | Todo lo anterior, incluidos `delete`, `alliance`, `accept`, `broke` y `transfer`. Se guarda aparte de la lista de miembros y también cuenta para la capacidad. |
| Administrador | `invite` y `kick` (solo rangos inferiores), `promote`/`demote` (solo rangos inferiores, hasta Administrador), `rename`, `tag`, `pvp`, `pvpalliance` y `rankup`. |
| Moderador | `invite` y `kick` (solo rangos inferiores). |
| Miembro | `chat`, `members`, `info` (tu clan) y `leave`; también puede consultar `info <clan>` de cualquier clan. |

La jerarquía es Líder > Administrador > Moderador > Miembro: nadie puede expulsar ni cambiar el rango de un miembro de igual o mayor rango que el suyo.

## Puntos y niveles

- Todos los clanes empiezan en nivel 0 con 0 puntos.
- Matar a un jugador que no pertenece a tu clan (de otro clan o sin clan) suma al clan del asesino los `points-per-kill` de su nivel. Las bajas dentro del mismo clan nunca puntúan.
- Cuando un clan gana puntos por una baja, cada clan aliado recibe la mitad de esos puntos (0,5 por punto: 1 → 0,5, 2 → 1). El clan aliado de la víctima queda excluido del reparto. Por eso los puntos pueden ser fraccionarios (medios puntos).
- El mismo clan no vuelve a puntuar por matar a la misma víctima durante `clans.kill-blacklist-seconds` (300 segundos por defecto); la lista temporal vive en memoria.
- Cada muerte de un miembro resta 1 punto a su clan.
- Al alcanzar `clans.dissolve-points` (−25 por defecto) el clan se disuelve: se borra el registro, se retiran sus alianzas y se avisa a los miembros en línea.
- `/clan rankup` requiere los puntos del nivel actual y los resta antes de subir de nivel; en el nivel máximo no hay subida posible.

| Nivel | `required-points` | `max-members` | `points-per-kill` |
|---:|---:|---:|---:|
| 0 | 25 | 4 | 1 |
| 1 | 50 | 6 | 2 |
| 2 | 100 | 8 | 3 |
| 3 | 175 | 10 | 4 |
| 4 | 275 | 12 | 5 |
| 5 | Máximo | 15 | 6 |

Los valores viven en la sección `clans` de `config.yml` (`max-level`, `name-max-length`, `tag-max-length`, `dissolve-points`, `kill-blacklist-seconds`, `invite-seconds` y `levels.<nivel>.required-points|max-members|points-per-kill`).

## Alianzas

- Una alianza es mutua: se forma cuando el Líder del clan receptor ejecuta `/clan accept <solicitante>` y se guarda en ambos clanes por su id de clan, así que un `rename` no la rompe.
- Cualquier clan aliado puede romperla con `/clan broke <clan>` (solo su Líder); al romperse también desaparecen los permisos de PvP de alianza entre ambos.
- El PvP entre aliados se activa o desactiva con `/clan pvpalliance <clan>` para ambos clanes a la vez: el cambio se guarda en los dos y el daño entre miembros aliados se permite mientras esté activado.
- Sin alianza, el daño entre jugadores de clanes distintos no está restringido por el sistema de clanes; dentro del mismo clan solo se permite si `/clan pvp` está activado.

## Chat de clan

Con `/clan chat` activado, tus mensajes se envían solo a los miembros en línea de tu clan con el formato `[CLAN] rango usuario » mensaje`. El modo se pierde al salir del clan, al ser expulsado, al disolverse o borrarse el clan y al desconectarte.

## Persistencia

El estado se guarda en `plugins/Corebound/data/clans.yml`: id, nombre, tag, líder, fecha de creación, puntos, nivel, PvP interno, miembros con su fecha de unión, rangos de cada miembro, alianzas y PvP de alianza por id de clan. Las invitaciones, las solicitudes de alianza, la lista negra de bajas y el modo de chat viven solo en memoria y se pierden al reiniciar. `/core reload` reaplica la tabla de niveles y los límites `clans.*` sin reiniciar el servidor, pero no recarga los datos de `data/clans.yml`.

## Placeholders (PlaceholderAPI)

Identificador `thecore`. Sin clan, `%thecore_clan_name%` devuelve «Sin clan», `%thecore_clan_tag%` devuelve vacío y `%thecore_clan_points%` / `%thecore_clan_level%` devuelven `0`.

| Placeholder | Devuelve |
|---|---|
| `%thecore_clan_name%` | Nombre de tu clan. |
| `%thecore_clan_tag%` | Tag de tu clan con color aplicado; vacío si no tienes clan o tag. |
| `%thecore_clan_points%` | Puntos de tu clan. |
| `%thecore_clan_level%` | Nivel de tu clan. |
| `%thecore_top_<n>%` | Tag + nombre del clan n-ésimo por puntos (sin tag si no tiene). |
| `%thecore_top_<n>_name%` | Nombre del clan n-ésimo. |
| `%thecore_top_<n>_tag%` | Tag del clan n-ésimo. |
| `%thecore_top_<n>_points%` | Puntos del clan n-ésimo. |
| `%thecore_top_<n>_members%` | Número de miembros del clan n-ésimo. |
| `%thecore_top_<n>_leader%` | Nombre del líder del clan n-ésimo, útil para que un NPC use su skin. |

Fuera de rango (no existe el clan n-ésimo) los placeholders `top` devuelven vacío.

## Notas

- El tag se conserva tal cual se escribió (`&` y MiniMessage) y se muestra con el color aplicado en nombres, la ficha de `info` y los placeholders.
- Las notificaciones de puntos ganados/perdidos, altas y bajas de miembros, cambios de rango, renombrados, cambios de tag y PvP, alianzas formadas o rotas, subidas de nivel, borrado y disolución se envían a los miembros en línea del clan afectado.
- La capacidad de miembros del nivel actual bloquea invitaciones y uniones (`clan-full`); subir de nivel con `/clan rankup` es la única forma de ampliarla.
