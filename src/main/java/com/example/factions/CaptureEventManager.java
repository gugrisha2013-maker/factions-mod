package com.example.factions;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.EnumMap;
import java.util.Map;

/**
 * Событие «Захват маяка / Спорная земля» с ServerBossEvent.
 * Побеждающая фракция получает временный глобальный бафф.
 */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class CaptureEventManager {
    private static final int GOAL_POINTS = 100;

    private static boolean active = false;
    private static BlockPos point = null;
    private static int ticksUntilNextAuto = 20 * 60 * 60;
    private static final Map<Faction, Integer> POINTS = new EnumMap<>(Faction.class);
    private static ServerBossEvent bossBar = null;

    // Победный бафф фракции
    private static Faction buffFaction = null;
    private static long buffUntilMs = 0;

    private static int tickCounter = 0;

    public static boolean isActive() {
        return active;
    }

    public static boolean startEvent(MinecraftServer server) {
        if (active) return false;
        ServerLevel overworld = server.overworld();
        double radius = FactionConfig.SPAWN_RADIUS.get() + 25.0;
        double angle = Math.toRadians(FactionConfig.ROTATION_OFFSET.get() + overworld.random.nextInt(3) * 120.0);
        int x = (int) Math.round(Math.cos(angle) * radius);
        int z = (int) Math.round(Math.sin(angle) * radius);
        int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        point = new BlockPos(x, Math.max(overworld.getMinBuildHeight() + 5, y), z);

        POINTS.clear();
        for (Faction f : Faction.values()) POINTS.put(f, 0);
        active = true;

        bossBar = new ServerBossEvent(
                Component.literal("Захват маяка: X=" + point.getX() + " Y=" + point.getY() + " Z=" + point.getZ())
                        .withStyle(ChatFormatting.YELLOW),
                BossEvent.BossBarColor.WHITE,
                BossEvent.BossBarOverlay.PROGRESS);
        bossBar.setProgress(0f);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            bossBar.addPlayer(sp);
        }

        server.getPlayerList().broadcastSystemMessage(
                Component.literal("★ Начался Захват маяка! Координаты: X=" + point.getX() + " Y=" + point.getY() + " Z=" + point.getZ()
                        + " — удерживай точку ради баффа своей фракции!")
                        .withStyle(ChatFormatting.GOLD), false);
        return true;
    }

    public static void stopEvent(MinecraftServer server, boolean announce) {
        if (!active) return;
        active = false;
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        point = null;
        POINTS.clear();
        if (announce) {
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("Событие «Захват маяка» остановлено администратором.")
                            .withStyle(ChatFormatting.GRAY), false);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        tickCounter++;
        if (tickCounter % 20 != 0) return; // раз в секунду

        // Применяем победный бафф всем игрокам победившей фракции
        if (buffFaction != null) {
            if (System.currentTimeMillis() >= buffUntilMs) {
                server.getPlayerList().broadcastSystemMessage(
                        Component.literal("Победный бафф фракции «" + buffFaction.displayName + "» закончился.")
                                .withStyle(ChatFormatting.GRAY), false);
                buffFaction = null;
            } else {
                for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                    if (FactionManager.get(sp) == buffFaction) {
                        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, true, false, false));
                        sp.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 0, true, false, false));
                        sp.addEffect(new MobEffectInstance(MobEffects.LUCK, 60, 0, true, false, false));
                    }
                }
            }
        }

        // Автозапуск события
        int intervalMin = FactionConfig.CAPTURE_INTERVAL_MINUTES.get();
        if (!active && intervalMin > 0) {
            ticksUntilNextAuto -= 20;
            if (ticksUntilNextAuto <= 0) {
                ticksUntilNextAuto = intervalMin * 60 * 20;
                startEvent(server);
            }
        }

        if (!active || point == null || bossBar == null) return;

        ServerLevel overworld = server.overworld();
        int radius = FactionConfig.CAPTURE_RADIUS.get();
        double radiusSq = radius * radius;

        // Луч маяка из частиц
        for (int dy = 0; dy <= 18; dy += 2) {
            overworld.sendParticles(ParticleTypes.END_ROD,
                    point.getX() + 0.5, point.getY() + dy + 0.5, point.getZ() + 0.5, 2, 0.1, 0.2, 0.1, 0.0);
        }

        // Подсчёт игроков в зоне по фракциям
        Map<Faction, Integer> inside = new EnumMap<>(Faction.class);
        for (ServerPlayer sp : overworld.players()) {
            if (sp.isSpectator() || sp.level().dimension() != Level.OVERWORLD) continue;
            if (sp.blockPosition().distSqr(point) <= radiusSq) {
                Faction f = FactionManager.get(sp);
                if (f != null) inside.merge(f, 1, Integer::sum);
            }
        }

        Faction leading = null;
        int bestPoints = -1;
        for (Faction f : Faction.values()) {
            int p = POINTS.getOrDefault(f, 0);
            if (p > bestPoints) {
                bestPoints = p;
                leading = f;
            }
        }

        // Если в зоне только одна фракция — она захватывает точку (+4% в секунду за каждого)
        if (inside.size() == 1) {
            var entry = inside.entrySet().iterator().next();
            Faction cap = entry.getKey();
            int gain = Math.min(8, entry.getValue() * 4);
            int now = Math.min(GOAL_POINTS, POINTS.getOrDefault(cap, 0) + gain);
            POINTS.put(cap, now);
            leading = cap;
            bestPoints = now;
        }

        if (leading != null) {
            bossBar.setProgress(Math.max(0f, Math.min(1f, bestPoints / (float) GOAL_POINTS)));
            bossBar.setColor(switch (leading) {
                case NOVIZNA -> BossEvent.BossBarColor.BLUE;
                case STEAMPUNK -> BossEvent.BossBarColor.YELLOW;
                case MAGIC -> BossEvent.BossBarColor.PURPLE;
            });
            String contest = inside.size() > 1 ? " [СПОРНАЯ ТОЧКА]" : "";
            bossBar.setName(Component.literal("Маяк (" + point.getX() + ", " + point.getY() + ", " + point.getZ() + ") — "
                    + leading.displayName + " " + bestPoints + "%" + contest).withStyle(leading.color));

            if (bestPoints >= GOAL_POINTS) {
                Faction winner = leading;
                int buffMin = FactionConfig.CAPTURE_BUFF_MINUTES.get();
                buffFaction = winner;
                buffUntilMs = System.currentTimeMillis() + buffMin * 60_000L;
                overworld.playSound(null, point, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1.0f, 1.0f);
                server.getPlayerList().broadcastSystemMessage(
                        Component.literal("★ Фракция «" + winner.displayName + "» захватила маяк и получила бафф на "
                                + buffMin + " мин (Скорость, Спешка, Удача)!")
                                .withStyle(winner.color, ChatFormatting.BOLD), false);
                ticksUntilNextAuto = Math.max(1, intervalMin) * 60 * 20;
                stopEvent(server, false);
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (active && bossBar != null && event.getEntity() instanceof ServerPlayer sp) {
            bossBar.addPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (bossBar != null && event.getEntity() instanceof ServerPlayer sp) {
            bossBar.removePlayer(sp);
        }
    }
}
