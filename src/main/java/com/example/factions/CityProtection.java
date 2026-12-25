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

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Единое место правил приватов. Правило простое: в чужом городе можно только
 * ходить, смотреть и драться (игроки и враждебные мобы).
 * Жители и доверенные игроки (/trust) имеют полный доступ.
 * Города существуют только в обычном мире.
 */
public final class CityProtection {

    /** Админы, включившие /city bypass. Живёт до перезапуска сервера. */
    private static final Set<UUID> BYPASS = ConcurrentHashMap.newKeySet();

    private CityProtection() {}

    /** Возвращает true, если режим включён, false если выключен. */
    public static boolean toggleBypass(UUID id) {
        if (BYPASS.remove(id)) return false;
        BYPASS.add(id);
        return true;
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

    /** Жидкость не должна затекать в город извне (и из одного города в другой). */
    public static boolean fluidBlocked(LevelAccessor level, BlockPos from, BlockPos to) {
        City target = cityAt(level, to);
        if (target == null) return false;
        return cityAt(level, from) != target;
    }

    /** Эти цели можно бить даже в чужом городе. */
    public static boolean fightable(Entity entity) {
        return entity instanceof Player || entity instanceof Enemy;
    }
}
