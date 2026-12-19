package com.example.factions;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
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
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Ограничения по фракциям, баффы, границы территорий, команды /faction. */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class FactionEventHandler {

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
            player.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 60, 1, false, false, true));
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

    // ---------- вход и команды ----------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Faction faction = FactionManager.get(player);
        if (faction == null) {
            player.sendSystemMessage(Component.literal("Добро пожаловать! Выбери фракцию: /faction choose <novizna|steampunk|magic>"));
        } else {
            player.sendSystemMessage(Component.literal("Твоя фракция: " + faction.displayName));
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("faction")
                .then(Commands.literal("info").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    Faction f = FactionManager.get(player);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        f == null ? "Фракция не выбрана." : "Твоя фракция: " + f.displayName + " (" + f.description + ")"
                    ), false);
                    return 1;
                }))
                .then(Commands.literal("choose")
                    .then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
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
                        ctx.getSource().sendSuccess(() -> Component.literal("Выбрана фракция: " + faction.displayName), false);
                        return 1;
                    }))
                )
                .then(Commands.literal("admin")
                    .requires(src -> src.hasPermission(2))
                    .then(Commands.literal("set")
                        .then(Commands.argument("target", EntityArgument.player())
                            .then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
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
                )
        );

        CityCommands.register(event.getDispatcher());
    }

    static void blockedMessage(ServerPlayer player, ResourceLocation id) {
        Faction owner = FactionConfig.ownerOf(id.toString());
        String ownerName = owner != null ? owner.displayName : "другой фракции";
        player.sendSystemMessage(Component.literal("Это относится к фракции «" + ownerName + "». Тебе недоступно."));
    }
}
