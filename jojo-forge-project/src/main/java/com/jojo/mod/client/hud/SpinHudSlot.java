package com.jojo.mod.client.hud;

import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.client.spin.SpinClientData;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public enum SpinHudSlot implements CombatHudSlot {
   SKILL_1(1, () -> ModKeyMappings.POWER_SKILL_1),
   SKILL_2(2, () -> ModKeyMappings.POWER_SKILL_2),
   SKILL_3(3, () -> ModKeyMappings.POWER_SKILL_3),
   SKILL_4(4, () -> ModKeyMappings.POWER_SKILL_4);

   private final int slot;
   private final Supplier<KeyMapping> keyMapping;
   private final ResourceLocation icon;

   private SpinHudSlot(int slot, Supplier<KeyMapping> keyMapping) {
      this.slot = slot;
      this.keyMapping = keyMapping;
      this.icon = new ResourceLocation("jojo", "textures/gui/spin/skill_" + slot + ".png");
   }

   @Override
   public int slotIndex() {
      return this.slot;
   }

   @Override
   public Component displayName() {
      boolean unlocked = SpinClientData.canUseSkillSlot(this.slot);
      return unlocked ? Component.translatable("hud.jojo.spin.skill_" + this.slot) : Component.translatable("hud.jojo.skill_locked");
   }

   @Override
   public String keyLabel() {
      KeyMapping mapping = this.keyMapping.get();
      return mapping == null ? "?" : mapping.getTranslatedKeyMessage().getString();
   }

   @Override
   public ResourceLocation icon() {
      return this.icon;
   }

   @Override
   public boolean isKeyDown() {
      if (this.slot == 3 && SpinClientData.isPrecisionMode()) {
         return true;
      } else {
         KeyMapping var1 = this.keyMapping.get();
         return var1 != null && var1.isDown();
      }
   }
}
