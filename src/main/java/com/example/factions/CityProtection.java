package com.example.factions;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Единое место правил приватов, флагов города и боевой метки (combat tag).
 * Жители и доверенные игроки (/trust) имеют полный доступ.
 */
public final class CityProtection {

    private static final Set<UUID> BYPASS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> COMBAT_TAG_UNTIL = new ConcurrentHashMap<>();

    private CityProtection() {}

    public static boolean toggleBypass(UUID id) {
        if (BYPASS.remove(id)) return false;
        BYPASS.add(id);
        return true;
    }

    public static boolean isBypass(UUID id) {
        return BYPASS.contains(id);
    }

    public static void tagCombat(UUID playerId) {
        long secs = FactionConfig.COMBAT_TAG_SECONDS.get();
        if (secs <= 0) return;
        COMBAT_TAG_UNTIL.put(playerId, System.currentTimeMillis() + secs * 1000L);
    }

    public static long combatSecondsLeft(UUID playerId) {
        Long until = COMBAT_TAG_UNTIL.get(playerId);
        if (until == null) return 0;
        long leftMs = until - System.currentTimeMillis();
        if (leftMs <= 0) {
            COMBAT_TAG_UNTIL.remove(playerId);
            return 0;
        }
        return (leftMs + 999) / 1000;
    }

    public static void clearCombat(UUID playerId) {
        COMBAT_TAG_UNTIL.remove(playerId);
    }

    public static City cityAt(LevelAccessor level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) return null;
        if (serverLevel.dimension() != Level.OVERWORLD) return null;
        return CityManager.cityAt(serverLevel, new ChunkPos(pos));
    }

    /** Город в этой точке, если игрок там чужой (не житель, не доверенный, не bypass). Иначе null. */
    public static City foreignCity(ServerPlayer player, BlockPos pos) {
        City city = cityAt(player.level(), pos);
        if (city == null) return null;
        if (city.isMemberOrTrusted(player.getUUID())) return null;
        if (BYPASS.contains(player.getUUID())) return null;
        return city;
    }

    /** true = действие надо запретить (и игроку уже показано сообщение). */
    public static boolean deny(ServerPlayer player, BlockPos... positions) {
        for (BlockPos pos : positions) {
            City city = foreignCity(player, pos);
            if (city != null) {
                player.displayClientMessage(Component.literal(
                        "Город «" + city.name + "»: здесь можно только ходить, смотреть и драться.")
                        .withStyle(ChatFormatting.RED), true);
                return true;
            }
        }
        return false;
    }

    public static boolean isGuestInteractBlock(Block block) {
        return block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock
                || block instanceof ButtonBlock
                || block instanceof LeverBlock;
    }

    public static boolean isPvpBlocked(LevelAccessor level, BlockPos pos) {
        City city = cityAt(level, pos);
        return city != null && !city.pvpEnabled;
    }

    /** Жидкость не должна затекать в город извне (и из одного города в другой). */
    public static boolean fluidBlocked(LevelAccessor level, BlockPos from, BlockPos to) {
        City target = cityAt(level, to);
        if (target == null) return false;
        return cityAt(level, from) != target;
    }

    /** Эти цели можно бить даже в чужом городе (с учётом флага PvP). */
    public static boolean fightable(Entity entity) {
        return entity instanceof Player || entity instanceof Enemy;
    }
}
