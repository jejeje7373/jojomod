package com.jojo.mod.client.hud;

import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.client.stand.TheWorldClientData;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public enum StandHudSlot implements CombatHudSlot {
   SKILL_1(1, () -> ModKeyMappings.POWER_SKILL_1),
   SKILL_2(2, () -> ModKeyMappings.POWER_SKILL_2),
   SKILL_3(3, () -> ModKeyMappings.POWER_SKILL_3),
   SKILL_4(4, () -> ModKeyMappings.POWER_SKILL_4),
   SKILL_5(5, () -> ModKeyMappings.POWER_SKILL_5);

   private final int slotIndex;
   private final Supplier<KeyMapping> keyMappingSupplier;
   private final ResourceLocation icon;

   private StandHudSlot(int slotIndex, Supplier<KeyMapping> keyMappingSupplier) {
      this.slotIndex = slotIndex;
      this.keyMappingSupplier = keyMappingSupplier;
      this.icon = new ResourceLocation("jojo", "textures/gui/stand/the_world/skill_" + slotIndex + ".png");
   }

   @Override
   public int slotIndex() {
      return this.slotIndex;
   }

   @Override
   public Component displayName() {
      String mode = TheWorldClientData.isLocalTimeStopOwner() ? "stopped" : "normal";
      return Component.translatable("hud.jojo.stand.the_world." + mode + ".skill_" + this.slotIndex);
   }

   @Override
   public String keyLabel() {
      KeyMapping keyMapping = this.keyMappingSupplier.get();
      if (keyMapping == null) {
         return "?";
      } else {
         String value = keyMapping.getTranslatedKeyMessage().getString();
         if (value != null && !value.isBlank()) {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft != null && minecraft.font != null && minecraft.font.width(value) > 42
               ? value.replace("key.keyboard.", "").replace("key.mouse.", "")
               : value;
         } else {
            return "?";
         }
      }
   }

   @Override
   public ResourceLocation icon() {
      return this.icon;
   }

   @Override
   public boolean isKeyDown() {
      KeyMapping keyMapping = this.keyMappingSupplier.get();
      return keyMapping != null && keyMapping.isDown();
   }
}
