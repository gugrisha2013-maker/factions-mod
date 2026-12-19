package com.example.factions;

import java.util.Locale;

/**
 * Три фракции сервера. Списки modid для каждой фракции лежат в FactionConfig
 * (config/factionsmod-common.toml) и правятся без пересборки мода.
 */
public enum Faction {

    NOVIZNA("Новизна", "Mekanism, AE2 и Superb Warfare"),
    STEAMPUNK("Стимпанк", "Create и его аддоны"),
    MAGIC("Магия", "Ars Nouveau, Iron's Spells, Wizards и руны");

    public final String displayName;
    public final String description;

    Faction(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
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
