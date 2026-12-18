package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.combat.HitFeelRules;
import com.blockclover.combat.HitFeelSoundRules;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ClientHitFeelSound {
   private static final Map<String, SoundEvent> EVENTS = new HashMap<>();

   private ClientHitFeelSound() {
   }

   public static void hit(HitFeelRules.Plan plan, @Nullable String family, Vec3 pos, boolean bystander, boolean play) {
      for (HitFeelRules.Layer layer : HitFeelRules.soundOf(HitFeelRules.data(), plan, family == null ? "none" : family)) {
         play(layer.name(), (float)layer.gain(), (float)layer.pitch(), bystander ? pos : null, play);
      }
   }

   public static void release(Entity caster) {
      if (CloverLocalAudio.isLocalPlayer(caster)) {
         HitFeelRules.Data d = HitFeelRules.data();
         String name = d.release().sound();
         play(name, (float)(d.sound().master() * d.sound().gain().getOrDefault(name, 0.0)), 1.0F, null, true);
      }
   }

   static void resolveRelease() {
      play(HitFeelRules.data().release().sound(), 1.0F, 1.0F, null, false);
   }

   private static void play(String layer, float volume, float pitch, @Nullable Vec3 at, boolean play) {
      if (volume > 0.0F) {
         SoundEvent sound = EVENTS.computeIfAbsent(layer, l -> SoundEvent.createVariableRangeEvent(BlockClover.id(HitFeelSoundRules.event(l))));
         SoundInstance instance = at == null
            ? CloverLocalAudio.centered(sound, SoundSource.PLAYERS, volume, pitch, SoundInstance.createUnseededRandom())
            : new SimpleSoundInstance(
               sound.location(), SoundSource.PLAYERS, volume, pitch, SoundInstance.createUnseededRandom(), false, 0, Attenuation.NONE, at.x, at.y, at.z, false
            );
         if (play) {
            Minecraft.getInstance().getSoundManager().play(instance);
         } else {
            instance.resolve(Minecraft.getInstance().getSoundManager());
         }
      }
   }
}
