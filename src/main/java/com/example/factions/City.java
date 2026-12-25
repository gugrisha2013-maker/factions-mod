package com.example.factions;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.world.level.ChunkPos;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class City {
    public final String name;
    public UUID mayor;
    public final Set<Long> claimedChunks = new HashSet<>();
    public final Set<UUID> members = new HashSet<>();
    public final Set<UUID> deputies = new HashSet<>();
    public final Set<UUID> trusted = new HashSet<>();

    public boolean hasHome = false;
    public double homeX;
    public double homeY;
    public double homeZ;

    // Флаги города
    public boolean pvpEnabled = true;
    public boolean guestInteractEnabled = false;
    public boolean explosionsEnabled = false;

    public City(String name, UUID mayor) {
        this.name = name;
        this.mayor = mayor;
        this.members.add(mayor);
    }

    public void claim(ChunkPos pos) {
        claimedChunks.add(pos.toLong());
    }

    public int chunkLimit() {
        return 25 + 25 * Math.max(0, members.size() - 1);
    }

    public boolean owns(ChunkPos pos) {
        return claimedChunks.contains(pos.toLong());
    }

    public boolean isAdjacent(ChunkPos pos) {
        return owns(new ChunkPos(pos.x + 1, pos.z))
                || owns(new ChunkPos(pos.x - 1, pos.z))
                || owns(new ChunkPos(pos.x, pos.z + 1))
                || owns(new ChunkPos(pos.x, pos.z - 1));
    }

    public boolean isMember(UUID player) {
        return members.contains(player);
    }

    public boolean isDeputy(UUID player) {
        return deputies.contains(player);
    }

    public boolean canManage(UUID player) {
        return mayor.equals(player) || deputies.contains(player);
    }

    public boolean isTrusted(UUID player) {
        return trusted.contains(player);
    }

    public boolean isMemberOrTrusted(UUID player) {
        return members.contains(player) || trusted.contains(player);
    }

    public void setHome(double x, double y, double z) {
        this.hasHome = true;
        this.homeX = x;
        this.homeY = y;
        this.homeZ = z;
    }

    public void clearHome() {
        this.hasHome = false;
    }

    public ChunkPos homeChunk() {
        return new ChunkPos((int) Math.floor(homeX) >> 4, (int) Math.floor(homeZ) >> 4);
    }

    private static ListTag saveUuidSet(Set<UUID> set) {
        ListTag list = new ListTag();
        for (UUID id : set) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            list.add(t);
        }
        return list;
    }

    private static void loadUuidSet(CompoundTag tag, String key, Set<UUID> target) {
        if (!tag.contains(key)) return;
        ListTag list = tag.getList(key, 10);
        for (int i = 0; i < list.size(); i++) {
            target.add(list.getCompound(i).getUUID("id"));
        }
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putUUID("mayor", mayor);

        ListTag chunks = new ListTag();
        for (long c : claimedChunks) {
            chunks.add(LongTag.valueOf(c));
        }
        tag.put("chunks", chunks);

        tag.put("members", saveUuidSet(members));
        tag.put("deputies", saveUuidSet(deputies));
        tag.put("trusted", saveUuidSet(trusted));

        if (hasHome) {
            CompoundTag homeTag = new CompoundTag();
            homeTag.putDouble("x", homeX);
            homeTag.putDouble("y", homeY);
            homeTag.putDouble("z", homeZ);
            tag.put("home", homeTag);
        }

        tag.putBoolean("pvpEnabled", pvpEnabled);
        tag.putBoolean("guestInteractEnabled", guestInteractEnabled);
        tag.putBoolean("explosionsEnabled", explosionsEnabled);
        return tag;
    }

    public static City load(CompoundTag tag) {
        City city = new City(tag.getString("name"), tag.getUUID("mayor"));
        ListTag chunks = tag.getList("chunks", 4);
        for (int i = 0; i < chunks.size(); i++) {
            city.claimedChunks.add(((LongTag) chunks.get(i)).getAsLong());
        }
        if (tag.contains("members")) {
            city.members.clear();
            loadUuidSet(tag, "members", city.members);
        }
        loadUuidSet(tag, "deputies", city.deputies);
        loadUuidSet(tag, "trusted", city.trusted);

        if (tag.contains("home", 10)) {
            CompoundTag homeTag = tag.getCompound("home");
            city.setHome(homeTag.getDouble("x"), homeTag.getDouble("y"), homeTag.getDouble("z"));
        }
        if (tag.contains("pvpEnabled")) city.pvpEnabled = tag.getBoolean("pvpEnabled");
        if (tag.contains("guestInteractEnabled")) city.guestInteractEnabled = tag.getBoolean("guestInteractEnabled");
        if (tag.contains("explosionsEnabled")) city.explosionsEnabled = tag.getBoolean("explosionsEnabled");
        return city;
    }
}
