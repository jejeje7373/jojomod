package net.arna.jcraft.common.item;

import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;

public abstract class SpecObtainmentItem extends Item {
   protected boolean warned = false;
   protected final RegistrySupplier<SpecType> switchTo;

   public SpecObtainmentItem(Properties settings, RegistrySupplier<SpecType> switchTo) {
      super(settings);
      this.switchTo = switchTo;
   }

   private boolean setSpec(Player player) {
      if (player == null) {
         return false;
      } else {
         JComponentPlatformUtils.getSpecData(player).setType((SpecType)this.switchTo.get());
         if (!player.level().isClientSide()) {
            player.awardStat((ResourceLocation)JStatRegistry.SPECS_CHANGED.get());
         }

         this.warned = false;
         return true;
      }
   }

   protected boolean tryGetSpec(Player player) {
      JSpec<?, ?> spec = JUtils.getSpec(player);
      if (spec != null) {
         if (spec.getType() != this.switchTo.get()) {
            if (!this.warned) {
               player.sendSystemMessage(Component.translatable("warning.jcraft.spec.change"));
               this.warned = true;
               return false;
            } else {
               return this.setSpec(player);
            }
         } else {
            return false;
         }
      } else {
         return this.setSpec(player);
      }
   }
}
