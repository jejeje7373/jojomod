package com.blockclover.client.audio;

import com.blockclover.audio.CloverLocalAudioRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverLocalAudio {
   private static final Map<Integer, List<SoundInstance>> POSITIONAL = new HashMap<>();

   private CloverLocalAudio() {
   }

   public static boolean isLocalPlayer(@Nullable Entity entity) {
      LocalPlayer local = Minecraft.getInstance().player;
      return local != null && entity == local;
   }

   public static boolean isLocalPlayerId(int entityId) {
      LocalPlayer local = Minecraft.getInstance().player;
      return local != null && CloverLocalAudioRules.isOwner(local.getId(), entityId);
   }

   public static SimpleSoundInstance centered(SoundEvent sound, SoundSource source, float volume, float pitch, RandomSource random) {
      return new SimpleSoundInstance(sound.location(), source, volume, pitch, random, false, 0, Attenuation.NONE, 0.0, 0.0, 0.0, true);
   }

   public static void play(SoundEvent sound, SoundSource source, float volume, float pitch) {
      Minecraft.getInstance().getSoundManager().play(centered(sound, source, volume, pitch, SoundInstance.createUnseededRandom()));
   }

   public static void playFrom(int owner, Vec3 at, SoundEvent sound, SoundSource source, float volume, float pitch) {
      SoundManager manager = Minecraft.getInstance().getSoundManager();
      List<SoundInstance> voices = POSITIONAL.computeIfAbsent(owner, ignored -> new ArrayList<>());
      voices.removeIf(voice -> !manager.isActive(voice));
      SimpleSoundInstance instance = new SimpleSoundInstance(
         sound.location(), source, volume, pitch, SoundInstance.createUnseededRandom(), false, 0, Attenuation.LINEAR, at.x, at.y, at.z, false
      );
      voices.add(instance);
      manager.play(instance);
   }

   public static void conceal(int owner) {
      List<SoundInstance> voices = POSITIONAL.remove(owner);
      if (voices != null) {
         voices.forEach(Minecraft.getInstance().getSoundManager()::stop);
      }
   }

   public static void clearPositional() {
      SoundManager manager = Minecraft.getInstance().getSoundManager();
      POSITIONAL.values().forEach(voices -> voices.forEach(manager::stop));
      POSITIONAL.clear();
   }

   public static void forgetSource(int owner) {
      POSITIONAL.remove(owner);
   }
}
