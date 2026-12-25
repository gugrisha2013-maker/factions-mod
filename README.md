# Factions Mod (NeoForge 1.21.1)

Серверный мод: три фракции, секторные территории, города, дипломатия, `/trust`, лог вторжений, автоклейм, публичные варпы, чаты и событие **«Захват маяка»** с боссбаром.

## Фракции, чат и события
- `/faction info` / `choose <novizna|steampunk|magic>` / `stats`
- `/fc <сообщение>` — чат фракции | `/cc <сообщение>` — чат города
- Префикс `[Фракция]` в обычном чате (`showFactionPrefixInChat`)
- **Событие «Захват маяка»:** запускается автоматически каждые `captureIntervalMinutes` (или вручную `/faction admin event start|stop`). Победившая фракция получает бафф *(Скорость, Спешка, Удача)* на `captureBuffMinutes`.
- Админ: `/faction admin set|reset`, `/faction admin spy` (видеть `/fc` и `/cc`), `/city admin info|delete <город>`, `/city bypass`

## Города, дипломатия, роли, флаги и `/trust`
- `/city create <название>` | `claim` | **`autoclaim`** | `unclaim`
- `/city invite <игрок>` | `join` | `leave` | `kick <игрок>` *(приглашения из **любой** фракции!)*
- **`/trust <игрок>`** / **`/untrust <игрок>`** (`/city trust|untrust|trusted`) — полный доступ **без добавления в состав**
- **`/city deputy add|remove|list`** — заместители мэра
- **`/city ally|unally|enemy|neutral <город>`** и **`/city diplomacy`** — союзы (без friendly-fire) и враги
- **`/city flag <pvp|guest_interact|explosions|public_home> <on|off>`**
- **`/city log`** — журнал событий города и вторжений (последние 20 записей + алерт мэру/замам)
- `/city sethome` | `/city home` | **`/city warp <город>`** (с кулдауном и защитой от побега в бою)
- `/city map` (ASCII 9×9: `A` союз, `!` враг, `T` довер.) | `/city border` | `/city list` | `/city info` | `transfer` | `delete`

## Сборка
GitHub Actions (**Actions** → Artifacts → `factions-mod-jar`) или `./gradlew build`.
