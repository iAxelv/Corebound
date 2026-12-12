# Rangos y beneficios

Este documento es la **fuente de verdad** para la relación entre los rangos de la tienda y los permisos de Corebound. Si un beneficio no aparece aquí, no debe venderse. Si se añade o cambia un permiso, hay que actualizar este archivo, el código/`plugin.yml` y las pruebas.

> **Servidor de pruebas:** no incluye LuckPerms ni otro plugin de permisos. Los rangos se aplican en producción con el plugin de permisos que use la tienda. `thecore.homes.limit.<n>` es un permiso **dinámico**: no está declarado en `plugin.yml`, pero el código lo evalúa al calcular la capacidad.

## Orden de rangos

De más barato a más caro. Los precios los define la tienda; aquí solo se fija el orden y el beneficio.

| Orden | Rango | Tipo | Homes | Permiso de capacidad |
|---:|---|---|---:|---|
| 0 | Sin rango | Base | 1 | — |
| 1 | Héroe | Compra | 2 | `thecore.homes.limit.2` |
| 2 | Elite | Compra | 3 | `thecore.homes.limit.3` |
| 3 | Legend | Compra | 5 | `thecore.homes.limit.5` |
| 4 | Titán | Compra | 7 | `thecore.homes.limit.7` |
| 5 | Dios | Compra | 10 | `thecore.homes.limit.10` |
| 6 | Zeus | Suscripción mensual | 15 | `thecore.homes.limit.15` |

Configuración vigente:

```yml
homes:
  default-limit: 1
  max-limit: 15
```

Reglas de capacidad:

- Gana el **mayor** permiso concedido, no se suman. Si un jugador tiene `.5` y `.10`, su límite es 10.
- `homes.max-limit` debe ser **mayor o igual** al valor del rango más alto. Con la tabla actual debe ser 15.
- Sobrescribir un home existente no consume capacidad; crear uno nuevo sí.
- Los homes solo se guardan en el mundo de islas y sobre una isla existente.

## Beneficios base (todos los jugadores)

Estos permisos están en `plugin.yml` con `default: true`. Si el plugin de permisos cambia los defaults a `false`, hay que concederlos a todos los rangos.

| Permiso | Qué habilita |
|---|---|
| `thecore.homes` | `/sethome`, `/home`, `/delhome`, `/homes`. Empieza con 1 home. |
| `thecore.spawn` | `/spawn` con warmup. |
| `thecore.tpa` | `/tpa`, `/tpaccept`, `/tpdeny`, `/tptoggle`. |
| `thecore.island` | Comandos `/is`. |
| `thecore.economy.sell` | `/sell`. |

`/pay`, `/balance` y `/shop` no tienen permiso propio: los usa cualquier jugador.

Los permisos internos de isla (`owner`, `admin`, `moderator`, `member` y sus permisos de gestión) **no son rangos de tienda**. No se venden ni se configuran con `thecore.*`; se gestionan dentro de cada isla.

## Beneficios actuales por rango

Hoy el **único beneficio de capacidad implementado y vendible** es el número de homes. El resto de mejoras de isla (radio, miembros, hoppers) se compra con esencias dentro de `/is upgrades`; no hay permisos de rango para ellas.

| Rango | Beneficio implementado |
|---|---|
| Base | 1 home + permisos base. |
| Héroe | 2 homes. |
| Elite | 3 homes. |
| Legend | 5 homes. |
| Titán | 7 homes. |
| Dios | 10 homes. |
| Zeus | 15 homes (suscripción mensual). |

### Beneficio opcional de alto rango

`thecore.economy.balance.others` permite ver el saldo de otro jugador con `/balance <jugador>`. Está pensado como permiso de staff (`default: op`). Si se quiere vender como extra de Dios/Zeus, hay que decidirlo y añadirlo a esta tabla; por defecto **no** se concede a los rangos por privacidad.

## Permisos que NUNCA se venden

