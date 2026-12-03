package com.jojo.mod.client.sound;

import com.jojo.mod.JojoMod;
import com.jojo.mod.mixin.client.ChannelAccessor;
import com.jojo.mod.mixin.client.SoundEngineAccessor;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.ChannelAccess.ChannelHandle;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.lwjgl.openal.AL10;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StandArrowSoundStartHandler {
   private static final ResourceLocation STAND_ARROW_SOUND_ID = new ResourceLocation("jojo", "stand_arrow_use");
   private static final int MAX_CHANNEL_WAIT_TICKS = 20;
   private static final ConcurrentLinkedQueue<StandArrowSoundStartHandler.PendingSound> PENDING = new ConcurrentLinkedQueue<>();

   private StandArrowSoundStartHandler() {
   }

   @SubscribeEvent
   public static void onPlaySound(PlaySoundEvent event) {
      SoundInstance sound = event.getSound();
      if (sound != null && STAND_ARROW_SOUND_ID.equals(sound.getLocation())) {
         PENDING.offer(new StandArrowSoundStartHandler.PendingSound(event.getEngine(), sound));
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END && !PENDING.isEmpty()) {
         int pendingCount = PENDING.size();

         for (int index = 0; index < pendingCount; index++) {
            StandArrowSoundStartHandler.PendingSound pending = PENDING.poll();
            if (pending == null) {
               break;
            }

            if (!tryApplyOffset(pending)) {
               pending.waitTicks++;
               if (pending.waitTicks <= 20) {
                  PENDING.offer(pending);
               } else {
                  JojoMod.LOGGER.warn("[StandArrowSound] Could not find an OpenAL channel for {} within {} ticks", pending.sound.getLocation(), 20);
               }
            }
         }
      }
   }

   private static boolean tryApplyOffset(StandArrowSoundStartHandler.PendingSound pending) {
      Map<SoundInstance, ChannelHandle> channels = ((SoundEngineAccessor)pending.engine).jojo$getInstanceToChannel();
      ChannelHandle handle = channels.get(pending.sound);
      if (handle != null && !handle.isStopped()) {
         float seconds = Math.max(0.0F, 0.35F);
         handle.execute(channel -> {
            int source = ((ChannelAccessor)channel).jojo$getSource();
            AL10.alSourcef(source, 4132, seconds);
            int error = AL10.alGetError();
            if (error != 0) {
               JojoMod.LOGGER.warn("[StandArrowSound] OpenAL start offset {}s failed with error {}", seconds, error);
            }
         });
         return true;
      } else {
         return false;
      }
   }

   private static final class PendingSound {
      private final SoundEngine engine;
      private final SoundInstance sound;
      private int waitTicks;

      private PendingSound(SoundEngine engine, SoundInstance sound) {
         this.engine = engine;
         this.sound = sound;
      }
   }
}
