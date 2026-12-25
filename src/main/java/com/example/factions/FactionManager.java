package com.example.factions;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Хранит выбранную фракцию игрока, PvP-статистику и флаг получения гайдбука.
 * Всё переживает смерть и рестарты через NeoForge Data Attachments.
 */
public class FactionManager {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, FactionsMod.MODID);

    private static final Supplier<AttachmentType<String>> FACTION_ID = ATTACHMENTS.register(
            "faction", () -> AttachmentType.builder(() -> "").serialize(Codec.STRING).copyOnDeath().build());

    private static final Supplier<AttachmentType<Integer>> PVP_KILLS = ATTACHMENTS.register(
            "pvp_kills", () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    private static final Supplier<AttachmentType<Integer>> PVP_DEATHS = ATTACHMENTS.register(
            "pvp_deaths", () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    private static final Supplier<AttachmentType<Boolean>> GOT_GUIDE = ATTACHMENTS.register(
            "got_guide", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).copyOnDeath().build());

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    public static Faction get(ServerPlayer player) {
        return Faction.byId(player.getData(FACTION_ID.get()));
    }

    public static boolean hasChosen(ServerPlayer player) {
        return get(player) != null;
    }

    public static void set(ServerPlayer player, Faction faction) {
        if (faction == null) {
            player.removeData(FACTION_ID.get());
        } else {
            player.setData(FACTION_ID.get(), faction.name());
        }
        player.refreshDisplayName();
        player.refreshTabListName();
    }

    public static int getKills(ServerPlayer player) { return player.getData(PVP_KILLS.get()); }
    public static int getDeaths(ServerPlayer player) { return player.getData(PVP_DEATHS.get()); }
    public static void addKill(ServerPlayer player) { player.setData(PVP_KILLS.get(), getKills(player) + 1); }
    public static void addDeath(ServerPlayer player) { player.setData(PVP_DEATHS.get(), getDeaths(player) + 1); }

    public static boolean hasReceivedGuide(ServerPlayer player) { return player.getData(GOT_GUIDE.get()); }
    public static void markGuideReceived(ServerPlayer player) { player.setData(GOT_GUIDE.get(), true); }

    public static boolean canUse(ServerPlayer player, ResourceLocation id) {
        if (id == null) return true;
        Faction owner = FactionConfig.ownerOf(id.toString());
        if (owner == null) return true;
        return get(player) == owner;
    }
}
