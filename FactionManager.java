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
 * Хранит выбранную фракцию игрока (NeoForge Data Attachment: сохраняется
 * вместе с данными игрока и переживает смерть).
 */
public class FactionManager {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, FactionsMod.MODID);

    /** Пустая строка = фракция не выбрана. */
    private static final Supplier<AttachmentType<String>> FACTION_ID = ATTACHMENTS.register(
            "faction",
            () -> AttachmentType.builder(() -> "")
                    .serialize(Codec.STRING)
                    .copyOnDeath()
                    .build());

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    public static Faction get(ServerPlayer player) {
        return Faction.byId(player.getData(FACTION_ID.get()));
    }

    public static boolean hasChosen(ServerPlayer player) {
        return get(player) != null;
    }

    /** faction == null сбрасывает выбор. */
    public static void set(ServerPlayer player, Faction faction) {
        if (faction == null) {
            player.removeData(FACTION_ID.get());
        } else {
            player.setData(FACTION_ID.get(), faction.name());
        }
    }

    /**
     * Можно ли игроку пользоваться предметом/блоком/существом с таким id.
     * Общие предметы (ваниль и моды вне фракций) доступны всем.
     * Предметы фракций недоступны чужой фракции и игрокам без фракции.
     */
    public static boolean canUse(ServerPlayer player, ResourceLocation id) {
        if (id == null) return true;
        Faction owner = FactionConfig.ownerOf(id.toString());
        if (owner == null) return true;
        return get(player) == owner;
    }
}
