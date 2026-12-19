package com.example.factions;

import net.minecraft.ChatFormatting;

import java.util.Locale;

/**
 * Три фракции сервера. Списки modid для каждой фракции лежат в FactionConfig
 * (config/factionsmod-common.toml) и правятся без пересборки мода.
 */
public enum Faction {

    NOVIZNA("Новизна", "Mekanism, AE2 и Superb Warfare", ChatFormatting.AQUA),
    STEAMPUNK("Стимпанк", "Create и его аддоны", ChatFormatting.GOLD),
    MAGIC("Магия", "Ars Nouveau, Iron's Spells, Wizards и руны", ChatFormatting.LIGHT_PURPLE);

    public final String displayName;
    public final String description;
    public final ChatFormatting color;

    Faction(String displayName, String description, ChatFormatting color) {
        this.displayName = displayName;
        this.description = description;
        this.color = color;
    }

    public static Faction byId(String id) {
        if (id == null || id.isEmpty()) return null;
        try {
            return Faction.valueOf(id.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
