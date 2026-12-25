package com.example.factions;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class CitySavedData extends SavedData {
    private static final String ID = "factionsmod_cities";

    private final Map<String, City> cities = new HashMap<>();

    // Индекс "чанк -> город". Перестраивается лениво после любого setDirty().
    private final Map<Long, City> chunkIndex = new HashMap<>();
    private boolean indexValid = false;

    public static CitySavedData get(ServerLevel level) {
        DimensionDataStorage storage = level.getDataStorage();
        return storage.computeIfAbsent(
                new SavedData.Factory<>(CitySavedData::new, CitySavedData::load),
                ID
        );
    }

    @Override
    public void setDirty(boolean dirty) {
        if (dirty) indexValid = false;
        super.setDirty(dirty);
    }

    private void rebuildIndex() {
        chunkIndex.clear();
        for (City city : cities.values()) {
            for (long chunk : city.claimedChunks) {
                chunkIndex.put(chunk, city);
            }
        }
        indexValid = true;
    }

    public boolean exists(String name) {
        return cities.containsKey(name.toLowerCase(Locale.ROOT));
    }

    public City get(String name) {
        return cities.get(name.toLowerCase(Locale.ROOT));
    }

    public City create(String name, UUID mayor) {
        City city = new City(name, mayor);
        cities.put(name.toLowerCase(Locale.ROOT), city);
        setDirty();
        return city;
    }

    public void remove(String name) {
        cities.remove(name.toLowerCase(Locale.ROOT));
        setDirty();
    }

    public Collection<City> allCities() {
        return Collections.unmodifiableCollection(cities.values());
    }

    public City cityAt(ChunkPos pos) {
        if (!indexValid) rebuildIndex();
        return chunkIndex.get(pos.toLong());
    }

    public City cityOf(UUID player) {
        for (City city : cities.values()) {
            if (city.isMember(player)) return city;
        }
        return null;
    }

    private static CitySavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        CitySavedData data = new CitySavedData();
        ListTag list = tag.getList("cities", 10);
        for (int i = 0; i < list.size(); i++) {
            City city = City.load(list.getCompound(i));
            data.cities.put(city.name.toLowerCase(Locale.ROOT), city);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (City city : cities.values()) {
            list.add(city.save());
        }
        tag.put("cities", list);
        return tag;
    }
}
