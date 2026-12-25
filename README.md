# Factions Mod (NeoForge 1.21.1)

Серверный мод: три фракции, секторные территории, города с клеймом чанков, ролями, флагами, `/trust` и фракционным/городским чатом.

## Фракции и чат
- `/faction info` — твоя фракция
- `/faction choose <novizna|steampunk|magic>` — выбор фракции (tab-автодополнение)
- `/faction stats` — онлайн, число городов и чанков по каждой фракции
- `/faction admin set <игрок> <id>` / `reset <игрок>` — управление фракцией (оп)
- `/fc <сообщение>` — чат своей фракции
- `/cc <сообщение>` — чат своего города
- Префикс `[Фракция]` в обычном чате (`showFactionPrefixInChat`)

## Города, роли, флаги и `/trust`
- `/city create <название>` — основать город (на своей фракционной территории)
- `/city claim` / `unclaim` — заклеймить смежный чанк / освободить чанк
- `/city invite <игрок>` / `join` / `leave` / `kick <игрок>` — состав города *(приглашать можно из **любой** фракции!)*
- **`/trust <игрок>`** / **`/untrust <игрок>`** (или `/city trust|untrust|trusted`) — полный доступ в городе **без добавления в состав**
- **`/city deputy add|remove|list`** — заместители мэра (могут клеймить, приглашать, кикать обычных жителей, выдавать `/trust`, менять флаги и ставить `/city sethome`)
- **`/city flag <pvp|guest_interact|explosions> <on|off>`** — флаги города (PvP, двери/кнопки для гостей, взрывы)
- `/city sethome` / `/city home` — телепорт домой с кулдауном и **защитой от побега в бою (`combatTagSeconds`)**
- `/city map` — цветная ASCII мини-карта чанков 9×9
- `/city border` — подсветка границ города частицами
- `/city list` / `/city info` / `/city transfer <игрок>` / `/city delete` / `/city bypass`

## Конфиг (`config/factionsmod-common.toml`)
- `novizna`, `steampunk`, `magic` (кэшируются при загрузке/перезагрузке)
- `spawnRadius`, `rotationOffset`, `showFactionPrefixInChat`
- `requireOwnTerritoryForCity`, `requireAdjacentClaim`, `cityHomeCooldownSeconds`, `combatTagSeconds`, `inviteExpireSeconds`

## Сборка
GitHub Actions (вкладка **Actions** → Artifacts → `factions-mod-jar`) или `./gradlew build`.
