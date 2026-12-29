package com.example.factions;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

/**
 * Приваты городов + флаги (PvP, двери для гостей, взрывы) + PvP combat tag.
 */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class CityProtectionHandler {

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BlockPos pos = event.getPos();

        // Флаг guest_interact: разрешить гостям двери/калитки/кнопки/рычаги
        City cityAtPos = CityProtection.cityAt(event.getLevel(), pos);
        if (cityAtPos != null && cityAtPos.guestInteractEnabled && !player.isShiftKeyDown()) {
            Block clicked = event.getLevel().getBlockState(pos).getBlock();
            if (CityProtection.isGuestInteractBlock(clicked)) {
                return;
            }
        }

        Direction face = event.getFace();
        BlockPos placeTarget = face != null ? pos.relative(face) : pos;

        if (CityProtection.deny(player, pos, placeTarget)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || isHarmlessUse(stack)) return;

        HitResult hit = player.pick(6.0D, 1.0F, true);
        boolean denied;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos hitPos = blockHit.getBlockPos();
            denied = CityProtection.deny(player, player.blockPosition(), hitPos, hitPos.relative(blockHit.getDirection()));
        } else {
            denied = CityProtection.deny(player, player.blockPosition());
        }
        if (denied) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    private static boolean isHarmlessUse(ItemStack stack) {
        UseAnim anim = stack.getUseAnimation();
        return anim != UseAnim.NONE && anim != UseAnim.BRUSH;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (CityProtection.deny(player, event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (CityProtection.deny(player, event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BlockPos pos = event.getPos();
        if (CityProtection.deny(player, pos, pos.north(), pos.south(), pos.east(), pos.west())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (CityProtection.foreignCity(player, event.getPos()) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Entity target = event.getTarget();

        if (target instanceof Player && !CityProtection.isBypass(player.getUUID())) {
            boolean inSiege = SiegeManager.isContestedChunk(player.level(), target.blockPosition());
            if (!inSiege && CityProtection.isPvpBlocked(player.level(), target.blockPosition())) {
                event.setCanceled(true);
                player.displayClientMessage(Component.literal("В этом городе PvP выключено.").withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            if (!inSiege && player.level() instanceof ServerLevel sl
                    && CityProtection.isAllied(sl, player.getUUID(), target.getUUID())) {
                event.setCanceled(true);
                player.displayClientMessage(Component.literal("Нельзя бить союзника!").withStyle(ChatFormatting.AQUA), true);
                return;
            }
        }
        if (CityProtection.fightable(target)) return;
        if (CityProtection.deny(player, target.blockPosition())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerDamagedByPlayer(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof ServerPlayer sp && !sp.getUUID().equals(victim.getUUID())) {
            CityProtection.tagCombat(victim.getUUID());
            CityProtection.tagCombat(sp.getUUID());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        guardEntityInteract(event, event.getTarget());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        guardEntityInteract(event, event.getTarget());
    }

    private static <T extends PlayerInteractEvent & ICancellableEvent> void guardEntityInteract(T event, Entity target) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (CityProtection.deny(player, target.blockPosition())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMount(EntityMountEvent event) {
        if (!event.isMounting()) return;
        if (!(event.getEntityMounting() instanceof ServerPlayer player)) return;
        if (CityProtection.deny(player, event.getEntityBeingMounted().blockPosition())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (!(projectile.getOwner() instanceof ServerPlayer player)) return;
        if (projectile instanceof ThrownEnderpearl) return;

        HitResult hit = event.getRayTraceResult();
        boolean denied = false;
        if (hit instanceof EntityHitResult entityHit) {
            Entity target = entityHit.getEntity();
            if (target instanceof Player && CityProtection.isPvpBlocked(player.level(), target.blockPosition())
                    && !CityProtection.isBypass(player.getUUID())) {
                denied = true;
            } else if (CityProtection.fightable(target)) {
                return;
            } else {
                denied = CityProtection.deny(player, target.blockPosition());
            }
        } else if (hit instanceof BlockHitResult blockHit) {
            BlockPos hitPos = blockHit.getBlockPos();
            denied = CityProtection.deny(player, hitPos, hitPos.relative(blockHit.getDirection()));
        }
        if (denied) {
            event.setCanceled(true);
            projectile.discard();
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        event.getAffectedBlocks().removeIf(pos -> {
            City c = CityProtection.cityAt(level, pos);
            return c != null && !c.explosionsEnabled;
        });
        event.getAffectedEntities().removeIf(entity -> {
            if (entity instanceof Player) return false;
            City c = CityProtection.cityAt(level, entity.blockPosition());
            return c != null && !c.explosionsEnabled;
        });
    }

    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        LevelAccessor level = event.getLevel();
        BlockPos pistonPos = event.getPos();
        Direction dir = event.getDirection();
        City own = CityProtection.cityAt(level, pistonPos);

        for (int i = 1; i <= 14; i++) {
            City other = CityProtection.cityAt(level, pistonPos.relative(dir, i));
            if (other != null && other != own) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onFluidPlaceBlock(BlockEvent.FluidPlaceBlockEvent event) {
        if (CityProtection.fluidBlocked(event.getLevel(), event.getLiquidPos(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMobSpawn(FinalizeSpawnEvent event) {
        if (!(event.getEntity() instanceof Enemy)) return;
        MobSpawnType type = event.getSpawnType();
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.CHUNK_GENERATION) return;
        City city = CityProtection.cityAt(event.getLevel(), event.getEntity().blockPosition());
        if (city != null && !city.mobSpawnEnabled) {
            event.setSpawnCancelled(true);
        }
    }

    @SubscribeEvent
    public static void onMobGrief(EntityMobGriefingEvent event) {
        Entity entity = event.getEntity();
        if (entity == null || entity instanceof Player) return;
        City city = CityProtection.cityAt(entity.level(), entity.blockPosition());
        if (city != null && !city.mobGriefEnabled) {
            event.setCanGrief(false);
        }
    }
}
