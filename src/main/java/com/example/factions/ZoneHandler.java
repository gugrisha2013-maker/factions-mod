package com.example.factions;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Сообщает игроку о переходе между зонами, логирует вторжения и обслуживает /city autoclaim. */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class ZoneHandler {

    private record Zone(String key, Component name, Component subtitle) {}

    private static final Map<UUID, Zone> LAST_ZONE = new HashMap<>();
    private static final Map<UUID, Long> LAST_CHUNK = new HashMap<>();
    private static final Map<String, Long> LAST_INTRUSION_MS = new ConcurrentHashMap<>();
    private static final long INTRUSION_COOLDOWN_MS = 30_000L;

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 10 != 0) return;
        if (player.connection == null) return;

        // Автоклейм при переходе в новый чанк
        if (CityProtection.isAutoClaim(player.getUUID())
                && player.level() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
            long packed = new ChunkPos(player.blockPosition()).toLong();
            Long prevChunk = LAST_CHUNK.put(player.getUUID(), packed);
            if (prevChunk == null || prevChunk != packed) {
                CityCommands.tryAutoClaim(player);
            }
        }

        Zone now = zoneOf(player);
        Zone previous = LAST_ZONE.put(player.getUUID(), now);
        if (previous != null && previous.key().equals(now.key())) return;

        announce(player, previous, now);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_ZONE.remove(id);
        LAST_CHUNK.remove(id);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_ZONE.remove(id);
        LAST_CHUNK.remove(id);
    }

    private static Zone zoneOf(ServerPlayer player) {
        City city = CityProtection.cityAt(player.level(), player.blockPosition());
        if (city != null) {
            UUID id = player.getUUID();
            boolean member = city.isMember(id);
            boolean trusted = !member && city.isTrusted(id);
            City playerCity = player.level() instanceof ServerLevel sl ? CityManager.cityOf(sl, id) : null;
            boolean ally = playerCity != null && city.isAlly(playerCity.name);
            boolean enemy = playerCity != null && city.isEnemy(playerCity.name);

            ChatFormatting titleColor;
            String subText;
            if (member) {
                titleColor = ChatFormatting.GREEN;
                subText = "Ваш город";
            } else if (trusted) {
                titleColor = ChatFormatting.AQUA;
                subText = "Доверенный город: доступ открыт (/trust)";
            } else if (ally) {
                titleColor = ChatFormatting.BLUE;
                subText = "Союзный город (friendly-fire выключен)";
            } else if (enemy) {
                titleColor = ChatFormatting.DARK_RED;
                subText = "ВРАЖДЕБНЫЙ город!";
                notifyIntrusion(player, city, true);
            } else {
                titleColor = ChatFormatting.RED;
                subText = city.guestInteractEnabled
                        ? "Чужой город (двери и кнопки открыты)"
                        : "Чужой город: только ходить, смотреть и драться";
                notifyIntrusion(player, city, false);
            }
            return new Zone(
                    "city:" + city.name.toLowerCase(Locale.ROOT),
                    Component.literal("Город «" + city.name + "»").withStyle(titleColor),
                    Component.literal(subText).withStyle(ChatFormatting.GRAY));
        }

        Faction territory = TerritoryManager.territoryAt(player.getX(), player.getZ());
        if (territory == null) {
            return new Zone(
                    "spawn",
                    Component.literal("Нейтральный спаун").withStyle(ChatFormatting.GRAY),
                    Component.literal("Ничья земля: города здесь основывать нельзя")
                            .withStyle(ChatFormatting.DARK_GRAY));
        }

        Faction own = FactionManager.get(player);
        String subtitle;
        if (own == null) {
            subtitle = "Выбери фракцию: /faction choose";
        } else if (own == territory) {
            subtitle = "Земля вашей фракции";
        } else {
            subtitle = "Земля чужой фракции";
        }
        return new Zone(
                "faction:" + territory.name(),
                Component.literal("Территория «" + territory.displayName + "»").withStyle(territory.color),
                Component.literal(subtitle).withStyle(ChatFormatting.GRAY));
    }

    private static void notifyIntrusion(ServerPlayer intruder, City city, boolean enemy) {
        if (!(intruder.level() instanceof ServerLevel sl)) return;
        String key = city.name.toLowerCase(Locale.ROOT) + ":" + intruder.getUUID();
        long now = System.currentTimeMillis();
        Long last = LAST_INTRUSION_MS.get(key);
        if (last != null && now - last < INTRUSION_COOLDOWN_MS) return;
        LAST_INTRUSION_MS.put(key, now);

        String tag = enemy ? "ВРАГ зашёл: " : "Чужак зашёл: ";
        city.addLog(tag + intruder.getName().getString());
        CityManager.markDirty(sl);

        Component alert = Component.literal((enemy ? "⚠ Враг " : "Чужак ") + intruder.getName().getString()
                + " зашёл в «" + city.name + "»").withStyle(enemy ? ChatFormatting.DARK_RED : ChatFormatting.YELLOW);
        for (ServerPlayer sp : sl.getServer().getPlayerList().getPlayers()) {
            if (city.canManage(sp.getUUID())) {
                sp.displayClientMessage(alert, true);
            }
        }
    }

    private static void announce(ServerPlayer player, Zone previous, Zone now) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 40, 15));
        player.connection.send(new ClientboundSetSubtitleTextPacket(now.subtitle()));
        player.connection.send(new ClientboundSetTitleTextPacket(now.name()));

        Component line;
        if (previous == null) {
            line = Component.literal("Вы вошли: ").withStyle(ChatFormatting.GRAY).append(now.name());
        } else {
            line = Component.literal("Вы покинули ").withStyle(ChatFormatting.GRAY)
                    .append(previous.name())
                    .append(Component.literal(" и вошли в ").withStyle(ChatFormatting.GRAY))
                    .append(now.name());
        }
        player.sendSystemMessage(line);
    }
}
