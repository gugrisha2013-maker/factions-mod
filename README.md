# Factions Mod (NeoForge 1.21.1)

Серверный мод: три фракции, секторные территории, города с клеймом чанков и системой доверенных игроков (`/trust`).

## Фракции
- `/faction info` — твоя фракция
- `/faction choose <novizna|steampunk|magic>` — выбор фракции (с tab-автодополнением)
- `/faction stats` — онлайн, число городов и чанков по каждой фракции
- `/faction admin set <игрок> <id>` / `reset <игрок>` — управление фракцией (оп)

## Города и доверенные
- `/city create <название>` — основать город (требует свою фракционную территорию, настраивается в конфиге)
- `/city claim` / `unclaim` — заклеймить смежный чанк / освободить чанк
- `/city invite <игрок>` / `join` / `leave` / `kick <игрок>` — состав города *(приглашать можно из **любой** фракции!)*
- **`/trust <игрок>`** / **`/untrust <игрок>`** (или `/city trust` / `untrust` / `trusted`) — выдать/забрать полный доступ (ломать, ставить, открывать контейнеры, взаимодействовать с сущностями) **без добавления в город**
- `/city sethome` / `/city home` — точка дома города и телепорт (с кулдауном)
- `/city map` — цветная ASCII мини-карта чанков 9×9 в чате
- `/city border` — подсветка границ города частицами
- `/city list` / `/city info` / `/city transfer <игрок>` / `/city delete`
- `/city bypass` — админский обход приватов

## Конфиг (`config/factionsmod-common.toml`)
- Списки `modid` для фракций (с быстрым кэшированием при перезагрузке)
- `spawnRadius`, `rotationOffset`
- `requireOwnTerritoryForCity`, `requireAdjacentClaim`, `cityHomeCooldownSeconds`

## Сборка
GitHub Actions (вкладка **Actions** → Artifacts → `factions-mod-jar`) или `./gradlew build`.
