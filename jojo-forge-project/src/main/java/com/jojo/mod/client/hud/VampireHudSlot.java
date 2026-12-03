package com.jojo.mod.client.hud;

import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.vampire.skill.VampireSkillSlot;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public enum VampireHudSlot implements CombatHudSlot {
   SKILL_1(VampireSkillSlot.SKILL_1, () -> ModKeyMappings.POWER_SKILL_1),
   SKILL_2(VampireSkillSlot.SKILL_2, () -> ModKeyMappings.POWER_SKILL_2),
   SKILL_3(VampireSkillSlot.SKILL_3, () -> ModKeyMappings.POWER_SKILL_3),
   SKILL_4(VampireSkillSlot.SKILL_4, () -> ModKeyMappings.POWER_SKILL_4),
   SKILL_5(VampireSkillSlot.SKILL_5, () -> ModKeyMappings.POWER_SKILL_5);

   private final VampireSkillSlot slot;
   private final VampireHudSlot.KeyMappingSupplier keyMappingSupplier;
   private final ResourceLocation icon;

   private VampireHudSlot(VampireSkillSlot slot, VampireHudSlot.KeyMappingSupplier keyMappingSupplier) {
      this.slot = slot;
      this.keyMappingSupplier = keyMappingSupplier;
      this.icon = new ResourceLocation("jojo", "textures/gui/vampire/" + slot.id() + ".png");
   }

   public String id() {
      return this.slot.id();
   }

   @Override
   public int slotIndex() {
      return this.slot.index();
   }

   @Override
   public Component displayName() {
      return Component.translatable(this.slot.translationKey());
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

   @FunctionalInterface
   private interface KeyMappingSupplier {
      KeyMapping get();
   }
}
