package com.jojo.mod.client.sound;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import java.util.Locale;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskAct4VHitSoundDucker {
   private static final float VICTIM_HURT_VOLUME_SCALE = 0.25F;
   private static final float ALREADY_DUCKED_MAX_VOLUME = 0.3F;
   private static final double VICTIM_SOUND_MATCH_RADIUS = 5.0;

   private TuskAct4VHitSoundDucker() {
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onPlaySound(PlaySoundEvent event) {
      SoundInstance sound = event.getSound();
      if (sound != null && !(sound instanceof TuskScaledSoundInstance)) {
         if (isHurtSound(sound)) {
            if (!(1.0F <= 0.3F)) {
               boolean nearVictim = TuskAct4VHitClientState.isSoundNearActiveVictim(sound.getX(), sound.getY(), sound.getZ(), 5.0);
               boolean localRelativeVictim = TuskAct4VHitClientState.isLocalVictimLocked() && (sound.isRelative() || isListenerOrigin(sound));
               if (nearVictim || localRelativeVictim) {
                  event.setSound(TuskScaledSoundInstance.wrap(sound, 0.25F));
               }
            }
         }
      }
   }

   private static boolean isHurtSound(SoundInstance sound) {
      if (isHurtLocation(sound.getLocation())) {
         return true;
      } else {
         Sound resolved = sound.getSound();
         return resolved != null && isHurtLocation(resolved.getLocation());
      }
   }

   private static boolean isHurtLocation(ResourceLocation location) {
      return location == null ? false : location.getPath().toLowerCase(Locale.ROOT).contains("hurt");
   }

   private static boolean isListenerOrigin(SoundInstance sound) {
      return Math.abs(sound.getX()) < 1.0E-4 && Math.abs(sound.getY()) < 1.0E-4 && Math.abs(sound.getZ()) < 1.0E-4;
   }
}
