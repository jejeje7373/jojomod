package com.blockclover.client.combat;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.combat.FootstepSurfaceRules;
import com.blockclover.combat.LocomotionAudioRules;
import com.blockclover.registry.CloverSounds;
import java.util.SplittableRandom;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientJumpSounds {
   private static final WeakHashMap<AbstractClientPlayer, ClientJumpSounds.State> STATES = new WeakHashMap<>();
   @Nullable
   private static Consumer<ClientJumpSounds.Played> observer;

   private ClientJumpSounds() {
   }

   public static void observe(@Nullable Consumer<ClientJumpSounds.Played> listener) {
      observer = listener;
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof AbstractClientPlayer p && p.level().isClientSide()) {
            tick(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> STATES.clear());
   }

   static boolean landingCovers(LivingEntity actor, double tick) {
      ClientJumpSounds.State state = actor instanceof AbstractClientPlayer p ? STATES.get(p) : null;
      return state != null && Math.abs(tick - state.landedAt) < 3.0;
   }

   private static void tick(AbstractClientPlayer p) {
      Minecraft mc = Minecraft.getInstance();
      Entity listener = mc.getCameraEntity();
      boolean local = p == mc.player;
      if (local || listener != null && !(p.distanceToSqr(listener) > 576.0)) {
         ClientJumpSounds.State state = STATES.computeIfAbsent(p, k -> new ClientJumpSounds.State());
         boolean eligible = p.isAlive()
            && !p.isSpectator()
            && !p.isPassenger()
            && !p.isInWater()
            && !p.isInLava()
            && !p.isSwimming()
            && !p.isFallFlying()
            && !p.onClimbable()
            && !p.getAbilities().flying
            && !p.isSleeping();
         double now = p.level().getGameTime();
         boolean intent = local ? ((LocalPlayer)p).input.keyPresses.jump() && !ClientTakes.casting(p, now) : p.hurtTime == 0 && !ClientTakes.casting(p, now);
         if (p.onGround()) {
            state.running = p.isSprinting() || Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) > 0.25;
            FootstepSurfaceRules.Surface under = ClientGreatswordSounds.surfaceUnder(p);
            if (under != null) {
               state.floor = under;
            }
         }

         LocomotionAudioRules.Jump jump = state.tracker.update(p.onGround(), p.getY(), eligible, intent, local ? 0.15 : 0.6);
         if (jump != LocomotionAudioRules.Jump.NONE && !p.isSilent()) {
            FootstepSurfaceRules.Surface surface = state.floor;
            if (surface != null) {
               LocomotionAudioRules.Take take = state.bag.commit();
               boolean landing = jump == LocomotionAudioRules.Jump.LANDING;
               if (landing) {
                  state.landedAt = now;
               }

               String key = FootstepSurfaceRules.recordingKey(surface, landing || state.running, take.slot());
               float pitch = (1.0F + take.jitter()) * (landing ? 0.92F : 1.0F);
               float volume = take.gain() * (landing ? (state.running ? 1.0F : 0.9F) : 0.7F);
               SoundEvent sound = CloverSounds.footstep(key, local);
               SimpleSoundInstance instance = local
                  ? CloverLocalAudio.centered(sound, SoundSource.PLAYERS, volume, pitch, SoundInstance.createUnseededRandom())
                  : new SimpleSoundInstance(sound, p.getSoundSource(), volume, pitch, SoundInstance.createUnseededRandom(), p.getX(), p.getY(), p.getZ());
               mc.getSoundManager().play(instance);
               if (observer != null) {
                  observer.accept(new ClientJumpSounds.Played(p.getId(), jump, sound.location().toString(), pitch, volume, state.running));
               }
            }
         }
      } else {
         STATES.remove(p);
      }
   }

   public record Played(int entityId, LocomotionAudioRules.Jump kind, String soundId, float pitch, float volume, boolean running) {
   }

   private static final class State {
      final LocomotionAudioRules.JumpTracker tracker = new LocomotionAudioRules.JumpTracker();
      final LocomotionAudioRules.StepBag bag = new LocomotionAudioRules.StepBag(new SplittableRandom());
      boolean running;
      @Nullable
      FootstepSurfaceRules.Surface floor;
      double landedAt = Double.NEGATIVE_INFINITY;
   }
}
