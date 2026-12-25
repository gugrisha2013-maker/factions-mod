package com.example.factions;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Ограничения по фракциям, баффы, границы территорий, команды /faction и /city. */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class FactionEventHandler {

    private static final List<String> FACTION_IDS = List.of("novizna", "steampunk", "magic");
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_FACTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(FACTION_IDS, builder);

    // Анти-спам сообщений о блокировке (раз в 1.5 сек на игрока)
    private static final Map<UUID, Long> LAST_BLOCK_MSG_MS = new ConcurrentHashMap<>();
    private static final long BLOCK_MSG_COOLDOWN_MS = 1500L;

    // ---------- запреты чужой фракции ----------

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(event.getLevel().getBlockState(event.getPos()).getBlock());
        if (!FactionManager.canUse(player, id)) {
            event.setCanceled(true);
            blockedMessage(player, id);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (!FactionManager.canUse(player, id)) {
            event.setCanceled(true);
            blockedMessage(player, id);
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock());
        if (!FactionManager.canUse(player, id)) {
            event.setCanceled(true);
            blockedMessage(player, id);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(event.getTarget().getType());
        if (!FactionManager.canUse(player, id)) {
            event.setCanceled(true);
            blockedMessage(player, id);
        }
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (!event.isMounting()) return;
        if (!(event.getEntityMounting() instanceof ServerPlayer player)) return;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntityBeingMounted().getType());
        if (!FactionManager.canUse(player, id)) {
            event.setCanceled(true);
            blockedMessage(player, id);
        }
    }

    /** Раз в секунду выкидываем из рук/брони/курсов то, чем игрок пользоваться не может. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 20 != 0) return;

        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.isEmpty()) continue;

            ResourceLocation id = BuiltInRegistries.ITEM.getKey(held.getItem());
            if (FactionManager.canUse(player, id)) continue;

            if (!player.getInventory().add(held.copy())) {
                player.drop(held.copy(), false);
            }
            player.setItemInHand(hand, ItemStack.EMPTY);
            blockedMessage(player, id);
        }

        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack worn = player.getItemBySlot(slot);
            if (worn.isEmpty()) continue;

            ResourceLocation id = BuiltInRegistries.ITEM.getKey(worn.getItem());
            if (FactionManager.canUse(player, id)) continue;

            player.setItemSlot(slot, ItemStack.EMPTY);
            if (!player.getInventory().add(worn.copy())) {
                player.drop(worn.copy(), false);
            }
            blockedMessage(player, id);
        }

        if (ModList.get().isLoaded("curios")) {
            CuriosIntegration.enforce(player);
        }
    }

    // ---------- баффы на своей территории ----------

    @SubscribeEvent
    public static void onFactionBuffs(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 20 != 0) return;

        Faction faction = FactionManager.get(player);
        if (faction == null || !TerritoryManager.isInOwnTerritory(player)) return;

        if (faction == Faction.STEAMPUNK) {
            // Обновляем только когда осталось мало времени, чтобы бонусные сердечки не мигали
            MobEffectInstance current = player.getEffect(MobEffects.HEALTH_BOOST);
            if (current == null || current.getDuration() < 40 || current.getAmplifier() < 1) {
                player.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 100, 1, false, false, true));
            }
        }
        if (faction == Faction.NOVIZNA) {
            NoviznaEnergyBuff.apply(player);
        }
        if (faction == Faction.MAGIC && ModList.get().isLoaded("ars_nouveau")) {
            ArsNouveauManaBuff.apply(player);
        }
    }

    // ---------- частицы на границах территорий ----------

    private static final double BORDER_VIEW_DISTANCE = 40.0;
    private static final double PARTICLE_STEP = 2.0;
    private static final double LINE_LENGTH = 30.0;

    @SubscribeEvent
    public static void onBorderParticles(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 40 != 0) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        double x = player.getX();
        double z = player.getZ();
        double y = player.getY() + 1.0;

        double spawnRadius = FactionConfig.SPAWN_RADIUS.get();
        double dist = Math.sqrt(x * x + z * z);

        if (spawnRadius > 0 && Math.abs(dist - spawnRadius) < BORDER_VIEW_DISTANCE) {
            double playerAngle = Math.atan2(z, x);
            double angularStep = PARTICLE_STEP / spawnRadius;
            double angularRange = LINE_LENGTH / spawnRadius;
            for (double a = -angularRange; a <= angularRange; a += angularStep) {
                double angle = playerAngle + a;
                double px = Math.cos(angle) * spawnRadius;
                double pz = Math.sin(angle) * spawnRadius;
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.END_ROD, false,
                        px, y, pz, 1, 0, 0, 0, 0);
            }
        }

        double offset = Math.toRadians(FactionConfig.ROTATION_OFFSET.get());
        for (int i = 0; i < 3; i++) {
            double lineAngle = offset + Math.toRadians(120.0 * i);
            double dx = Math.cos(lineAngle);
            double dz = Math.sin(lineAngle);

            double t = x * dx + z * dz;
            if (t < spawnRadius) continue;

            double projX = dx * t;
            double projZ = dz * t;
            double perpDist = Math.sqrt((x - projX) * (x - projX) + (z - projZ) * (z - projZ));
            if (perpDist > BORDER_VIEW_DISTANCE) continue;

            for (double s = t - LINE_LENGTH; s <= t + LINE_LENGTH; s += PARTICLE_STEP) {
                if (s < spawnRadius) continue;
                double px = dx * s;
                double pz = dz * s;
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.END_ROD, false,
                        px, y, pz, 1, 0, 0, 0, 0);
            }
        }
    }

    // ---------- вход/выход и команды ----------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Faction faction = FactionManager.get(player);
        if (faction == null) {
            player.sendSystemMessage(Component.literal("Добро пожаловать! Выбери фракцию: /faction choose <novizna|steampunk|magic> (гайдбук: /faction guide)"));
        } else {
            player.sendSystemMessage(Component.literal("Твоя фракция: " + faction.displayName + " (гайдбук: /faction guide)").withStyle(faction.color));
        }

        // Автовыдача гайдбука новым игрокам один раз
        if (FactionConfig.GIVE_GUIDE_ON_FIRST_JOIN.get() && !FactionManager.hasReceivedGuide(player)) {
            FactionManager.markGuideReceived(player);
            giveGuide(player);
        }

        // Показать MOTD города, если игрок состоит в нём
        City city = CityManager.cityOf(player.server.overworld(), player.getUUID());
        if (city != null && city.motd != null && !city.motd.isBlank()) {
            player.sendSystemMessage(Component.literal("[" + city.name + " MOTD] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(city.motd).withStyle(ChatFormatting.WHITE)));
        }

        player.refreshDisplayName();
        player.refreshTabListName();
    }

    @SubscribeEvent
    public static void onTabName(PlayerEvent.TabListNameFormat event) {
        if (!FactionConfig.SHOW_FACTION_IN_TAB.get()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Faction f = FactionManager.get(player);
        if (f == null) return;
        event.setDisplayName(Component.literal("[" + f.displayName + "] ").withStyle(f.color)
                .append(Component.literal(player.getGameProfile().getName()).withStyle(ChatFormatting.WHITE)));
    }

    @SubscribeEvent
    public static void onDisplayName(PlayerEvent.NameFormat event) {
        if (!FactionConfig.SHOW_FACTION_IN_TAB.get()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Faction f = FactionManager.get(player);
        if (f == null) return;
        event.setDisplayName(Component.literal("[" + f.displayName + "] ").withStyle(f.color)
                .append(Component.literal(player.getGameProfile().getName()).withStyle(ChatFormatting.WHITE)));
    }

    @SubscribeEvent
    public static void onPvpDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        if (event.getSource().getEntity() instanceof ServerPlayer killer && !killer.getUUID().equals(victim.getUUID())) {
            FactionManager.addKill(killer);
            FactionManager.addDeath(victim);
        }
    }

    static void giveGuide(ServerPlayer player) {
        var book = GuideBook.create();
        if (!player.getInventory().add(book)) player.drop(book, false);
        player.sendSystemMessage(Component.literal("Выдан гайдбук «Гайд FactionsMod v" + GuideBook.GUIDE_VERSION + "»!")
                .withStyle(ChatFormatting.AQUA));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_BLOCK_MSG_MS.remove(id);
        CityProtection.cleanup(id);
        CityCommands.cleanupPlayer(id);
    }

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        if (!FactionConfig.SHOW_FACTION_PREFIX_IN_CHAT.get()) return;
        ServerPlayer player = event.getPlayer();
        Faction faction = FactionManager.get(player);
        if (faction == null) return;

        Component decorated = Component.literal("[" + faction.displayName + "] ").withStyle(faction.color)
                .append(Component.literal(player.getName().getString()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(event.getMessage().copy().withStyle(ChatFormatting.WHITE));
        event.setCanceled(true);
        player.server.getPlayerList().broadcastSystemMessage(decorated, false);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("faction")
                .then(Commands.literal("guide").executes(ctx -> {
                    giveGuide(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("top").executes(ctx -> {
                    var players = new java.util.ArrayList<>(ctx.getSource().getServer().getPlayerList().getPlayers());
                    players.sort((a, b) -> Integer.compare(FactionManager.getKills(b), FactionManager.getKills(a)));
                    StringBuilder sb = new StringBuilder("Топ бойцов онлайн (PvP K/D):\n");
                    int lim = Math.min(10, players.size());
                    for (int i = 0; i < lim; i++) {
                        ServerPlayer sp = players.get(i);
                        Faction f = FactionManager.get(sp);
                        int k = FactionManager.getKills(sp);
                        int d = FactionManager.getDeaths(sp);
                        sb.append(i + 1).append(". ").append(sp.getName().getString())
                                .append(f != null ? " [" + f.displayName + "]" : "")
                                .append(" — ").append(k).append(" / ").append(d).append('\n');
                    }
                    String text = sb.toString().trim();
                    ctx.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GOLD), false);
                    return 1;
                }))
                .then(Commands.literal("info").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    Faction f = FactionManager.get(player);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        f == null ? "Фракция не выбрана." : "Твоя фракция: " + f.displayName + " (" + f.description + ")"
                    ), false);
                    return 1;
                }))
                .then(Commands.literal("stats").executes(ctx -> {
                    var server = ctx.getSource().getServer();
                    ServerLevel overworld = server.overworld();

                    Map<Faction, Integer> onlineCount = new EnumMap<>(Faction.class);
                    Map<Faction, Integer> cityCount = new EnumMap<>(Faction.class);
                    Map<Faction, Integer> chunkCount = new EnumMap<>(Faction.class);
                    for (Faction f : Faction.values()) {
                        onlineCount.put(f, 0);
                        cityCount.put(f, 0);
                        chunkCount.put(f, 0);
                    }

                    for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                        Faction pf = FactionManager.get(sp);
                        if (pf != null) onlineCount.merge(pf, 1, Integer::sum);
                    }
                    for (City city : CityManager.allCities(overworld)) {
                        if (city.claimedChunks.isEmpty()) continue;
                        long anyChunk = city.claimedChunks.iterator().next();
                        int cx = net.minecraft.world.level.ChunkPos.getX(anyChunk);
                        int cz = net.minecraft.world.level.ChunkPos.getZ(anyChunk);
                        Faction cf = TerritoryManager.territoryAt((cx << 4) + 8.0, (cz << 4) + 8.0);
                        if (cf != null) {
                            cityCount.merge(cf, 1, Integer::sum);
                            chunkCount.merge(cf, city.claimedChunks.size(), Integer::sum);
                        }
                    }

                    StringBuilder sb = new StringBuilder("Статистика фракций:\n");
                    for (Faction f : Faction.values()) {
                        sb.append("• ").append(f.displayName)
                                .append(" — онлайн: ").append(onlineCount.get(f))
                                .append(", городов: ").append(cityCount.get(f))
                                .append(", чанков: ").append(chunkCount.get(f)).append('\n');
                    }
                    String text = sb.toString().trim();
                    ctx.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.AQUA), false);
                    return 1;
                }))
                .then(Commands.literal("choose")
                    .then(Commands.argument("id", StringArgumentType.word())
                        .suggests(SUGGEST_FACTIONS)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            if (FactionManager.hasChosen(player)) {
                                ctx.getSource().sendFailure(Component.literal("Фракция уже выбрана. Изменить может только админ."));
                                return 0;
                            }
                            Faction faction = Faction.byId(StringArgumentType.getString(ctx, "id"));
                            if (faction == null) {
                                ctx.getSource().sendFailure(Component.literal("Неверная фракция. novizna / steampunk / magic"));
                                return 0;
                            }
                            FactionManager.set(player, faction);
                            ctx.getSource().sendSuccess(() -> Component.literal("Выбрана фракция: " + faction.displayName)
                                    .withStyle(faction.color), false);
                            return 1;
                        }))
                )
                .then(Commands.literal("admin")
                    .requires(src -> src.hasPermission(2))
                    .then(Commands.literal("set")
                        .then(Commands.argument("target", EntityArgument.player())
                            .then(Commands.argument("id", StringArgumentType.word())
                                .suggests(SUGGEST_FACTIONS)
                                .executes(ctx -> {
                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                                    Faction faction = Faction.byId(StringArgumentType.getString(ctx, "id"));
                                    if (faction == null) {
                                        ctx.getSource().sendFailure(Component.literal("Неверная фракция."));
                                        return 0;
                                    }
                                    FactionManager.set(target, faction);
                                    target.sendSystemMessage(Component.literal("Администратор назначил фракцию: " + faction.displayName));
                                    ctx.getSource().sendSuccess(() -> Component.literal(target.getName().getString() + " -> " + faction.displayName), true);
                                    return 1;
                                }))
                        )
                    )
                    .then(Commands.literal("reset")
                        .then(Commands.argument("target", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                            FactionManager.set(target, null);
                            target.sendSystemMessage(Component.literal("Фракция сброшена администратором."));
                            ctx.getSource().sendSuccess(() -> Component.literal("Сброшено: " + target.getName().getString()), true);
                            return 1;
                        }))
                    )
                    .then(Commands.literal("spy").executes(ctx -> {
                        ServerPlayer admin = ctx.getSource().getPlayerOrException();
                        boolean on = CityProtection.toggleSpy(admin.getUUID());
                        ctx.getSource().sendSuccess(() -> Component.literal(
                                on ? "Шпион-чат (/fc и /cc) ВКЛЮЧЁН." : "Шпион-чат выключен."), false);
                        return 1;
                    }))
                    .then(Commands.literal("event")
                        .then(Commands.literal("start").executes(ctx -> {
                            boolean ok = CaptureEventManager.startEvent(ctx.getSource().getServer());
                            if (!ok) {
                                ctx.getSource().sendFailure(Component.literal("Событие уже идёт!"));
                                return 0;
                            }
                            return 1;
                        }))
                        .then(Commands.literal("stop").executes(ctx -> {
                            CaptureEventManager.stopEvent(ctx.getSource().getServer(), true);
                            return 1;
                        }))
                    )
                )
        );

        // Фракционный чат /fc <сообщение>
        event.getDispatcher().register(
            Commands.literal("fc")
                .then(Commands.argument("message", StringArgumentType.greedyString())
                    .executes(ctx -> {
                        ServerPlayer sender = ctx.getSource().getPlayerOrException();
                        Faction faction = FactionManager.get(sender);
                        if (faction == null) {
                            ctx.getSource().sendFailure(Component.literal("Сначала выбери фракцию."));
                            return 0;
                        }
                        String msg = StringArgumentType.getString(ctx, "message");
                        Component line = Component.literal("[Фракция " + faction.displayName + "] ").withStyle(faction.color)
                                .append(Component.literal(sender.getName().getString() + ": ").withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(msg).withStyle(ChatFormatting.GRAY));
                        for (ServerPlayer sp : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                            if (FactionManager.get(sp) == faction || CityProtection.isSpy(sp.getUUID())) {
                                sp.sendSystemMessage(line);
                            }
                        }
                        return 1;
                    }))
        );

        // Городской чат /cc <сообщение>
        event.getDispatcher().register(
            Commands.literal("cc")
                .then(Commands.argument("message", StringArgumentType.greedyString())
                    .executes(ctx -> {
                        ServerPlayer sender = ctx.getSource().getPlayerOrException();
                        City city = CityManager.cityOf(ctx.getSource().getServer().overworld(), sender.getUUID());
                        if (city == null) {
                            ctx.getSource().sendFailure(Component.literal("Ты не состоишь в городе."));
                            return 0;
                        }
                        String msg = StringArgumentType.getString(ctx, "message");
                        Component line = Component.literal("[Город " + city.name + "] ").withStyle(ChatFormatting.GREEN)
                                .append(Component.literal(sender.getName().getString() + ": ").withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(msg).withStyle(ChatFormatting.GRAY));
                        for (ServerPlayer sp : ctx.getSource().getServer().getPlayerList().getPlayers()) {
                            if (city.isMember(sp.getUUID()) || CityProtection.isSpy(sp.getUUID())) {
                                sp.sendSystemMessage(line);
                            }
                        }
                        return 1;
                    }))
        );

        // Алиас /fguide
        event.getDispatcher().register(
            Commands.literal("fguide").executes(ctx -> {
                giveGuide(ctx.getSource().getPlayerOrException());
                return 1;
            })
        );

        CityCommands.register(event.getDispatcher());
    }

    public static void blockedMessage(ServerPlayer player, ResourceLocation id) {
        long now = System.currentTimeMillis();
        Long last = LAST_BLOCK_MSG_MS.get(player.getUUID());
        if (last != null && now - last < BLOCK_MSG_COOLDOWN_MS) return;
        LAST_BLOCK_MSG_MS.put(player.getUUID(), now);

        Faction owner = FactionConfig.ownerOf(id.toString());
        String ownerName = owner != null ? owner.displayName : "другой фракции";
        player.displayClientMessage(Component.literal(
                "Это относится к фракции «" + ownerName + "». Тебе недоступно.")
                .withStyle(ChatFormatting.RED), true);
    }
}
