package com.cobbleverse.quests.mixin;

import com.cobbleverse.quests.gui.QuestMenuInventory;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenHandler.class)
public abstract class ScreenHandlerMixin {
    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void cobbleversequests$handleQuestMenuClick(int slotIndex, int button, SlotActionType actionType,
                                                         PlayerEntity player, CallbackInfo ci) {
        if (!((Object) this instanceof GenericContainerScreenHandler generic)) return;
        if (!(generic.getInventory() instanceof QuestMenuInventory menu)) return;
        if (player instanceof ServerPlayerEntity serverPlayer) {
            if (slotIndex >= 0 && slotIndex < menu.size()) {
                menu.handleClick(serverPlayer, slotIndex, button);
            }
        }
        // Prevent taking or inserting items in the menu and the player's inventory while it is open.
        ci.cancel();
    }
}
