package com.example.factions.mixin;

import com.example.factions.Faction;
import com.example.factions.FactionConfig;
import com.example.factions.FactionEventHandler;
import com.example.factions.FactionManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перехватывает клик по слоту результата (верстак, печь, торговля с жителем) ДО того,
 * как AbstractContainerMenu#clicked успевает списать ингредиенты и выдать результат.
 */
@Mixin(AbstractContainerMenu.class)
public class CraftingGuardMixin {

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void factions$blockForeignCraft(int slotId, int button, ClickType clickType, Player player, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
        if (slotId < 0 || slotId >= self.slots.size()) return;

        Slot slot = self.slots.get(slotId);
        if (!(slot instanceof ResultSlot)
                && !(slot instanceof FurnaceResultSlot)
                && !(slot instanceof MerchantResultSlot)) {
            return;
        }

        ItemStack result = slot.getItem();
        if (result.isEmpty()) return;

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (id == null) return;

        Faction owner = FactionConfig.ownerOf(id.toString());
        if (owner == null) return;

        if (FactionManager.get(serverPlayer) != owner) {
            ci.cancel();
            FactionEventHandler.blockedMessage(serverPlayer, id);
        }
    }
}
