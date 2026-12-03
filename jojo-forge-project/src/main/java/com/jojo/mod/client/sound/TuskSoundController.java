package com.jojo.mod.client.sound;

import com.jojo.mod.network.S2CTuskSoundPacket;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

public final class TuskSoundController {
   private static final Map<TuskSoundController.SoundKey, SoundInstance> CONTROLLED = new HashMap<>();

   private TuskSoundController() {
   }

   public static void handle(S2CTuskSoundPacket packet) {
      if (packet != null && packet.soundId() != null) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null) {
            TuskSoundController.SoundKey key = new TuskSoundController.SoundKey(packet.keyEntityId(), packet.soundId());
            if (packet.action() == 3) {
               stop(minecraft, key);
            } else {
               SoundEvent event = (SoundEvent)ForgeRegistries.SOUND_EVENTS.getValue(packet.soundId());
               if (event != null) {
                  if (packet.action() == 1 || packet.action() == 2) {
                     stop(minecraft, key);
                  }

                  Entity followed = !packet.nonSpatial() && packet.followEntityId() >= 0 ? minecraft.level.getEntity(packet.followEntityId()) : null;
                  SoundInstance instance = (SoundInstance)(packet.nonSpatial()
                     ? new TuskFlatSoundInstance(event, packet.volume(), packet.pitch())
                     : (
                        followed == null
                           ? new TuskFixedSoundInstance(event, packet.position(), packet.volume(), packet.pitch())
                           : new TuskFollowingSoundInstance(event, followed, packet.volume(), packet.pitch())
                     ));
                  minecraft.getSoundManager().play(instance);
                  if (packet.action() == 1 || packet.action() == 2) {
                     CONTROLLED.put(key, instance);
                  }
               }
            }
         }
      }
   }

   public static void reset() {
      Minecraft minecraft = Minecraft.getInstance();

      for (SoundInstance sound : CONTROLLED.values()) {
         minecraft.getSoundManager().stop(sound);
      }

      CONTROLLED.clear();
      TuskAct4VSoundIsolation.reset();
   }

   private static void stop(Minecraft minecraft, TuskSoundController.SoundKey key) {
      SoundInstance previous = CONTROLLED.remove(key);
      if (previous != null) {
         minecraft.getSoundManager().stop(previous);
      }
   }

   private static record SoundKey(int entityId, ResourceLocation soundId) {
   }
}
