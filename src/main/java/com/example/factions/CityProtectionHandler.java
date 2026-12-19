package com.example.factions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

/**
 * Приваты городов. Чужак в городе может ходить, смотреть и драться
 * (с игроками и враждебными мобами). Всё остальное отменяется.
 */
@EventBusSubscriber(modid = FactionsMod.MODID)
public class CityProtectionHandler {

    // ------------------------------------------------------------------
    // Блоки
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        BlockPos pos = event.getPos();
        Direction face = event.getFace();
        BlockPos placeTarget = face != null ? pos.relative(face) : pos;

        // Проверяем и сам блок, и клетку, куда предмет попытается что-то поставить/вылить.
        if (CityProtection.deny(player, pos, placeTarget)) {
            event.setCanceled(true);
            // PASS: блок и useOn не сработают, но еда/питьё дальше обработаются как обычно
            event.setCancellationResult(InteractionResult.PASS);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || isHarmlessUse(stack)) return;

        // Предмет "действует" там, где стоит игрок, и там, куда он смотрит (вёдра, жезлы, яйца...)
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

    /** Еда, питьё, щит, лук, арбалет, трезубец: безвредно для города (стрелы проверяются отдельно). */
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
        // Соседние клетки тоже проверяем: кровати и двери "дорастают" в соседний чанк.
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

    // ------------------------------------------------------------------
    // Существа
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Entity target = event.getTarget();
        if (CityProtection.fightable(target)) return; // драться можно
        if (CityProtection.deny(player, target.blockPosition())) {
            event.setCanceled(true);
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
            event.setCancellationResult(InteractionResult.PASS);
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

    /** Стрелы, снежки, огненные шары и т.п. от чужака не должны ничего ломать/нажимать в городе. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (!(projectile.getOwner() instanceof ServerPlayer player)) return;
        if (projectile instanceof ThrownEnderpearl) return;

        HitResult hit = event.getRayTraceResult();
        boolean denied = false;
        if (hit instanceof EntityHitResult entityHit) {
            Entity target = entityHit.getEntity();
            if (CityProtection.fightable(target)) return;
            denied = CityProtection.deny(player, target.blockPosition());
        } else if (hit instanceof BlockHitResult blockHit) {
            BlockPos hitPos = blockHit.getBlockPos();
            denied = CityProtection.deny(player, hitPos, hitPos.relative(blockHit.getDirection()));
        }
        if (denied) {
            event.setCanceled(true);
            projectile.discard();
        }
    }

    // ------------------------------------------------------------------
    // Взрывы, поршни, жидкости
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        // Блоки города не разрушаются никогда
        event.getAffectedBlocks().removeIf(pos -> CityProtection.cityAt(level, pos) != null);
        // Рамки, картины, жители, животные и прочее в городе тоже не страдают (игроки - да, это PvP)
        event.getAffectedEntities().removeIf(entity ->
                !(entity instanceof Player) && CityProtection.cityAt(level, entity.blockPosition()) != null);
    }

    /** Поршень не может толкать/тянуть блоки через границу чужого города. */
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

    /** Генераторы булыжника/обсидиана на границе города. */
    @SubscribeEvent
    public static void onFluidPlaceBlock(BlockEvent.FluidPlaceBlockEvent event) {
        if (CityProtection.fluidBlocked(event.getLevel(), event.getLiquidPos(), event.getPos())) {
            event.setCanceled(true);
        }
    }
}
