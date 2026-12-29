package com.example.factions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.Map;

/**
 * Оптимизированный бафф энергии Новизны: сканирует только загруженные чанки и
 * BlockEntity вместо перебора всех 4913 блоков куба 17x17x17 каждую секунду.
 */
class NoviznaEnergyBuff {
    private static final int SCAN_RADIUS = 8;
    private static final int SCAN_RADIUS_SQ = SCAN_RADIUS * SCAN_RADIUS;
    private static final int BONUS_ENERGY_PER_SECOND = 40;

    static void apply(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;

        BlockPos center = player.blockPosition();
        int minChunkX = (center.getX() - SCAN_RADIUS) >> 4;
        int maxChunkX = (center.getX() + SCAN_RADIUS) >> 4;
        int minChunkZ = (center.getZ() - SCAN_RADIUS) >> 4;
        int maxChunkZ = (center.getZ() + SCAN_RADIUS) >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                Map<BlockPos, BlockEntity> blockEntities = chunk.getBlockEntities();
                if (blockEntities.isEmpty()) continue;

                for (Map.Entry<BlockPos, BlockEntity> entry : blockEntities.entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.distSqr(center) > SCAN_RADIUS_SQ) continue;

                    ResourceLocation key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entry.getValue().getType());
                    if (key == null) continue;
                    String ns = key.getNamespace();
                    if (!ns.equals("mekanism") && !ns.equals("mekanismgenerators")) continue;

                    for (Direction dir : Direction.values()) {
                        IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, dir);
                        if (storage != null && storage.canReceive()) {
                            storage.receiveEnergy(BONUS_ENERGY_PER_SECOND, false);
                            break;
                        }
                    }
                }
            }
        }
    }
}
