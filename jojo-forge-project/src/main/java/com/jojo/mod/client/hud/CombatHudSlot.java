package com.jojo.mod.client.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public interface CombatHudSlot {
   int slotIndex();

   Component displayName();

   String keyLabel();

   ResourceLocation icon();

   boolean isKeyDown();
}
