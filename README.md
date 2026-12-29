# Factions Mod (NeoForge 1.21.1) — v1.4.0

Серверный мод: три фракции, секторные территории, города, роли, дипломатия, `/trust`, флаги (включая `mob_spawn` и `mob_grief`), осады, событие «Захват маяка», TAB-префиксы, PvP-топы и **внутриигровой гайдбук** (`/faction guide`).

> **Правило разработки:** при каждом обновлении мода обновляется и `GuideBook.java` (`GUIDE_VERSION` + страницы команд)!

## Фракции, чат, гайд и события
- `/faction guide` (или `/fguide`) — получить книгу-гайдбук *(также выдаётся новым игрокам при первом входе)*
- `/faction info` / `choose <novizna|steampunk|magic>` / `stats` / **`top`** (PvP K/D онлайн)
- Префикс и цвет `[Фракция]` в обычном чате, **в `TAB`-листе и над головой**
- `/fc <сообщение>` — чат фракции | `/cc <сообщение>` — чат города
- **Захват маяка:** автозапуск по таймеру (`captureIntervalMinutes`) или `/faction admin event start|stop`. Победившая фракция получает *(Скорость, Спешка, Удача)*.

## Города, роли, флаги, дипломатия и осады
- `/city create <название>` | `claim` | `autoclaim` | `unclaim` | `rename <имя>`
- `/city invite <ник>` | `join` | `leave` | `kick <ник>` *(приглашения из **любой** фракции!)*
- **`/trust <ник>`** / **`/untrust <ник>`** (`/city trust|untrust|trusted`) — доступ **без добавления в город**
- `/city deputy add|remove|list` — заместители мэра
- `/city flag <pvp|guest_interact|explosions|public_home|mob_spawn|mob_grief> <on|off>`
- `/city motd <текст|clear>` | `/city broadcast <текст>`
- `/city ally|unally|enemy|neutral <город>` | `/city diplomacy`
- **`/city siege <город>`** — честная осада спорного пограничного чанка: нужен статус `enemy`, защитники онлайн, 60с подготовка, 10м бой, **блоки не ломаются**, килы дают `±10%`, победитель забирает чанк и получает славу, защитник — 3ч щит!
- `/city log` | `/city sethome` | `/city home` | `/city warp <город>` | `/city map` | `/city border` | `/city list` | **`/city top`** | `/city info` | `transfer` | `delete`

## Админка
- `/faction admin set|reset <ник> <id>` | `/faction admin spy` | `/faction admin event start|stop`
- `/city admin info|delete|tp <город>` | **`/city admin export`** (JSON-бэкап в `config/factionsmod-cities-backup.json`) | `/city admin siege stop` | `/city bypass`

## Сборка
GitHub Actions (**Actions** → Artifacts → `factions-mod-jar`) или `./gradlew build`.
