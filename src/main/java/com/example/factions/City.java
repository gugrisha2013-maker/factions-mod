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
    public final Set<UUID> trusted = new HashSet<>();

    public boolean hasHome = false;
    public double homeX;
    public double homeY;
    public double homeZ;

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

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putUUID("mayor", mayor);

        ListTag chunks = new ListTag();
        for (long c : claimedChunks) {
            chunks.add(LongTag.valueOf(c));
        }
        tag.put("chunks", chunks);

        ListTag membersTag = new ListTag();
        for (UUID m : members) {
            CompoundTag mTag = new CompoundTag();
            mTag.putUUID("id", m);
            membersTag.add(mTag);
        }
        tag.put("members", membersTag);

        ListTag trustedTag = new ListTag();
        for (UUID t : trusted) {
            CompoundTag tTag = new CompoundTag();
            tTag.putUUID("id", t);
            trustedTag.add(tTag);
        }
        tag.put("trusted", trustedTag);

        if (hasHome) {
            CompoundTag homeTag = new CompoundTag();
            homeTag.putDouble("x", homeX);
            homeTag.putDouble("y", homeY);
            homeTag.putDouble("z", homeZ);
            tag.put("home", homeTag);
        }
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
            ListTag membersTag = tag.getList("members", 10);
            for (int i = 0; i < membersTag.size(); i++) {
                city.members.add(membersTag.getCompound(i).getUUID("id"));
            }
        }
        if (tag.contains("trusted")) {
            ListTag trustedTag = tag.getList("trusted", 10);
            for (int i = 0; i < trustedTag.size(); i++) {
                city.trusted.add(trustedTag.getCompound(i).getUUID("id"));
            }
        }
        if (tag.contains("home", 10)) {
            CompoundTag homeTag = tag.getCompound("home");
            city.setHome(homeTag.getDouble("x"), homeTag.getDouble("y"), homeTag.getDouble("z"));
        }
        return city;
    }
}
