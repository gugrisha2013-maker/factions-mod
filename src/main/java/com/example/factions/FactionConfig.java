package com.example.factions;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Список modid для каждой фракции, правила городов, осады и события.
 * Редактируется без пересборки в config/factionsmod-common.toml.
 */
public class FactionConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> NOVIZNA_MODS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> STEAMPUNK_MODS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MAGIC_MODS;
    public static final ModConfigSpec.DoubleValue SPAWN_RADIUS;
    public static final ModConfigSpec.DoubleValue ROTATION_OFFSET;
    public static final ModConfigSpec.BooleanValue SHOW_FACTION_PREFIX_IN_CHAT;
    public static final ModConfigSpec.BooleanValue SHOW_FACTION_IN_TAB;
    public static final ModConfigSpec.BooleanValue GIVE_GUIDE_ON_FIRST_JOIN;

    public static final ModConfigSpec.BooleanValue REQUIRE_OWN_TERRITORY_FOR_CITY;
    public static final ModConfigSpec.BooleanValue REQUIRE_ADJACENT_CLAIM;
    public static final ModConfigSpec.IntValue CITY_HOME_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue COMBAT_TAG_SECONDS;
    public static final ModConfigSpec.IntValue INVITE_EXPIRE_SECONDS;

    public static final ModConfigSpec.IntValue CAPTURE_INTERVAL_MINUTES;
    public static final ModConfigSpec.IntValue CAPTURE_RADIUS;
    public static final ModConfigSpec.IntValue CAPTURE_BUFF_MINUTES;

    public static final ModConfigSpec.BooleanValue SIEGE_ENABLED;
    public static final ModConfigSpec.IntValue SIEGE_MIN_DEFENDERS_ONLINE;
    public static final ModConfigSpec.IntValue SIEGE_PREP_SECONDS;
    public static final ModConfigSpec.IntValue SIEGE_DURATION_MINUTES;
    public static final ModConfigSpec.IntValue SIEGE_COOLDOWN_MINUTES;
    public static final ModConfigSpec.BooleanValue SIEGE_TRANSFER_CHUNK;

    private static volatile Map<String, Faction> ownerCache = Map.of();
    private static volatile boolean cacheLoaded = false;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("factions");

        NOVIZNA_MODS = builder.comment("Modid'ы фракции Новизна")
                .defineList("novizna", List.of("mekanism", "mekanismgenerators", "ae2", "appmek", "superbwarfare"), o -> o instanceof String);
        STEAMPUNK_MODS = builder.comment("Modid'ы фракции Стимпанк (Create и его аддоны)")
                .defineList("steampunk", List.of(
                        "create", "createaddition", "createdieselgenerators", "createbigcannons",
                        "create_connected", "create_aeronautics",
                        "aeronautics", "aeronautics_bundled", "offroad", "simulated"), o -> o instanceof String);
        MAGIC_MODS = builder.comment("Modid'ы фракции Магия")
                .defineList("magic", List.of("ars_nouveau", "irons_spellbooks", "wizards", "runes", "spell_engine", "spell_power"), o -> o instanceof String);
        SPAWN_RADIUS = builder.comment("Радиус нейтральной зоны спауна в блоках")
                .defineInRange("spawnRadius", 50.0, 0.0, 100000.0);
        ROTATION_OFFSET = builder.comment("Поворот границ треугольников в градусах")
                .defineInRange("rotationOffset", 0.0, 0.0, 360.0);
        SHOW_FACTION_PREFIX_IN_CHAT = builder.comment("Показывать префикс фракции в обычном чате")
                .define("showFactionPrefixInChat", true);
        SHOW_FACTION_IN_TAB = builder.comment("Показывать префикс и цвет фракции в TAB и над головой")
                .define("showFactionInTab", true);
        GIVE_GUIDE_ON_FIRST_JOIN = builder.comment("Автоматически выдавать гайдбук новым игрокам при первом входе")
                .define("giveGuideOnFirstJoin", true);
        builder.pop();

        builder.push("cities");
        REQUIRE_OWN_TERRITORY_FOR_CITY = builder.comment("Требовать выбранную фракцию и свою территорию для /city create и /city claim")
                .define("requireOwnTerritoryForCity", true);
        REQUIRE_ADJACENT_CLAIM = builder.comment("Требовать, чтобы новый чанк граничил с уже заклеймленным чанком города")
                .define("requireAdjacentClaim", true);
        CITY_HOME_COOLDOWN_SECONDS = builder.comment("Кулдаун телепортации /city home и /city warp в секундах")
                .defineInRange("cityHomeCooldownSeconds", 60, 0, 3600);
        COMBAT_TAG_SECONDS = builder.comment("Задержка на /city home и /city warp после PvP-удара (в секундах)")
                .defineInRange("combatTagSeconds", 10, 0, 120);
        INVITE_EXPIRE_SECONDS = builder.comment("Время жизни приглашения в город (в секундах)")
                .defineInRange("inviteExpireSeconds", 300, 30, 3600);
        builder.pop();

        builder.push("capture_event");
        CAPTURE_INTERVAL_MINUTES = builder.comment("Интервал автозапуска события «Захват маяка» в минутах (0 = только вручную)")
                .defineInRange("captureIntervalMinutes", 60, 0, 1440);
        CAPTURE_RADIUS = builder.comment("Радиус точки захвата в блоках")
                .defineInRange("captureRadius", 12, 4, 40);
        CAPTURE_BUFF_MINUTES = builder.comment("Длительность победного баффа фракции в минутах")
                .defineInRange("captureBuffMinutes", 15, 1, 120);
        builder.pop();

        builder.push("siege");
        SIEGE_ENABLED = builder.comment("Разрешить осады между враждебными городами (/city siege)")
                .define("siegeEnabled", true);
        SIEGE_MIN_DEFENDERS_ONLINE = builder.comment("Минимум игроков города-защитника онлайн для начала осады")
                .defineInRange("siegeMinDefendersOnline", 1, 0, 50);
        SIEGE_PREP_SECONDS = builder.comment("Время подготовки до старта боя (сек)")
                .defineInRange("siegePrepSeconds", 60, 10, 600);
        SIEGE_DURATION_MINUTES = builder.comment("Максимальная длительность осады (мин)")
                .defineInRange("siegeDurationMinutes", 10, 2, 60);
        SIEGE_COOLDOWN_MINUTES = builder.comment("Щит/перемирие города после осады (мин)")
                .defineInRange("siegeCooldownMinutes", 180, 5, 1440);
        SIEGE_TRANSFER_CHUNK = builder.comment("Передавать спорный пограничный чанк победителю (если у защитника > 1 чанка)")
                .define("siegeTransferChunk", true);
        builder.pop();

        SPEC = builder.build();
    }

    public static void onConfigEvent(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SPEC) rebuildCache();
    }

    private static void rebuildCache() {
        Map<String, Faction> map = new HashMap<>();
        putAll(map, NOVIZNA_MODS.get(), Faction.NOVIZNA);
        putAll(map, STEAMPUNK_MODS.get(), Faction.STEAMPUNK);
        putAll(map, MAGIC_MODS.get(), Faction.MAGIC);
        ownerCache = Map.copyOf(map);
        cacheLoaded = true;
    }

    private static void putAll(Map<String, Faction> map, List<? extends String> list, Faction faction) {
        for (String s : list) {
            if (s != null && !s.isBlank()) map.put(s.trim().toLowerCase(Locale.ROOT), faction);
        }
    }

    public static Faction ownerOf(String registryId) {
        if (registryId == null || registryId.isBlank()) return null;
        int colon = registryId.indexOf(':');
        String namespace = (colon >= 0 ? registryId.substring(0, colon) : registryId).toLowerCase(Locale.ROOT);
        if (namespace.startsWith("create")) return Faction.STEAMPUNK;
        if (!cacheLoaded) rebuildCache();
        return ownerCache.get(namespace);
    }
}
