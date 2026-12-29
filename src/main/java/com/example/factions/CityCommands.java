package com.example.factions;

import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class CityCommands {

    private record Invite(String cityName, long expiresAtMs) {}

    private static final Map<UUID, Invite> INVITES = new HashMap<>();
    private static final Map<String, String> ALLY_REQUESTS = new HashMap<>(); // targetCityLower -> fromCityLower
    private static final Map<UUID, Long> HOME_COOLDOWN = new HashMap<>();

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_FLAGS =
            (ctx, b) -> SharedSuggestionProvider.suggest(List.of("pvp", "guest_interact", "explosions", "public_home", "mob_spawn", "mob_grief"), b);
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_BOOL =
            (ctx, b) -> SharedSuggestionProvider.suggest(List.of("on", "off"), b);
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_CITIES = (ctx, b) ->
            SharedSuggestionProvider.suggest(
                    CityManager.allCities(ctx.getSource().getServer().overworld()).stream().map(c -> c.name), b);

    public static void cleanupPlayer(UUID id) {
        HOME_COOLDOWN.remove(id);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("city")
                .then(Commands.literal("create")
                    .then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> create(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("claim").executes(ctx -> claim(ctx.getSource())))
                .then(Commands.literal("autoclaim").executes(ctx -> autoclaim(ctx.getSource())))
                .then(Commands.literal("unclaim").executes(ctx -> unclaim(ctx.getSource())))
                .then(Commands.literal("invite")
                    .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> invite(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("join").executes(ctx -> join(ctx.getSource())))
                .then(Commands.literal("leave").executes(ctx -> leave(ctx.getSource())))
                .then(Commands.literal("kick")
                    .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> kick(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("transfer")
                    .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> transfer(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("delete").executes(ctx -> delete(ctx.getSource())))
                .then(Commands.literal("info").executes(ctx -> info(ctx.getSource())))
                .then(Commands.literal("log").executes(ctx -> showLog(ctx.getSource())))
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("top").executes(ctx -> top(ctx.getSource())))
                .then(Commands.literal("rename")
                    .then(Commands.argument("newName", StringArgumentType.word())
                        .executes(ctx -> rename(ctx.getSource(), StringArgumentType.getString(ctx, "newName")))))
                .then(Commands.literal("motd")
                    .then(Commands.literal("clear").executes(ctx -> setMotd(ctx.getSource(), "")))
                    .then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(ctx -> setMotd(ctx.getSource(), StringArgumentType.getString(ctx, "text")))))
                .then(Commands.literal("broadcast")
                    .then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(ctx -> broadcast(ctx.getSource(), StringArgumentType.getString(ctx, "text")))))
                .then(Commands.literal("siege")
                    .then(Commands.argument("target", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                        .executes(ctx -> siege(ctx.getSource(), StringArgumentType.getString(ctx, "target")))))
                .then(Commands.literal("map").executes(ctx -> map(ctx.getSource())))
                .then(Commands.literal("border").executes(ctx -> border(ctx.getSource())))
                .then(Commands.literal("sethome").executes(ctx -> setHome(ctx.getSource())))
                .then(Commands.literal("home").executes(ctx -> home(ctx.getSource())))
                .then(Commands.literal("warp")
                    .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                        .executes(ctx -> warp(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("trust")
                    .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> trust(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("untrust")
                    .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> untrust(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                .then(Commands.literal("trusted").executes(ctx -> listTrusted(ctx.getSource())))
                .then(Commands.literal("ally")
                    .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                        .executes(ctx -> ally(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("unally")
                    .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                        .executes(ctx -> unally(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("enemy")
                    .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                        .executes(ctx -> enemy(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("neutral")
                    .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                        .executes(ctx -> neutral(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("diplomacy").executes(ctx -> diplomacy(ctx.getSource())))
                .then(Commands.literal("deputy")
                    .then(Commands.literal("add")
                        .then(Commands.argument("target", EntityArgument.player())
                            .executes(ctx -> deputyAdd(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                    .then(Commands.literal("remove")
                        .then(Commands.argument("target", EntityArgument.player())
                            .executes(ctx -> deputyRemove(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))))
                    .then(Commands.literal("list").executes(ctx -> deputyList(ctx.getSource()))))
                .then(Commands.literal("flag")
                    .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_FLAGS)
                        .then(Commands.argument("value", StringArgumentType.word()).suggests(SUGGEST_BOOL)
                            .executes(ctx -> setFlag(ctx.getSource(),
                                    StringArgumentType.getString(ctx, "name"),
                                    StringArgumentType.getString(ctx, "value"))))))
                .then(Commands.literal("admin")
                    .requires(src -> src.hasPermission(2))
                    .then(Commands.literal("info")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                            .executes(ctx -> adminInfo(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                    .then(Commands.literal("delete")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                            .executes(ctx -> adminDelete(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                    .then(Commands.literal("tp")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(SUGGEST_CITIES)
                            .executes(ctx -> adminTp(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                    .then(Commands.literal("export").executes(ctx -> adminExport(ctx.getSource())))
                    .then(Commands.literal("siege")
                        .then(Commands.literal("stop").executes(ctx -> {
                            SiegeManager.stopSiege(ctx.getSource().getServer(), true);
                            return 1;
                        }))))
                .then(Commands.literal("bypass")
                    .requires(src -> src.hasPermission(2))
                    .executes(ctx -> bypass(ctx.getSource())))
        );

        dispatcher.register(Commands.literal("trust")
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> trust(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))));
        dispatcher.register(Commands.literal("untrust")
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> untrust(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))));
    }

    // ---------- помощники ----------

    private static ServerLevel data(CommandSourceStack src) { return src.getServer().overworld(); }
    private static int fail(CommandSourceStack src, String text) { src.sendFailure(Component.literal(text)); return 0; }
    private static int ok(CommandSourceStack src, String text) { src.sendSuccess(() -> Component.literal(text), false); return 1; }

    private static String playerName(MinecraftServer server, UUID id) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp != null) return sp.getName().getString();
        if (server.getProfileCache() != null) {
            var opt = server.getProfileCache().get(id);
            if (opt.isPresent()) return opt.get().getName();
        }
        return id.toString().substring(0, 8) + "…";
    }

    private static City mayorCity(CommandSourceStack src, ServerPlayer player) {
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) { src.sendFailure(Component.literal("Ты не состоишь в городе.")); return null; }
        if (!city.mayor.equals(player.getUUID())) { src.sendFailure(Component.literal("Это может делать только мэр.")); return null; }
        return city;
    }

    private static City managerCity(CommandSourceStack src, ServerPlayer player) {
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) { src.sendFailure(Component.literal("Ты не состоишь в городе.")); return null; }
        if (!city.canManage(player.getUUID())) { src.sendFailure(Component.literal("Это может делать только мэр или заместитель.")); return null; }
        return city;
    }

    public static void tryAutoClaim(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        City city = CityManager.cityOf(level, player.getUUID());
        if (city == null || !city.canManage(player.getUUID())) {
            CityProtection.toggleAutoClaim(player.getUUID());
            return;
        }
        Faction territory = TerritoryManager.territoryAt(player.getX(), player.getZ());
        if (territory == null) return;
        if (FactionConfig.REQUIRE_OWN_TERRITORY_FOR_CITY.get() && FactionManager.get(player) != territory) return;

        ChunkPos chunk = new ChunkPos(player.blockPosition());
        if (city.owns(chunk) || CityManager.cityAt(level, chunk) != null) return;
        if (FactionConfig.REQUIRE_ADJACENT_CLAIM.get() && !city.isAdjacent(chunk)) return;
        if (city.claimedChunks.size() >= city.chunkLimit()) {
            player.displayClientMessage(Component.literal("Автоклейм: лимит чанков исчерпан.").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        city.claim(chunk);
        city.addLog(player.getName().getString() + " автоклейм [" + chunk.x + "," + chunk.z + "]");
        CityManager.markDirty(level);
        player.displayClientMessage(Component.literal("Автоклейм! Чанков: " + city.claimedChunks.size() + "/" + city.chunkLimit()).withStyle(ChatFormatting.GREEN), true);
    }

    // ---------- создание и чанки ----------

    private static int create(CommandSourceStack src, String name) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        ServerLevel level = data(src);
        if (player.level().dimension() != Level.OVERWORLD) return fail(src, "Города можно основывать только в обычном мире.");
        if (CityManager.cityOf(level, player.getUUID()) != null) return fail(src, "Ты уже состоишь в городе. Сначала выйди: /city leave");
        if (CityManager.exists(level, name)) return fail(src, "Город с таким названием уже есть.");

        Faction territory = TerritoryManager.territoryAt(player.getX(), player.getZ());
        if (territory == null) return fail(src, "В круге спауна нельзя основать город.");
        if (FactionConfig.REQUIRE_OWN_TERRITORY_FOR_CITY.get()) {
            Faction own = FactionManager.get(player);
            if (own == null) return fail(src, "Сначала выбери фракцию: /faction choose <novizna|steampunk|magic>");
            if (territory != own) return fail(src, "Город можно основать только на территории своей фракции («" + own.displayName + "»).");
        }

        ChunkPos chunk = new ChunkPos(player.blockPosition());
        if (CityManager.cityAt(level, chunk) != null) return fail(src, "Этот чанк уже принадлежит городу.");

        City city = CityManager.create(level, name, player.getUUID(), chunk);
        city.setHome(player.getX(), player.getY(), player.getZ());
        city.addLog("Город основан игроком " + player.getName().getString());
        CityManager.markDirty(level);
        return ok(src, "Город «" + name + "» создан. Ты мэр. Чанк и точка /city home установлены.");
    }

    private static int claim(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        ServerLevel level = data(src);
        if (player.level().dimension() != Level.OVERWORLD) return fail(src, "Клеймить можно только в обычном мире.");

        Faction territory = TerritoryManager.territoryAt(player.getX(), player.getZ());
        if (territory == null) return fail(src, "В круге спауна нельзя клеймить чанки.");
        if (FactionConfig.REQUIRE_OWN_TERRITORY_FOR_CITY.get()) {
            Faction own = FactionManager.get(player);
            if (own == null || territory != own) return fail(src, "Клеймить можно только на территории своей фракции.");
        }

        ChunkPos chunk = new ChunkPos(player.blockPosition());
        if (city.owns(chunk)) return fail(src, "Этот чанк уже твой.");
        if (CityManager.cityAt(level, chunk) != null) return fail(src, "Этот чанк принадлежит другому городу.");
        if (FactionConfig.REQUIRE_ADJACENT_CLAIM.get() && !city.isAdjacent(chunk)) {
            return fail(src, "Новый чанк должен граничить с уже заклеймленным чанком города.");
        }
        if (city.claimedChunks.size() >= city.chunkLimit()) return fail(src, "Лимит чанков исчерпан (" + city.chunkLimit() + ").");

        city.claim(chunk);
        city.addLog(player.getName().getString() + " заклеймил [" + chunk.x + "," + chunk.z + "]");
        CityManager.markDirty(level);
        return ok(src, "Чанк застолблён (" + city.claimedChunks.size() + "/" + city.chunkLimit() + ").");
    }

    private static int autoclaim(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (managerCity(src, player) == null) return 0;
        boolean on = CityProtection.toggleAutoClaim(player.getUUID());
        return ok(src, on ? "Автоклейм ВКЛЮЧЁН — просто иди вдоль границы города." : "Автоклейм выключен.");
    }

    private static int unclaim(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        ChunkPos chunk = new ChunkPos(player.blockPosition());
        if (!city.owns(chunk)) return fail(src, "Этот чанк не принадлежит твоему городу.");
        if (city.claimedChunks.size() <= 1) return fail(src, "Нельзя убрать последний чанк. Если город не нужен: /city delete");

        city.claimedChunks.remove(chunk.toLong());
        if (city.hasHome && city.homeChunk().equals(chunk)) city.clearHome();
        city.addLog(player.getName().getString() + " освободил [" + chunk.x + "," + chunk.z + "]");
        CityManager.markDirty(data(src));
        return ok(src, "Чанк освобождён (" + city.claimedChunks.size() + "/" + city.chunkLimit() + ").");
    }

    // ---------- состав города (приглашения из ЛЮБОЙ фракции разрешены) ----------

    private static int invite(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        if (target.getUUID().equals(player.getUUID())) return fail(src, "Себя приглашать не нужно.");
        if (CityManager.cityOf(data(src), target.getUUID()) != null) return fail(src, "Этот игрок уже состоит в городе.");

        long expireSec = FactionConfig.INVITE_EXPIRE_SECONDS.get();
        INVITES.put(target.getUUID(), new Invite(city.name, System.currentTimeMillis() + expireSec * 1000L));
        city.addLog(player.getName().getString() + " пригласил " + target.getName().getString());
        CityManager.markDirty(data(src));
        target.sendSystemMessage(Component.literal("Тебя пригласили в город «" + city.name + "» (" + expireSec + " сек). Принять: /city join"));
        return ok(src, "Приглашение отправлено: " + target.getName().getString());
    }

    private static int join(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        ServerLevel level = data(src);
        Invite inv = INVITES.get(player.getUUID());
        if (inv == null) return fail(src, "У тебя нет приглашений.");
        if (System.currentTimeMillis() > inv.expiresAtMs()) {
            INVITES.remove(player.getUUID());
            return fail(src, "Срок приглашения истёк. Попроси пригласить снова.");
        }
        if (CityManager.cityOf(level, player.getUUID()) != null) { INVITES.remove(player.getUUID()); return fail(src, "Ты уже состоишь в городе."); }
        City city = CityManager.get(level, inv.cityName());
        if (city == null) { INVITES.remove(player.getUUID()); return fail(src, "Этот город больше не существует."); }

        city.trusted.remove(player.getUUID());
        city.members.add(player.getUUID());
        city.addLog("Вступил игрок " + player.getName().getString());
        INVITES.remove(player.getUUID());
        CityManager.markDirty(level);

        ServerPlayer mayor = src.getServer().getPlayerList().getPlayer(city.mayor);
        if (mayor != null) mayor.sendSystemMessage(Component.literal(player.getName().getString() + " вступил в город. Лимит чанков: " + city.chunkLimit()));
        return ok(src, "Ты вступил в город «" + city.name + "».");
    }

    private static int leave(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        ServerLevel level = data(src);
        City city = CityManager.cityOf(level, player.getUUID());
        if (city == null) return fail(src, "Ты не состоишь в городе.");
        if (city.mayor.equals(player.getUUID())) return fail(src, "Ты мэр. Передай мэрию (/city transfer ник) или удали город (/city delete).");

        city.members.remove(player.getUUID());
        city.deputies.remove(player.getUUID());
        city.addLog("Вышел игрок " + player.getName().getString());
        CityManager.markDirty(level);
        return ok(src, "Ты вышел из города «" + city.name + "».");
    }

    private static int kick(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        if (target.getUUID().equals(player.getUUID())) return fail(src, "Себя выгнать нельзя.");
        if (!city.isMember(target.getUUID())) return fail(src, "Этот игрок не живёт в твоём городе.");
        if (city.mayor.equals(target.getUUID())) return fail(src, "Нельзя выгнать мэра.");
        if (!city.mayor.equals(player.getUUID()) && city.isDeputy(target.getUUID())) return fail(src, "Заместителя может выгнать только мэр.");

        city.members.remove(target.getUUID());
        city.deputies.remove(target.getUUID());
        city.addLog(player.getName().getString() + " выгнал " + target.getName().getString());
        CityManager.markDirty(data(src));
        target.sendSystemMessage(Component.literal("Тебя выгнали из города «" + city.name + "»."));
        return ok(src, "Выгнан: " + target.getName().getString());
    }

    private static int transfer(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = mayorCity(src, player);
        if (city == null) return 0;
        if (target.getUUID().equals(player.getUUID())) return fail(src, "Ты уже мэр.");
        if (!city.isMember(target.getUUID())) return fail(src, "Этот игрок не живёт в твоём городе.");

        city.mayor = target.getUUID();
        city.deputies.remove(target.getUUID());
        city.addLog("Мэрия передана: " + target.getName().getString());
        CityManager.markDirty(data(src));
        target.sendSystemMessage(Component.literal("Теперь ты мэр города «" + city.name + "»."));
        return ok(src, "Мэрия передана: " + target.getName().getString());
    }

    private static int delete(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = mayorCity(src, player);
        if (city == null) return 0;
        String name = city.name;
        CityManager.delete(data(src), name);
        return ok(src, "Город «" + name + "» удалён.");
    }

    // ---------- дипломатия ----------

    private static int ally(CommandSourceStack src, String targetName) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        ServerLevel level = data(src);
        City other = CityManager.get(level, targetName);
        if (other == null) return fail(src, "Город «" + targetName + "» не найден.");
        if (other == city) return fail(src, "Нельзя заключить союз с собой.");
        if (city.isAlly(other.name)) return fail(src, "Вы уже союзники.");

        String myKey = city.name.toLowerCase(Locale.ROOT);
        String otherKey = other.name.toLowerCase(Locale.ROOT);
        if (otherKey.equals(ALLY_REQUESTS.get(myKey))) {
            ALLY_REQUESTS.remove(myKey);
            city.enemies.remove(otherKey);
            other.enemies.remove(myKey);
            city.allies.add(otherKey);
            other.allies.add(myKey);
            city.addLog("Союз с «" + other.name + "»");
            other.addLog("Союз с «" + city.name + "»");
            CityManager.markDirty(level);
            return ok(src, "Заключён союз с городом «" + other.name + "»!");
        }
        ALLY_REQUESTS.put(otherKey, myKey);
        ServerPlayer otherMayor = src.getServer().getPlayerList().getPlayer(other.mayor);
        if (otherMayor != null) {
            otherMayor.sendSystemMessage(Component.literal("Город «" + city.name + "» предлагает союз. Принять: /city ally " + city.name)
                    .withStyle(ChatFormatting.AQUA));
        }
        return ok(src, "Запрос на союз отправлен городу «" + other.name + "».");
    }

    private static int unally(CommandSourceStack src, String targetName) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        ServerLevel level = data(src);
        String otherKey = targetName.toLowerCase(Locale.ROOT);
        if (!city.allies.remove(otherKey)) return fail(src, "Этот город не в союзниках.");
        City other = CityManager.get(level, targetName);
        if (other != null) {
            other.allies.remove(city.name.toLowerCase(Locale.ROOT));
            other.addLog("Союз расторгнут: «" + city.name + "»");
        }
        city.addLog("Союз расторгнут: «" + targetName + "»");
        CityManager.markDirty(level);
        return ok(src, "Союз с «" + targetName + "» расторгнут.");
    }

    private static int enemy(CommandSourceStack src, String targetName) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        ServerLevel level = data(src);
        City other = CityManager.get(level, targetName);
        if (other == null) return fail(src, "Город «" + targetName + "» не найден.");
        if (other == city) return fail(src, "Нельзя объявить войну себе.");
        String myKey = city.name.toLowerCase(Locale.ROOT);
        String otherKey = other.name.toLowerCase(Locale.ROOT);
        city.allies.remove(otherKey);
        other.allies.remove(myKey);
        city.enemies.add(otherKey);
        city.addLog("Враг: «" + other.name + "»");
        CityManager.markDirty(level);
        return ok(src, "Город «" + other.name + "» отмечен как враждебный!");
    }

    private static int neutral(CommandSourceStack src, String targetName) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        if (!city.enemies.remove(targetName.toLowerCase(Locale.ROOT))) return fail(src, "Этот город не в списке врагов.");
        city.addLog("Нейтралитет: «" + targetName + "»");
        CityManager.markDirty(data(src));
        return ok(src, "С «" + targetName + "» снова нейтралитет.");
    }

    private static int diplomacy(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) return fail(src, "Ты не состоишь в городе.");
        String a = city.allies.isEmpty() ? "нет" : String.join(", ", city.allies);
        String e = city.enemies.isEmpty() ? "нет" : String.join(", ", city.enemies);
        return ok(src, "Дипломатия «" + city.name + "»\nСоюзники: " + a + "\nВраги: " + e);
    }

    // ---------- заместители ----------

    private static int deputyAdd(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = mayorCity(src, player);
        if (city == null) return 0;
        if (target.getUUID().equals(player.getUUID())) return fail(src, "Ты и так мэр.");
        if (!city.isMember(target.getUUID())) return fail(src, "Заместителем можно назначить только жителя города.");
        if (!city.deputies.add(target.getUUID())) return fail(src, "Этот игрок уже заместитель.");
        city.addLog("Назначен зам: " + target.getName().getString());
        CityManager.markDirty(data(src));
        target.sendSystemMessage(Component.literal("Тебя назначили заместителем мэра города «" + city.name + "».").withStyle(ChatFormatting.GOLD));
        return ok(src, "Назначен заместитель: " + target.getName().getString());
    }

    private static int deputyRemove(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = mayorCity(src, player);
        if (city == null) return 0;
        if (!city.deputies.remove(target.getUUID())) return fail(src, "Этот игрок не заместитель.");
        city.addLog("Снят зам: " + target.getName().getString());
        CityManager.markDirty(data(src));
        target.sendSystemMessage(Component.literal("С тебя сняли роль заместителя в городе «" + city.name + "».").withStyle(ChatFormatting.YELLOW));
        return ok(src, "Заместитель снят: " + target.getName().getString());
    }

    private static int deputyList(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) return fail(src, "Ты не состоишь в городе.");
        if (city.deputies.isEmpty()) return ok(src, "Заместителей нет. Назначить: /city deputy add <ник>");
        StringBuilder sb = new StringBuilder("Заместители «").append(city.name).append("»: ");
        boolean first = true;
        for (UUID id : city.deputies) {
            if (!first) sb.append(", ");
            sb.append(playerName(src.getServer(), id));
            first = false;
        }
        return ok(src, sb.toString());
    }

    // ---------- флаги ----------

    private static int setFlag(CommandSourceStack src, String name, String val) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        String v = val.toLowerCase(Locale.ROOT);
        boolean enabled;
        if (v.equals("on") || v.equals("true") || v.equals("1")) enabled = true;
        else if (v.equals("off") || v.equals("false") || v.equals("0")) enabled = false;
        else return fail(src, "Используй on или off.");

        switch (name.toLowerCase(Locale.ROOT)) {
            case "pvp" -> city.pvpEnabled = enabled;
            case "guest_interact" -> city.guestInteractEnabled = enabled;
            case "explosions" -> city.explosionsEnabled = enabled;
            case "public_home" -> city.publicHomeEnabled = enabled;
            case "mob_spawn" -> city.mobSpawnEnabled = enabled;
            case "mob_grief" -> city.mobGriefEnabled = enabled;
            default -> { return fail(src, "Доступные флаги: pvp, guest_interact, explosions, public_home, mob_spawn, mob_grief"); }
        }
        city.addLog("Флаг " + name + "=" + (enabled ? "ВКЛ" : "ВЫКЛ"));
        CityManager.markDirty(data(src));
        return ok(src, "Флаг «" + name + "» теперь: " + (enabled ? "ВКЛ" : "ВЫКЛ"));
    }

    // ---------- доверенные ----------

    private static int trust(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        if (target.getUUID().equals(player.getUUID())) return fail(src, "У тебя и так полный доступ.");
        if (city.isMember(target.getUUID())) return fail(src, "Этот игрок уже житель твоего города.");
        if (!city.trusted.add(target.getUUID())) return fail(src, "Этот игрок уже в списке доверенных.");
        city.addLog("/trust: " + target.getName().getString());
        CityManager.markDirty(data(src));
        target.sendSystemMessage(Component.literal("Тебе выдали доступ (/trust) в городе «" + city.name + "».").withStyle(ChatFormatting.AQUA));
        return ok(src, "Выдан доступ (/trust) игроку " + target.getName().getString() + ".");
    }

    private static int untrust(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        if (!city.trusted.remove(target.getUUID())) return fail(src, "Этого игрока нет в списке доверенных.");
        city.addLog("/untrust: " + target.getName().getString());
        CityManager.markDirty(data(src));
        target.sendSystemMessage(Component.literal("У тебя забрали доступ (/trust) в городе «" + city.name + "».").withStyle(ChatFormatting.YELLOW));
        return ok(src, "Доступ отозван у игрока " + target.getName().getString() + ".");
    }

    private static int listTrusted(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) return fail(src, "Ты не состоишь в городе.");
        if (city.trusted.isEmpty()) return ok(src, "Доверенных пока нет. Выдать: /trust <ник>");
        StringBuilder sb = new StringBuilder("Доверенные «").append(city.name).append("»: ");
        boolean first = true;
        for (UUID id : city.trusted) {
            if (!first) sb.append(", ");
            sb.append(playerName(src.getServer(), id));
            first = false;
        }
        return ok(src, sb.toString());
    }

    // ---------- дом и варп ----------

    private static int setHome(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        if (player.level().dimension() != Level.OVERWORLD) return fail(src, "Точку дома можно задать только в обычном мире.");
        ChunkPos chunk = new ChunkPos(player.blockPosition());
        if (!city.owns(chunk)) return fail(src, "Встань внутрь заклеймленного чанка города.");
        city.setHome(player.getX(), player.getY(), player.getZ());
        CityManager.markDirty(data(src));
        return ok(src, "Точка /city home установлена!");
    }

    private static int teleportToCity(CommandSourceStack src, ServerPlayer player, City city) {
        if (!city.hasHome) return fail(src, "Точка дома города «" + city.name + "» ещё не задана.");
        long combatLeft = CityProtection.combatSecondsLeft(player.getUUID());
        if (combatLeft > 0) return fail(src, "Нельзя телепортироваться во время боя! Подожди " + combatLeft + " сек.");
        long cdMs = FactionConfig.CITY_HOME_COOLDOWN_SECONDS.get() * 1000L;
        long now = System.currentTimeMillis();
        Long last = HOME_COOLDOWN.get(player.getUUID());
        if (last != null && now - last < cdMs) {
            return fail(src, "Подожди ещё " + ((cdMs - (now - last) + 999) / 1000) + " сек.");
        }
        HOME_COOLDOWN.put(player.getUUID(), now);
        player.teleportTo(data(src), city.homeX, city.homeY, city.homeZ, player.getYRot(), player.getXRot());
        return ok(src, "Телепортация в город «" + city.name + "»!");
    }

    private static int home(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) return fail(src, "Ты не состоишь в городе.");
        return teleportToCity(src, player, city);
    }

    private static int warp(CommandSourceStack src, String name) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = CityManager.get(data(src), name);
        if (city == null) return fail(src, "Город «" + name + "» не найден.");
        if (!city.publicHomeEnabled && !city.isMemberOrTrusted(player.getUUID()) && !CityProtection.isBypass(player.getUUID())) {
            return fail(src, "У города «" + city.name + "» закрыт публичный варп (флаг public_home).");
        }
        return teleportToCity(src, player, city);
    }

    // ---------- инфо, лог, список, карта, границы, админ ----------

    private static String formatCityInfo(MinecraftServer server, City city) {
        long shield = city.shieldMinutesLeft();
        return "Город «" + city.name + "»" + (shield > 0 ? " [Щит: " + shield + "м]" : "") + "\n"
                + (city.motd != null && !city.motd.isBlank() ? "MOTD: " + city.motd + "\n" : "")
                + "Мэр: " + playerName(server, city.mayor) + " | Замов: " + city.deputies.size() + "\n"
                + "Жителей: " + city.members.size() + " | Доверенных: " + city.trusted.size() + "\n"
                + "Чанков: " + city.claimedChunks.size() + "/" + city.chunkLimit()
                + " | Осады (П/З): " + city.siegeWins + "/" + city.siegeDefenses + "\n"
                + "Флаги: PvP=" + (city.pvpEnabled ? "ВКЛ" : "ВЫКЛ")
                + ", guest=" + (city.guestInteractEnabled ? "ВКЛ" : "ВЫКЛ")
                + ", boom=" + (city.explosionsEnabled ? "ВКЛ" : "ВЫКЛ")
                + ", warp=" + (city.publicHomeEnabled ? "ВКЛ" : "ВЫКЛ")
                + ", mobs=" + (city.mobSpawnEnabled ? "ВКЛ" : "ВЫКЛ")
                + ", grief=" + (city.mobGriefEnabled ? "ВКЛ" : "ВЫКЛ");
    }

    private static int rename(CommandSourceStack src, String newName) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = mayorCity(src, player);
        if (city == null) return 0;
        if (newName.length() < 2 || newName.length() > 24) return fail(src, "Длина названия: от 2 до 24 символов.");
        String oldName = city.name;
        if (!CityManager.rename(data(src), oldName, newName)) {
            return fail(src, "Город с таким названием уже существует.");
        }
        city.addLog("Переименован: " + oldName + " -> " + newName);
        CityManager.markDirty(data(src));
        return ok(src, "Город переименован в «" + newName + "»!");
    }

    private static int setMotd(CommandSourceStack src, String text) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        city.motd = text.trim();
        city.addLog(city.motd.isEmpty() ? "MOTD очищен" : "Обновлён MOTD");
        CityManager.markDirty(data(src));
        return ok(src, city.motd.isEmpty() ? "Доска объявлений (MOTD) очищена." : "MOTD установлен: " + city.motd);
    }

    private static int broadcast(CommandSourceStack src, String text) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = managerCity(src, player);
        if (city == null) return 0;
        Component line = Component.literal("[" + city.name + " ОБЪЯВЛЕНИЕ] ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(text).withStyle(ChatFormatting.WHITE));
        for (ServerPlayer sp : src.getServer().getPlayerList().getPlayers()) {
            if (city.isMemberOrTrusted(sp.getUUID())) sp.sendSystemMessage(line);
        }
        return 1;
    }

    private static int siege(CommandSourceStack src, String targetName) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City attacker = managerCity(src, player);
        if (attacker == null) return 0;
        City defender = CityManager.get(data(src), targetName);
        if (defender == null) return fail(src, "Город «" + targetName + "» не найден.");
        if (player.level().dimension() != Level.OVERWORLD) return fail(src, "Осады доступны только в обычном мире.");
        String err = SiegeManager.startSiege(src.getServer(), attacker, defender, new ChunkPos(player.blockPosition()), player);
        if (err != null) return fail(src, err);
        return 1;
    }

    private static int top(CommandSourceStack src) {
        List<City> cities = new ArrayList<>(CityManager.allCities(data(src)));
        if (cities.isEmpty()) return ok(src, "На сервере пока нет городов.");
        cities.sort((a, b) -> {
            int scoreA = a.claimedChunks.size() + a.members.size() * 5 + a.siegeWins * 20;
            int scoreB = b.claimedChunks.size() + b.members.size() * 5 + b.siegeWins * 20;
            return Integer.compare(scoreB, scoreA);
        });
        StringBuilder sb = new StringBuilder("Топ городов:\n");
        int lim = Math.min(10, cities.size());
        for (int i = 0; i < lim; i++) {
            City c = cities.get(i);
            sb.append(i + 1).append(". ").append(c.name)
                    .append(" — чанков: ").append(c.claimedChunks.size())
                    .append(", жит.: ").append(c.members.size())
                    .append(", осады П/З: ").append(c.siegeWins).append('/').append(c.siegeDefenses).append('\n');
        }
        return ok(src, sb.toString().trim());
    }

    private static int adminTp(CommandSourceStack src, String name) throws CommandSyntaxException {
        ServerPlayer admin = src.getPlayerOrException();
        ServerLevel ow = data(src);
        City city = CityManager.get(ow, name);
        if (city == null) return fail(src, "Город «" + name + "» не найден.");
        if (city.hasHome) {
            admin.teleportTo(ow, city.homeX, city.homeY, city.homeZ, admin.getYRot(), admin.getXRot());
        } else if (!city.claimedChunks.isEmpty()) {
            long packed = city.claimedChunks.iterator().next();
            int x = (ChunkPos.getX(packed) << 4) + 8;
            int z = (ChunkPos.getZ(packed) << 4) + 8;
            int y = ow.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            admin.teleportTo(ow, x + 0.5, y + 1.0, z + 0.5, admin.getYRot(), admin.getXRot());
        }
        return ok(src, "Админ: телепорт в «" + city.name + "».");
    }

    private static int adminExport(CommandSourceStack src) {
        try {
            Collection<City> cities = CityManager.allCities(data(src));
            List<Map<String, Object>> out = new ArrayList<>();
            for (City c : cities) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", c.name);
                m.put("mayor", c.mayor.toString());
                m.put("motd", c.motd);
                m.put("members", c.members.size());
                m.put("deputies", c.deputies.size());
                m.put("trusted", c.trusted.size());
                m.put("chunks", c.claimedChunks.size());
                m.put("allies", c.allies);
                m.put("enemies", c.enemies);
                m.put("siegeWins", c.siegeWins);
                m.put("siegeDefenses", c.siegeDefenses);
                out.add(m);
            }
            Path dir = Path.of("config");
            Files.createDirectories(dir);
            Path file = dir.resolve("factionsmod-cities-backup.json");
            String json = new GsonBuilder().setPrettyPrinting().create().toJson(out);
            Files.writeString(file, json, StandardCharsets.UTF_8);
            return ok(src, "Бэкап сохранён: " + file.toAbsolutePath() + " (городов: " + out.size() + ")");
        } catch (Exception e) {
            return fail(src, "Ошибка экспорта: " + e.getMessage());
        }
    }

    private static int info(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) return fail(src, "Ты не состоишь в городе.");
        return ok(src, formatCityInfo(src.getServer(), city));
    }

    private static int adminInfo(CommandSourceStack src, String name) {
        City city = CityManager.get(data(src), name);
        if (city == null) return fail(src, "Город «" + name + "» не найден.");
        return ok(src, formatCityInfo(src.getServer(), city));
    }

    private static int adminDelete(CommandSourceStack src, String name) {
        if (!CityManager.exists(data(src), name)) return fail(src, "Город «" + name + "» не найден.");
        CityManager.delete(data(src), name);
        return ok(src, "Админ: город «" + name + "» удалён.");
    }

    private static int showLog(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        City city = CityManager.cityOf(data(src), player.getUUID());
        if (city == null) return fail(src, "Ты не состоишь в городе.");
        if (city.eventLog.isEmpty()) return ok(src, "Журнал событий пуст.");
        return ok(src, "Журнал «" + city.name + "»:\n" + String.join("\n", city.eventLog));
    }

    private static int list(CommandSourceStack src) {
        Collection<City> cities = CityManager.allCities(data(src));
        if (cities.isEmpty()) return ok(src, "На сервере пока нет городов.");
        StringBuilder sb = new StringBuilder("Города сервера (").append(cities.size()).append("):\n");
        for (City c : cities) {
            sb.append("• ").append(c.name)
                    .append(" — жит.: ").append(c.members.size())
                    .append(", чанков: ").append(c.claimedChunks.size()).append('/').append(c.chunkLimit())
                    .append(c.publicHomeEnabled ? " [WARP]" : "").append('\n');
        }
        return ok(src, sb.toString().trim());
    }

    private static int map(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (player.level().dimension() != Level.OVERWORLD) return fail(src, "Карта городов доступна только в обычном мире.");
        ServerLevel overworld = data(src);
        ChunkPos center = new ChunkPos(player.blockPosition());
        UUID id = player.getUUID();
        City myCity = CityManager.cityOf(overworld, id);
        int radius = 4;

        player.sendSystemMessage(Component.literal("Карта (■ ты, + свой, T довер., A союз, ! враг, X чужой, S спаун, · свободно):")
                .withStyle(ChatFormatting.GRAY));
        for (int dz = -radius; dz <= radius; dz++) {
            MutableComponent row = Component.literal("");
            for (int dx = -radius; dx <= radius; dx++) {
                ChunkPos pos = new ChunkPos(center.x + dx, center.z + dz);
                if (dx == 0 && dz == 0) { row.append(Component.literal("■ ").withStyle(ChatFormatting.YELLOW)); continue; }
                City c = CityManager.cityAt(overworld, pos);
                if (c != null) {
                    if (c.isMember(id)) row.append(Component.literal("+ ").withStyle(ChatFormatting.GREEN));
                    else if (c.isTrusted(id)) row.append(Component.literal("T ").withStyle(ChatFormatting.AQUA));
                    else if (myCity != null && myCity.isAlly(c.name)) row.append(Component.literal("A ").withStyle(ChatFormatting.BLUE));
                    else if (myCity != null && myCity.isEnemy(c.name)) row.append(Component.literal("! ").withStyle(ChatFormatting.DARK_RED));
                    else row.append(Component.literal("X ").withStyle(ChatFormatting.RED));
                } else if (TerritoryManager.territoryAt((pos.x << 4) + 8.0, (pos.z << 4) + 8.0) == null) {
                    row.append(Component.literal("S ").withStyle(ChatFormatting.WHITE));
                } else {
                    row.append(Component.literal("· ").withStyle(ChatFormatting.DARK_GRAY));
                }
            }
            player.sendSystemMessage(row);
        }
        return 1;
    }

    private static int border(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (!(player.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return fail(src, "Границы городов видны только в обычном мире.");
        }
        ChunkPos center = new ChunkPos(player.blockPosition());
        City target = CityManager.cityAt(level, center);
        if (target == null) target = CityManager.cityOf(level, player.getUUID());
        if (target == null) return fail(src, "Встань в город или вступи в него, чтобы увидеть границы.");

        double y = player.getY() + 1.0;
        int shown = 0;
        for (long packed : target.claimedChunks) {
            int cx = ChunkPos.getX(packed);
            int cz = ChunkPos.getZ(packed);
            if (Math.abs(cx - center.x) > 4 || Math.abs(cz - center.z) > 4) continue;
            int minX = cx << 4, minZ = cz << 4;
            if (!target.owns(new ChunkPos(cx, cz - 1))) drawEdge(level, player, minX, minZ, minX + 16, minZ, y);
            if (!target.owns(new ChunkPos(cx, cz + 1))) drawEdge(level, player, minX, minZ + 16, minX + 16, minZ + 16, y);
            if (!target.owns(new ChunkPos(cx - 1, cz))) drawEdge(level, player, minX, minZ, minX, minZ + 16, y);
            if (!target.owns(new ChunkPos(cx + 1, cz))) drawEdge(level, player, minX + 16, minZ, minX + 16, minZ + 16, y);
            shown++;
        }
        return ok(src, "Подсвечены границы «" + target.name + "» (чанков рядом: " + shown + ").");
    }

    private static void drawEdge(ServerLevel level, ServerPlayer player, int x1, int z1, int x2, int z2, double y) {
        for (int i = 0; i <= 8; i++) {
            double t = i / 8.0;
            level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, false, x1 + (x2 - x1) * t, y, z1 + (z2 - z1) * t, 1, 0, 0.2, 0, 0);
        }
    }

    private static int bypass(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        boolean on = CityProtection.toggleBypass(player.getUUID());
        return ok(src, on ? "Режим обхода приватов ВКЛЮЧЁН." : "Режим обхода приватов выключен.");
    }
}
