package com.example.factions;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/**
 * Честная система Осад между враждебными городами:
 * - Нужен статус enemy + защитники онлайн + щит/перемирие истекло
 * - 60 сек подготовка с тревогой и боссбаром
 * - Бой идёт ТОЛЬКО за спорный пограничный чанк (блоки не ломаются!)
 * - Килы внутри спорного чанка двигают прогресс на ±10%
 */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class SiegeManager {
    private static final DustParticleOptions SIEGE_BORDER =
            new DustParticleOptions(new Vector3f(1.0f, 0.15f, 0.15f), 1.3f);

    private static boolean active = false;
    private static boolean prepPhase = false;
    private static String attackerName = null;
    private static String defenderName = null;
    private static ChunkPos contestedChunk = null;
    private static int progress = 25; // старт с 25%, победа атаки на 100%, обороны на 0%
    private static int prepSecondsLeft = 0;
    private static int battleSecondsLeft = 0;
    private static int tickCounter = 0;
    private static ServerBossEvent bossBar = null;

    public static boolean isActive() { return active; }

    public static boolean isContestedChunk(Level level, BlockPos pos) {
        return active && !prepPhase && contestedChunk != null
                && level.dimension() == Level.OVERWORLD
                && new ChunkPos(pos).equals(contestedChunk);
    }

    public static String startSiege(MinecraftServer server, City attacker, City defender, ChunkPos chunk, ServerPlayer starter) {
        if (!FactionConfig.SIEGE_ENABLED.get()) return "Осады отключены в конфиге.";
        if (active) return "На сервере уже идёт осада («" + attackerName + "» vs «" + defenderName + "»).";
        if (attacker == defender) return "Нельзя осаждать свой город.";
        if (!attacker.isEnemy(defender.name)) return "Сначала объяви войну: /city enemy " + defender.name;

        long shieldLeft = defender.shieldMinutesLeft();
        if (shieldLeft > 0) return "У города «" + defender.name + "» щит ещё " + shieldLeft + " мин.";

        int minDef = FactionConfig.SIEGE_MIN_DEFENDERS_ONLINE.get();
        int defOnline = 0;
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (defender.isMember(sp.getUUID())) defOnline++;
        }
        if (defOnline < minDef) {
            return "Для осады нужно минимум " + minDef + " защитник(ов) «" + defender.name + "» онлайн (сейчас: " + defOnline + ").";
        }

        if (!defender.owns(chunk)) return "Встань в пограничный чанк города-защитника «" + defender.name + "».";
        boolean border = !defender.owns(new ChunkPos(chunk.x + 1, chunk.z))
                || !defender.owns(new ChunkPos(chunk.x - 1, chunk.z))
                || !defender.owns(new ChunkPos(chunk.x, chunk.z + 1))
                || !defender.owns(new ChunkPos(chunk.x, chunk.z - 1));
        if (!border && defender.claimedChunks.size() > 1) {
            return "Осаждать можно только пограничный чанк города!";
        }

        active = true;
        prepPhase = true;
        attackerName = attacker.name;
        defenderName = defender.name;
        contestedChunk = chunk;
        progress = 25;
        prepSecondsLeft = FactionConfig.SIEGE_PREP_SECONDS.get();
        battleSecondsLeft = FactionConfig.SIEGE_DURATION_MINUTES.get() * 60;

        bossBar = new ServerBossEvent(
                Component.literal("Подготовка к осаде «" + defenderName + "»: " + prepSecondsLeft + "с").withStyle(ChatFormatting.GOLD),
                BossEvent.BossBarColor.YELLOW,
                BossEvent.BossBarOverlay.PROGRESS);
        bossBar.setProgress(1.0f);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) bossBar.addPlayer(sp);

        attacker.addLog("Начата осада «" + defender.name + "» [" + chunk.x + "," + chunk.z + "]");
        defender.addLog("ОСАДА от «" + attacker.name + "» [" + chunk.x + "," + chunk.z + "]");
        CityManager.markDirty(server.overworld());

        server.getPlayerList().broadcastSystemMessage(
                Component.literal("⚔ «" + attacker.name + "» начал осаду «" + defender.name
                        + "» (чанк [" + chunk.x + ", " + chunk.z + "])! Подготовка: " + prepSecondsLeft + " сек. Блоки не ломаются!")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);

        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (defender.isMember(sp.getUUID())) {
                sp.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 1.0f, 1.0f);
            }
        }
        return null;
    }

    public static void stopSiege(MinecraftServer server, boolean announce) {
        if (!active) return;
        active = false;
        prepPhase = false;
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        attackerName = null;
        defenderName = null;
        contestedChunk = null;
        if (announce) {
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("Осада остановлена администратором.").withStyle(ChatFormatting.GRAY), false);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!active) return;
        tickCounter++;
        if (tickCounter % 20 != 0) return;

        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.overworld();
        City attacker = CityManager.get(overworld, attackerName);
        City defender = CityManager.get(overworld, defenderName);
        if (attacker == null || defender == null || contestedChunk == null || bossBar == null) {
            stopSiege(server, false);
            return;
        }

        // Красные границы спорного чанка
        drawContestedBorder(overworld, contestedChunk);

        if (prepPhase) {
            prepSecondsLeft--;
            bossBar.setName(Component.literal("Подготовка к осаде «" + defender.name + "»: " + prepSecondsLeft
                    + "с | [" + contestedChunk.x + ", " + contestedChunk.z + "]").withStyle(ChatFormatting.GOLD));
            bossBar.setProgress(Math.max(0f, prepSecondsLeft / (float) Math.max(1, FactionConfig.SIEGE_PREP_SECONDS.get())));
            if (prepSecondsLeft <= 0) {
                prepPhase = false;
                bossBar.setColor(BossEvent.BossBarColor.RED);
                server.getPlayerList().broadcastSystemMessage(
                        Component.literal("⚔ БОЙ ЗА ЧАНК [" + contestedChunk.x + ", " + contestedChunk.z + "] НАЧАЛСЯ!").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
            }
            return;
        }

        battleSecondsLeft--;
        int atkCount = 0, defCount = 0;
        for (ServerPlayer sp : overworld.players()) {
            if (sp.isSpectator() || !sp.isAlive()) continue;
            if (!new ChunkPos(sp.blockPosition()).equals(contestedChunk)) continue;
            if (attacker.isMember(sp.getUUID())) atkCount++;
            else if (defender.isMember(sp.getUUID())) defCount++;
        }

        String stateTag = "";
        if (atkCount > 0 && defCount == 0) {
            progress = Math.min(100, progress + 5);
            stateTag = " [ЗАХВАТ]";
        } else if (defCount > 0 && atkCount == 0) {
            progress = Math.max(0, progress - 4);
            stateTag = " [ОБОРОНА]";
        } else if (atkCount > 0) {
            stateTag = " [БОЙ]";
        }

        int mm = Math.max(0, battleSecondsLeft) / 60;
        int ss = Math.max(0, battleSecondsLeft) % 60;
        bossBar.setProgress(progress / 100f);
        bossBar.setName(Component.literal(String.format("Осада: %s vs %s — %d%% (%d:%02d)%s",
                attacker.name, defender.name, progress, mm, ss, stateTag)).withStyle(ChatFormatting.RED));

        if (progress >= 100) {
            finishSiege(server, overworld, attacker, defender, true);
        } else if (progress <= 0 || battleSecondsLeft <= 0) {
            finishSiege(server, overworld, attacker, defender, false);
        }
    }

    private static void finishSiege(MinecraftServer server, ServerLevel overworld, City attacker, City defender, boolean attackersWon) {
        long shieldMs = FactionConfig.SIEGE_COOLDOWN_MINUTES.get() * 60_000L;
        defender.siegeShieldUntilMs = System.currentTimeMillis() + shieldMs;

        if (attackersWon) {
            attacker.siegeWins++;
            boolean transferred = false;
            if (FactionConfig.SIEGE_TRANSFER_CHUNK.get() && defender.claimedChunks.size() > 1 && contestedChunk != null) {
                defender.claimedChunks.remove(contestedChunk.toLong());
                if (defender.hasHome && defender.homeChunk().equals(contestedChunk)) defender.clearHome();
                attacker.claim(contestedChunk);
                transferred = true;
            }
            attacker.addLog("ПОБЕДА в осаде «" + defender.name + "»" + (transferred ? " (чанк захвачен)" : ""));
            defender.addLog("ПОРАЖЕНИЕ от «" + attacker.name + "»" + (transferred ? " (чанк потерян)" : ""));
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("★ «" + attacker.name + "» победил в осаде «" + defender.name + "»"
                            + (transferred ? " и захватил пограничный чанк!" : "!")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        } else {
            defender.siegeDefenses++;
            defender.addLog("Успешная оборона от «" + attacker.name + "»");
            attacker.addLog("Неудачная осада «" + defender.name + "»");
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("🛡 «" + defender.name + "» отстоял город против «" + attacker.name + "» и получил щит на "
                            + FactionConfig.SIEGE_COOLDOWN_MINUTES.get() + " мин!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), false);
        }

        CityManager.markDirty(overworld);
        stopSiege(server, false);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!active || prepPhase || contestedChunk == null) return;
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer)) return;
        if (!(victim.level() instanceof ServerLevel overworld)) return;
        if (!new ChunkPos(victim.blockPosition()).equals(contestedChunk)) return;

        City attacker = CityManager.get(overworld, attackerName);
        City defender = CityManager.get(overworld, defenderName);
        if (attacker == null || defender == null) return;

        if (attacker.isMember(killer.getUUID()) && defender.isMember(victim.getUUID())) {
            progress = Math.min(100, progress + 10);
        } else if (defender.isMember(killer.getUUID()) && attacker.isMember(victim.getUUID())) {
            progress = Math.max(0, progress - 10);
        }
    }

    private static void drawContestedBorder(ServerLevel level, ChunkPos chunk) {
        int minX = chunk.x << 4, minZ = chunk.z << 4;
        double y = level.getSharedSpawnPos().getY() + 2.0;
        for (ServerPlayer sp : level.players()) {
            if (sp.blockPosition().distSqr(new BlockPos(minX + 8, sp.getBlockY(), minZ + 8)) < 96 * 96) {
                y = sp.getY() + 1.5;
                break;
            }
        }
        for (int i = 0; i <= 16; i += 4) {
            level.sendParticles(SIEGE_BORDER, minX + i, y, minZ, 1, 0, 0.4, 0, 0);
            level.sendParticles(SIEGE_BORDER, minX + i, y, minZ + 16, 1, 0, 0.4, 0, 0);
            level.sendParticles(SIEGE_BORDER, minX, y, minZ + i, 1, 0, 0.4, 0, 0);
            level.sendParticles(SIEGE_BORDER, minX + 16, y, minZ + i, 1, 0, 0.4, 0, 0);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (active && bossBar != null && event.getEntity() instanceof ServerPlayer sp) bossBar.addPlayer(sp);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (bossBar != null && event.getEntity() instanceof ServerPlayer sp) bossBar.removePlayer(sp);
    }
}
