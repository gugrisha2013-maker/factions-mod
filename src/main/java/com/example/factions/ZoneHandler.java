package com.example.factions;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Сообщает игроку, когда он переходит из зоны в зону: спаун, территория фракции, город. */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class ZoneHandler {

    private record Zone(String key, Component name, Component subtitle) {}

    private static final Map<UUID, Zone> LAST_ZONE = new HashMap<>();

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 10 != 0) return; // дважды в секунду
        if (player.connection == null) return;

        Zone now = zoneOf(player);
        Zone previous = LAST_ZONE.put(player.getUUID(), now);
        if (previous != null && previous.key().equals(now.key())) return;

        announce(player, previous, now);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_ZONE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        LAST_ZONE.remove(event.getEntity().getUUID());
    }

    private static Zone zoneOf(ServerPlayer player) {
        City city = CityProtection.cityAt(player.level(), player.blockPosition());
        if (city != null) {
            UUID id = player.getUUID();
            boolean member = city.isMember(id);
            boolean trusted = !member && city.isTrusted(id);
            ChatFormatting titleColor = member ? ChatFormatting.GREEN : (trusted ? ChatFormatting.AQUA : ChatFormatting.RED);
            String subText = member
                    ? "Ваш город"
                    : (trusted ? "Доверенный город: доступ открыт (/trust)" : "Чужой город: только ходить, смотреть и драться");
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