| Permiso | Motivo |
|---|---|
| `thecore.admin` | `/core reload`, `/is admin`, banco admin, `/setspawn` y otras herramientas de administración. |
| `thecore.build` | Construir/interactuar en islas ajenas. |
| `thecore.bypass` | Entrar en islas cerradas y saltarse restricciones de visita. |
| `thecore.*` | Incluye los tres anteriores. **No conceder el wildcard a ningún rango.** |

`thecore.homes`, `thecore.spawn`, `thecore.tpa` y `thecore.island` sí son de jugador. El wildcard `thecore.*` no debe usarse para rangos porque arrastra permisos de staff.

## Beneficios propuestos (roadmap, NO implementados)

Estos beneficios no existen todavía. No crear ni conceder estos permisos hasta implementar la comprobación en el código, declararla/documentarla y probarla con una cuenta no-OP.

| Propuesta | Permiso sugerido | Nota |
|---|---|---|
| Miembros extra de isla | `thecore.island.members.bonus.<n>` | Hoy la capacidad de miembros se compra con esencias. |
| Hoppers extra | `thecore.island.hoppers.bonus.<n>` | Hoy se compra con esencias. |
| Radio de isla extra | `thecore.island.radius.bonus.<n>` | Hoy se compra con esencias. |
| Vuelo en isla | `thecore.island.fly` | Hoy el vuelo depende del permiso interno de isla. |
| Teletransporte instantáneo | `thecore.teleport.instant` | Saltaría el warmup de `teleport.warmup-seconds`. |
| Descuento en mejoras | `thecore.upgrades.discount.<n>` | Requiere modificar los costes de esencias. |
| Descuento en tienda | `thecore.shop.discount.<n>` | Requiere modificar los precios de `/shop`. |
| Multiplicador de esencias | `thecore.essence.bonus.<n>` | Requiere modificar la obtención de esencias. |

También se puede dar un **prefijo cosmético en TAB** sin permiso de plugin: añadir los grupos `heroe`, `elite`, `legend`, `titan`, `dios` y `zeus` en `run/plugins/TAB/groups.yml` y en `sorting-types` de `run/plugins/TAB/config.yml`. Eso no concede capacidades ni debe confundirse con un permiso.

## Cómo aplicarlo en la tienda

La tienda debe conceder el permiso del rango comprado. Con LuckPerms (ejemplo; el plugin de producción puede variar):

```text
# Héroe
lp user Steve permission set thecore.homes.limit.2 true

# Al subir a Legend, retira el anterior y concede el nuevo
lp user Steve permission unset thecore.homes.limit.2
lp user Steve permission set thecore.homes.limit.5 true
```

Si se usan grupos:

```text
lp creategroup heroe
lp group heroe permission set thecore.homes.limit.2 true
lp user Steve parent add heroe
```

Al cambiar de rango, asigna solo el grupo nuevo (o retira el anterior). Aunque queden dos permisos, el código usa el mayor; lo importante es no dejar permisos de staff.

`/core reload` reaplica `homes.*` sin reiniciar. Los cambios de permisos del plugin de permisos suelen aplicarse al instante.

## Checklist antes de vender o cambiar un beneficio

1. Localiza la comprobación real en el código (`hasPermission(...)`) o confirma que el permiso existe en `plugin.yml`.
2. Si es dinámico (como `thecore.homes.limit.<n>`), documéntalo aquí y en `docs/commands.md`.
3. Si es estático, decláralo en `plugin.yml` con el `default` correcto.
4. Añade el rango/beneficio a la tabla de este documento y a `AGENTS.md`.
5. Mantén `homes.max-limit` mayor o igual al rango más alto.
6. Prueba con una cuenta **no OP**: el OP de Bukkit puede tener permisos no declarados por defecto y ocultar el comportamiento real.
7. No concedas `thecore.*`, `thecore.admin`, `thecore.build` ni `thecore.bypass` a rangos.
