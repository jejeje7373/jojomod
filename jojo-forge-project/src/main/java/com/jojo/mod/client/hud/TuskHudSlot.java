package com.jojo.mod.client.hud;

import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.client.stand.TuskClientData;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public enum TuskHudSlot implements CombatHudSlot {
   SKILL_1(1, () -> ModKeyMappings.POWER_SKILL_1),
   SKILL_2(2, () -> ModKeyMappings.POWER_SKILL_2),
   SKILL_3(3, () -> ModKeyMappings.POWER_SKILL_3),
   SKILL_4(4, () -> ModKeyMappings.POWER_SKILL_4),
   SKILL_5(5, () -> ModKeyMappings.POWER_SKILL_5);

   private final int slot;
   private final Supplier<KeyMapping> keyMapping;

   private TuskHudSlot(int slot, Supplier<KeyMapping> keyMapping) {
      this.slot = slot;
      this.keyMapping = keyMapping;
   }

   public static TuskHudSlot[] orderedValues() {
      return values();
   }

   private int resolvedSkillSlot() {
      if (TuskClientData.getCurrentAct() == 3) {
         if (this.slot == 2) {
            return 3;
         }

         if (this.slot == 3) {
            return 2;
         }
      }

      return this.slot;
   }

   @Override
   public int slotIndex() {
      return this.resolvedSkillSlot();
   }

   @Override
   public Component displayName() {
      int act = Math.max(1, TuskClientData.getCurrentAct());
      int skillSlot = this.resolvedSkillSlot();
      return Component.translatable("hud.jojo.stand.tusk.act" + act + ".skill_" + skillSlot);
   }

   @Override
   public String keyLabel() {
      KeyMapping mapping = this.keyMapping.get();
      return mapping == null ? "?" : mapping.getTranslatedKeyMessage().getString();
   }

   @Override
   public ResourceLocation icon() {
      int act = Math.max(1, TuskClientData.getCurrentAct());
      return new ResourceLocation("jojo", "textures/gui/stand/tusk/act" + act + "/skill_" + this.resolvedSkillSlot() + ".png");
   }

   @Override
   public boolean isKeyDown() {
      KeyMapping mapping = this.keyMapping.get();
      return mapping != null && mapping.isDown();
   }
}
