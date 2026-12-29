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
 * Единое место правил приватов, флагов, союзной защиты, combat tag и spy-режима админа.
 */
public final class CityProtection {

    private static final Set<UUID> BYPASS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> SPY = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> AUTOCLAIM = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> COMBAT_TAG_UNTIL = new ConcurrentHashMap<>();

    private CityProtection() {}

    public static boolean toggleBypass(UUID id) {
        if (BYPASS.remove(id)) return false;
        BYPASS.add(id);
        return true;
    }

    public static boolean isBypass(UUID id) { return BYPASS.contains(id); }

    public static boolean toggleSpy(UUID id) {
        if (SPY.remove(id)) return false;
        SPY.add(id);
        return true;
    }

    public static boolean isSpy(UUID id) { return SPY.contains(id); }

    public static boolean toggleAutoClaim(UUID id) {
        if (AUTOCLAIM.remove(id)) return false;
        AUTOCLAIM.add(id);
        return true;
    }

    public static boolean isAutoClaim(UUID id) { return AUTOCLAIM.contains(id); }

    public static void cleanup(UUID id) {
        COMBAT_TAG_UNTIL.remove(id);
        AUTOCLAIM.remove(id);
        SPY.remove(id);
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

    public static City foreignCity(ServerPlayer player, BlockPos pos) {
        City city = cityAt(player.level(), pos);
        if (city == null) return null;
        if (city.isMemberOrTrusted(player.getUUID())) return null;
        if (BYPASS.contains(player.getUUID())) return null;
        return city;
    }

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

    public static boolean isAllied(ServerLevel level, UUID a, UUID b) {
        City ca = CityManager.cityOf(level, a);
        City cb = CityManager.cityOf(level, b);
        if (ca == null || cb == null) return false;
        return ca != cb && ca.isAlly(cb.name);
    }

    public static boolean fluidBlocked(LevelAccessor level, BlockPos from, BlockPos to) {
        City target = cityAt(level, to);
        if (target == null) return false;
        return cityAt(level, from) != target;
    }

    public static boolean fightable(Entity entity) {
        return entity instanceof Player || entity instanceof Enemy;
    }
}
