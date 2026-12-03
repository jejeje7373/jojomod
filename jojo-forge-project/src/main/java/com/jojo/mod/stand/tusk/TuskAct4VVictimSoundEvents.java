package com.jojo.mod.stand.tusk;

import java.util.Locale;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.event.PlayLevelSoundEvent.AtEntity;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class TuskAct4VVictimSoundEvents {
   private static final float VICTIM_HURT_VOLUME_SCALE = 0.25F;

   private TuskAct4VVictimSoundEvents() {
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onSoundAtEntity(AtEntity event) {
      if (!event.getLevel().isClientSide()) {
         if (TuskCombatHandler.isActiveAct4VHitVictim(event.getEntity())) {
            if (isHurtSound(event.getSound())) {
               event.setNewVolume(Math.max(0.0F, event.getNewVolume()) * 0.25F);
            }
         }
      }
   }

   private static boolean isHurtSound(Holder<SoundEvent> sound) {
      if (sound != null && !sound.unwrapKey().isEmpty()) {
         ResourceLocation location = ((ResourceKey)sound.unwrapKey().get()).location();
         return location.getPath().toLowerCase(Locale.ROOT).contains("hurt");
      } else {
         return false;
      }
   }
}
