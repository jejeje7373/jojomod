package com.blockclover.client.combat;

import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FootstepSurfaceRules;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.combat.LocomotionAudioRules;
import com.blockclover.combat.PlayerFootsteps;
import com.blockclover.magic.CloverDemonSlayerRules;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.mixin.CastSoundChannelAccessor;
import com.blockclover.network.GreatswordContactPayload;
import com.blockclover.registry.CloverSounds;
import com.mojang.blaze3d.audio.Channel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.openal.AL10;

public final class ClientGreatswordSounds {
   @Nullable
   private static Consumer<ClientGreatswordSounds.Played> observer;
   private static final Map<AbstractClientPlayer, ClientGreatswordSounds.Playback> ACTIVE = new HashMap<>();

   private ClientGreatswordSounds() {
   }

   public static void observe(@Nullable Consumer<ClientGreatswordSounds.Played> listener) {
      observer = listener;
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(RegisterClientPayloadHandlersEvent.class, e -> e.register(GreatswordContactPayload.TYPE, (msg, ctx) -> receive(msg)));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof AbstractClientPlayer p && audible(p)) {
            ACTIVE.computeIfAbsent(p, k -> new ClientGreatswordSounds.Playback());
         }
      });
      NeoForge.EVENT_BUS.addListener(ClientGreatswordSounds::frame);
      NeoForge.EVENT_BUS.addListener(ClientGreatswordSounds::decoded);
      NeoForge.EVENT_BUS.addListener(e -> {
         ACTIVE.values().forEach(ClientGreatswordSounds.Playback::stop);
         ACTIVE.clear();
      });
   }

   private static boolean audible(AbstractClientPlayer p) {
      Minecraft mc = Minecraft.getInstance();
      Entity listener = mc.getCameraEntity();
      return p.level() == mc.level
         && !p.isRemoved()
         && !p.isSilent()
         && p.isAlive()
         && !p.isSpectator()
         && (p == mc.player || listener != null && p.distanceToSqr(listener) < 576.0);
   }

   private static void decoded(PlaySoundSourceEvent event) {
      if (event.getSound() instanceof ClientGreatswordSounds.Voice v) {
         Channel var6 = event.getChannel();
         double offset = v.offset + (System.nanoTime() - v.dispatched) * v.rate / 1.0E9;
         if (!v.cancelled && !(offset >= v.duration)) {
            int source = ((CastSoundChannelAccessor)var6).blockclover$source();
            if (AL10.alGetSourcei(source, 4105) != 0) {
               AL10.alSourcef(source, 4132, (float)offset);
            }
         } else {
            var6.stop();
         }
      }
   }

   private static void report(
      LivingEntity actor, GreatswordCues.Cue cue, String sound, int strike, String clip, double seconds, double offset, Vec3 position, float pitch
   ) {
      if (observer != null) {
         observer.accept(
            new ClientGreatswordSounds.Played(
               actor.getId(), cue.kind(), sound, strike, clip, cue.frame(), seconds, offset, position, cue.foot(), cue.contactSeconds(), pitch, cue.volume()
            )
         );
      }
   }

   @Nullable
   static FootstepSurfaceRules.Surface surfaceUnder(LivingEntity actor) {
      Level level = actor.level();
      BlockPos ground = actor.getOnPos();
      BlockState below = level.getBlockState(ground);
      if (below.isAir()) {
         return null;
      } else {
         BlockPos above = ground.above();
         BlockState cover = level.getBlockState(above);
         boolean overlaid = cover.is(BlockTags.COMBINATION_STEP_SOUND_BLOCKS) || cover.is(BlockTags.INSIDE_STEP_SOUND_BLOCKS);
         SoundType material = overlaid ? cover.getSoundType(level, above, actor) : below.getSoundType(level, ground, actor);
         return FootstepSurfaceRules.classify(material.getStepSound().location().getPath());
      }
   }

   private static void receive(GreatswordContactPayload msg) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null
         && level.getEntity(msg.caster()) instanceof AbstractClientPlayer p
         && audible(p)
         && CloverUnrealSword.held(p)
         && msg.strike() >= 0
         && msg.strike() <= ComboOneChain.COUNT) {
         ClientGreatswordSounds.Playback play = ACTIVE.computeIfAbsent(p, k -> new ClientGreatswordSounds.Playback());
         if (msg.strokeTick() > play.lastContact) {
            play.lastContact = msg.strokeTick();
            play.pending = msg;
         }
      }
   }

   private static void frame(Pre e) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isPaused() && !ACTIVE.isEmpty()) {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Iterator<Entry<AbstractClientPlayer, ClientGreatswordSounds.Playback>> entries = ACTIVE.entrySet().iterator();

         while (entries.hasNext()) {
            Entry<AbstractClientPlayer, ClientGreatswordSounds.Playback> entry = entries.next();
            if (audible(entry.getKey())) {
               entry.getValue().update(entry.getKey(), partial);
            } else {
               entry.getValue().stop();
               entries.remove();
            }
         }
      }
   }

   private record ActiveVoice(ClientGreatswordSounds.Voice voice, double contact, double end) {
   }

   public static final class Footsteps {
      private String clip = "";
      private double duration;
      private double lastSeconds;
      private double lastNow = Double.NaN;
      private final double[] contacts = new double[]{Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
      private final double[] heardAt = new double[]{Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
      private final ClientGreatswordSounds.Voice[] leading = new ClientGreatswordSounds.Voice[2];
      final LocomotionAudioRules.StepBag bag = new LocomotionAudioRules.StepBag(new SplittableRandom());
      private long lap;

      public void reset() {
         if (!this.clip.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            double now = mc.level == null ? this.lastNow : (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            this.resetAt(now);
         }
      }

      private void resetAt(double now) {
         if (!this.clip.isEmpty()) {
            this.clip = "";
            this.lap = 0L;

            for (int side = 0; side < 2; side++) {
               if (this.leading[side] != null && this.heardAt[side] > now) {
                  this.leading[side].cancel();
                  this.heardAt[side] = Double.NEGATIVE_INFINITY;
               }

               this.leading[side] = null;
               this.contacts[side] = Double.NEGATIVE_INFINITY;
            }
         }
      }

      public void update(LivingEntity actor, String clipId, double seconds, double now) {
         if (!GreatswordCues.movement(clipId, 0L).isEmpty() && !actor.isSilent() && PlayerFootsteps.grounded(actor)) {
            if (!(now < this.lastNow) || !(this.lastNow - now < 1.0)) {
               boolean discontinuity = now < this.lastNow || now - this.lastNow > 6.0;
               if (!clipId.equals(this.clip) || discontinuity) {
                  this.resetAt(now);
                  if (discontinuity) {
                     this.heardAt[0] = this.heardAt[1] = Double.NEGATIVE_INFINITY;
                  }

                  this.clip = clipId;
                  this.duration = this.clip.equals("mv_yuno_wind_blades_shower_007/terrain_plants")
                     ? 0.5
                     : (this.clip.contains("_loop") ? ComboOneMotion.locomotionDuration(this.clip) : 0.0);
                  this.lastSeconds = this.duration > 0.0 ? seconds % this.duration : seconds;
               }

               if (this.duration > 0.0) {
                  seconds %= this.duration;
               }

               long previous = this.lap;
               double travel = seconds - this.lastSeconds;
               if (this.duration > 0.0 && travel < -this.duration / 2.0) {
                  travel += this.duration;
                  this.lap++;
               }

               double elapsed = Math.max(0.0, now - this.lastNow) / 20.0;
               if (travel < -0.05 || travel > elapsed + 0.12) {
                  this.resetAt(now);
                  this.clip = clipId;
                  previous = this.lap;
               }

               double clock = this.lap * this.duration + seconds;
               if (previous != this.lap) {
                  this.emit(actor, previous, clock, now);
               }

               this.emit(actor, this.lap, clock, now);
               if (this.duration > 0.0) {
                  this.emit(actor, this.lap + 1L, clock, now);
               }

               this.lastNow = now;
               this.lastSeconds = seconds;
            }
         } else {
            this.resetAt(now);
         }
      }

      private void emit(LivingEntity actor, long cycle, double clock, double now) {
         double base = cycle * this.duration;
         boolean running = GreatswordCues.running(this.clip);

         for (GreatswordCues.Cue cue : GreatswordCues.movement(this.clip, cycle)) {
            if (cue.kind().equals("step")) {
               int side = cue.foot().equals("right") ? 1 : 0;
               double contact = base + cue.contactSeconds();
               if (!(contact <= this.contacts[side]) && !(clock - contact > 0.09)) {
                  FootstepSurfaceRules.Surface surface = ClientGreatswordSounds.surfaceUnder(actor);
                  if (surface != null) {
                     LocomotionAudioRules.Take take = this.bag.peek();
                     float pitch = take.pitch(side == 1);
                     GreatswordCues.Cue resolved = GreatswordCues.resolveStep(cue, surface, running, take.slot(), pitch, take.gain());
                     double onset = base + resolved.onset();
                     if (!(clock < onset)) {
                        this.contacts[side] = contact;
                        double landing = now + (contact - clock) * 20.0;
                        if (!(Math.abs(landing - this.heardAt[side]) < 1.5) && !ClientJumpSounds.landingCovers(actor, landing)) {
                           this.heardAt[side] = landing;
                           Vec3 pos = actor.getPosition((float)(now - Math.floor(now)));
                           double offset = Math.max(0.0, clock - onset) * pitch;
                           if (!(offset >= resolved.length())) {
                              this.bag.commit();
                              ClientGreatswordSounds.Voice voice = new ClientGreatswordSounds.Voice(
                                 resolved, pos, actor == Minecraft.getInstance().player, actor.getSoundSource(), offset, pitch
                              );
                              Minecraft.getInstance().getSoundManager().play(voice);
                              this.leading[side] = voice;
                              ClientGreatswordSounds.report(actor, resolved, resolved.sound(), 0, this.clip, clock - base, offset, pos, pitch);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static final class Playback {
      final ClientGreatswordSounds.Footsteps feet = new ClientGreatswordSounds.Footsteps();
      String clip = "";
      int strike;
      long stroke;
      long lastContact = Long.MIN_VALUE;
      long lap;
      double last;
      double duration;
      boolean loop;
      @Nullable
      GreatswordContactPayload pending;
      final List<ClientGreatswordSounds.ActiveVoice> voices = new ArrayList<>();
      final double[] stepContacts = new double[]{Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};

      void stop() {
         this.voices.forEach(v -> v.voice.cancel());
         this.voices.clear();
         this.stepContacts[0] = this.stepContacts[1] = Double.NEGATIVE_INFINITY;
         this.feet.reset();
      }

      void play(
         AbstractClientPlayer p,
         GreatswordCues.Cue c,
         String id,
         int number,
         double seconds,
         double offset,
         Vec3 position,
         double now,
         double rate,
         double pitch
      ) {
         if (!(offset >= c.length())) {
            ClientGreatswordSounds.Voice v = new ClientGreatswordSounds.Voice(
               c, position, p == Minecraft.getInstance().player, SoundSource.PLAYERS, offset, pitch
            );
            Minecraft.getInstance().getSoundManager().play(v);
            this.voices
               .add(
                  new ClientGreatswordSounds.ActiveVoice(
                     v, now + Math.max(0.0, c.frame() / 60.0 - seconds) * 20.0 / rate, now + (c.length() - offset) * 20.0 / pitch
                  )
               );
            ClientGreatswordSounds.report(p, c, c.sound(), number, id, seconds, offset, position, (float)pitch);
         }
      }

      void play(AbstractClientPlayer p, GreatswordCues.Cue c, String id, int number, double seconds, double offset, Vec3 position, double now, double rate) {
         this.play(p, c, id, number, seconds, offset, position, now, rate, rate);
      }

      void events(AbstractClientPlayer p, List<GreatswordCues.Cue> cues, double clock, double base, double from, boolean enter, double now, double rate) {
         boolean running = GreatswordCues.running(this.clip);

         for (GreatswordCues.Cue c : cues) {
            if (c.kind().equals("step")) {
               int side = c.foot().equals("right") ? 1 : 0;
               double contact = c.contactSeconds() + base;
               if (!(contact <= this.stepContacts[side]) && (enter ? !(contact < clock - 0.05) : !(clock - contact > 0.09))) {
                  FootstepSurfaceRules.Surface surface = ClientGreatswordSounds.surfaceUnder(p);
                  LocomotionAudioRules.Take take = this.feet.bag.peek();
                  float pitch = take.pitch(side == 1);
                  GreatswordCues.Cue resolved = surface == FootstepSurfaceRules.Surface.DIRT
                     ? GreatswordCues.resolveStep(c, surface, running, take.slot(), pitch, take.gain())
                     : GreatswordCues.resolveStep(c, FootstepSurfaceRules.Surface.GRASS, false, take.slot(), pitch, take.gain());
                  double onset = resolved.onset() + base;
                  if (!(onset > clock) && (p.onGround() || !(p.getDeltaMovement().y() < -0.1))) {
                     this.stepContacts[side] = contact;
                     if (!ClientJumpSounds.landingCovers(p, now + (c.contactSeconds() + base - clock) * 20.0 / rate)) {
                        this.feet.bag.commit();
                        this.play(p, resolved, this.clip, this.strike, clock - base, Math.max(0.0, clock - onset) * pitch, p.position(), now, rate * pitch);
                     }
                  }
               }
            } else {
               double contact = c.frame() / 60.0 + base;
               double baseScale = this.strike > 0 ? CloverDemonSlayerRules.STRING_RATE : 1.0;
               double onset = contact - (contact - (c.onset() + base)) * baseScale;
               if (!(onset > clock) && (enter ? !(contact < clock - 0.05) : !(onset <= from))) {
                  double offset = Math.max(0.0, clock - onset) / baseScale;
                  double pitch = this.strike > 0 ? rate / baseScale : rate;
                  this.play(p, c, this.clip, this.strike, clock - base, offset, p.position(), now, rate, pitch);
               }
            }
         }
      }

      void update(AbstractClientPlayer p, float partial) {
         double now = (double)p.level().getGameTime() + partial;
         this.voices.removeIf(v -> v.end < now);
         if (!CloverUnrealSword.held(p)) {
            if (!this.clip.isEmpty() || this.pending != null) {
               this.stop();
               this.clip = "";
               this.pending = null;
            }

            ClientSwordLocomotion.Clock gait = PlayerFootsteps.owns(p) ? ClientMeleeLocomotion.footsteps(p, now) : null;
            if (gait == null) {
               this.feet.reset();
            } else {
               this.feet.update(p, gait.clip(), gait.seconds(), now);
            }
         } else {
            this.feet.reset();
            ComboOneChain.Phase phase = ClientComboOne.phase(p, now);
            CloverUnrealSword.Start start = ClientComboOne.start(p);
            double rate = 1.0;
            long tick = -1L;
            int number = 0;
            String next;
            double seconds;
            if (phase != null) {
               next = "ue_great_sword_s2_combo_attack_01_all";
               number = phase.strike() + 1;
               seconds = phase.sourceSeconds();
               CloverUnrealSword.Start stroke = start.strokeAt(now);
               tick = stroke.strikeTick();
               rate = stroke.rate();
            } else {
               ClientSwordLocomotion.Frame f = ClientSwordLocomotion.sample(p, partial);
               next = f == null ? "" : f.clipId();
               seconds = f == null ? 0.0 : f.seconds();
               if (start.playingRunAttack(now) && next.equals("ue_great_sword_s2_run_attack_02")) {
                  rate = start.rate();
               }
            }

            boolean enter = !next.equals(this.clip) || number != this.strike || tick != this.stroke;
            if (enter) {
               this.voices.removeIf(v -> {
                  if (v.contact <= now) {
                     return false;
                  } else {
                     v.voice.cancel();
                     return true;
                  }
               });
               this.stepContacts[0] = this.stepContacts[1] = Double.NEGATIVE_INFINITY;
               this.clip = next;
               this.strike = number;
               this.stroke = tick;
               this.lap = 0L;
               this.loop = number == 0 && this.clip.contains("_loop") && !GreatswordCues.movement(this.clip, 0L).isEmpty();
               this.duration = this.loop ? ComboOneMotion.locomotionDuration(this.clip) : 0.0;
            } else if (this.loop && seconds + 0.05 < this.last - this.lap * this.duration) {
               this.lap++;
            }

            double clock = seconds + this.lap * this.duration;
            if (!this.clip.isEmpty() && (enter || clock > this.last)) {
               if (this.strike > 0) {
                  this.events(p, GreatswordCues.strike(this.strike - 1).airs(), clock, 0.0, this.last, enter, now, rate);
               } else {
                  this.events(p, GreatswordCues.movement(this.clip, this.lap), clock, this.lap * this.duration, this.last, enter, now, rate);
                  if (this.loop) {
                     this.events(p, GreatswordCues.movement(this.clip, this.lap + 1L), clock, (this.lap + 1L) * this.duration, this.last, enter, now, rate);
                  }
               }
            }

            this.last = clock;
            if (this.pending != null) {
               GreatswordContactPayload msg = this.pending;
               GreatswordCues.Cut cut = GreatswordCues.strike(msg.strike());
               GreatswordCues.Cue cue = msg.ground() ? cut.ground() : cut.hit();
               boolean running = msg.strike() == ComboOneChain.COUNT;
               double contactRate = running ? 1.0 : CloverDemonSlayerRules.rate(msg.strained());
               double pitch = running ? 1.0 : contactRate / CloverDemonSlayerRules.STRING_RATE;
               double source = GreatswordCues.firstFrame(msg.strike()) / 60.0 + (now - msg.strokeTick()) * contactRate / 20.0;
               double contactAt = cue == null ? 0.0 : cue.frame() / 60.0;
               double shiftedOnset = cue == null ? 0.0 : (running ? cue.onset() : contactAt - (contactAt - cue.onset()) * CloverDemonSlayerRules.STRING_RATE);
               if (cue != null && (running || source >= shiftedOnset)) {
                  this.pending = null;
                  if (source - shiftedOnset < 0.55) {
                     this.play(
                        p,
                        cue,
                        running ? "ue_great_sword_s2_run_attack_02" : "ue_great_sword_s2_combo_attack_01_all",
                        msg.strike() + 1,
                        source,
                        0.0,
                        msg.point(),
                        now,
                        contactRate,
                        pitch
                     );
                  }
               }
            }
         }
      }
   }

   public record Played(
      int entityId,
      String kind,
      String soundId,
      int strike,
      String clipId,
      double frame,
      double seconds,
      double offset,
      Vec3 position,
      String foot,
      double contactSeconds,
      float pitch,
      float volume
   ) {
   }

   private static final class Voice extends AbstractSoundInstance {
      final long dispatched = System.nanoTime();
      final double offset;
      final double duration;
      final double rate;
      volatile boolean cancelled;

      Voice(GreatswordCues.Cue cue, Vec3 pos, boolean owner, SoundSource category, double offset, double rate) {
         super(
            cue.kind().equals("step") ? CloverSounds.footstep(cue.recording(), owner) : CloverSounds.greatsword(cue.recording(), owner),
            category,
            SoundInstance.createUnseededRandom()
         );
         this.offset = offset;
         this.rate = rate;
         this.pitch = (float)rate;
         this.duration = cue.length();
         this.relative = owner;
         if (owner) {
            this.attenuation = Attenuation.NONE;
         } else {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
         }

         this.volume = cue.volume();
      }

      void cancel() {
         this.cancelled = true;
         Minecraft.getInstance().getSoundManager().stop(this);
      }
   }
}
