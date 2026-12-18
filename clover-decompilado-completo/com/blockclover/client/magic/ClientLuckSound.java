package com.blockclover.client.magic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverLuckEquipmentAudioRules;
import com.blockclover.magic.CloverLuckScore;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.registry.CloverSounds;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.jspecify.annotations.Nullable;

public final class ClientLuckSound {
   private static final double SILENT_STOP_GRACE_SECONDS = 0.055;
   private static final Map<ClientLuckSound.Key, ClientLuckSound.Run> RUNS = new HashMap<>();
   private static final Set<Integer> EQUIPMENT_OWNERS = new HashSet<>();
   private static final Map<Integer, ClientLuckSound.EquipmentController> EQUIPMENT = new HashMap<>();
   private static final Map<Integer, AtomicInteger> MELEE_HITS_ACCEPTED = new ConcurrentHashMap<>();
   private static final Map<Integer, AtomicInteger> MELEE_HITS_DECODED = new ConcurrentHashMap<>();
   private static final Map<Integer, Set<String>> MELEE_HIT_SOUNDS = new ConcurrentHashMap<>();
   @Nullable
   private static ClientLevel level;

   private ClientLuckSound() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> frame());
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset(null));
      NeoForge.EVENT_BUS.addListener(Unload.class, e -> {
         if (e.getLevel() == level) {
            reset(null);
         }
      });
      NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, e -> {
         if (e.getSound() instanceof ClientLuckSound.Voice voice) {
            if (!voice.cancelled) {
               voice.run.decoded.incrementAndGet();
               voice.run.audible.add(voice.play.cue.sound());
               if (voice.play.meleeHit) {
                  MELEE_HITS_DECODED.computeIfAbsent(voice.ownerId, k -> new AtomicInteger()).incrementAndGet();
                  MELEE_HIT_SOUNDS.computeIfAbsent(voice.ownerId, k -> ConcurrentHashMap.newKeySet()).add(voice.play.cue.sound());
               }
            }

            CloverCastSound.seek(e, voice.cancelled, voice.offset);
         } else if (e.getSound() instanceof ClientLuckSound.EquipmentVoice voice) {
            CloverCastSound.seek(e, voice.cancelled, voice.offset);
         }
      });
   }

   @Nullable
   public static CloverLuckScore.Cue physicalMeleeHit(int step) {
      if (step >= 0 && step <= 2) {
         return new CloverLuckScore.Cue("brawl_kick_hit", 0.74F, 0.0);
      } else if (step == 3) {
         return new CloverLuckScore.Cue("brawl_kick_hit", 0.86F, 0.0);
      } else if (step == 10 || step == 11) {
         return new CloverLuckScore.Cue("melee_punch_snap", 0.74F, 0.0);
      } else if (step == 12) {
         return new CloverLuckScore.Cue("melee_punch_body", 0.8F, 0.0);
      } else if (step == 13) {
         return new CloverLuckScore.Cue("melee_punch_heavy", 0.88F, 0.0);
      } else if (step >= 20 && step <= 22) {
         return new CloverLuckScore.Cue("brawl_kick_hit", 0.8F, 0.0);
      } else if (step == 23) {
         return new CloverLuckScore.Cue("melee_punch_heavy", 0.92F, 0.0);
      } else {
         return step == 30 ? new CloverLuckScore.Cue("melee_punch_heavy", 0.88F, 0.0) : null;
      }
   }

   private static double physicalDurationTicks(String sound) {
      return switch (sound) {
         case "brawl_kick_hit" -> 16.2;
         case "melee_punch_snap" -> 3.4;
         case "melee_punch_body" -> 5.2;
         case "melee_punch_heavy" -> 6.6;
         default -> 8.0;
      };
   }

   private static double skillSfxDurationTicks(String sound) {
      return switch (sound) {
         case "luck_u_circuit_click" -> 2.0;
         case "luck_u_live_ground_cuff" -> 7.0;
         case "luck_u_spark_hit" -> 5.0;
         case "luck_u_spark_slow" -> 8.5;
         case "luck_u_spark_slow_tail" -> 13.5;
         case "luck_u_spark_snuff" -> 4.0;
         case "luck_u_spark_travel" -> 10.0;
         default -> 20.0;
      };
   }

   public static List<CloverLuckScore.Cue> skillSfxCues(int step) {
      return switch (step) {
         case 1 -> List.of(new CloverLuckScore.Cue("luck_u_spark_travel", 0.44F, 0.0));
         case 2 -> List.of(new CloverLuckScore.Cue("luck_u_spark_hit", 0.54F, 0.0));
         case 3 -> List.of(new CloverLuckScore.Cue("luck_u_spark_hit", 0.64F, 0.0));
         case 4 -> List.of(new CloverLuckScore.Cue("luck_u_spark_slow", 0.54F, 0.0), new CloverLuckScore.Cue("luck_u_spark_slow_tail", 0.44F, 1.5));
         case 5 -> List.of(new CloverLuckScore.Cue("luck_u_spark_snuff", 0.46F, 0.0));
         default -> List.of();
         case 7 -> List.of(new CloverLuckScore.Cue("luck_u_live_ground_cuff", 0.42F, 0.0));
         case 8 -> List.of(new CloverLuckScore.Cue("luck_u_live_ground_cuff", 0.62F, 0.0));
         case 9 -> List.of(new CloverLuckScore.Cue("luck_u_circuit_click", 0.62F, 0.0));
         case 10 -> List.of(new CloverLuckScore.Cue("luck_u_circuit_click", 0.42F, 0.0));
      };
   }

   public static void accept(CloverLuckEventPayload e) {
      CloverLuckScore bank = CloverLuckScore.BANK;
      boolean skillSfx = "skill_sfx".equals(e.event());
      Map<String, List<CloverLuckScore.Cue>> score = bank.scores().get(e.move());
      if (skillSfx || score != null) {
         ClientLevel world = Minecraft.getInstance().level;
         if (level != world) {
            reset(world);
         }

         if (world != null) {
            ClientLuckSound.Key key = new ClientLuckSound.Key(e.casterId(), e.move(), e.start());
            ClientLuckSound.Run run = RUNS.computeIfAbsent(key, k -> new ClientLuckSound.Run());
            String isMelee = e.event();

            int step = switch (isMelee) {
               case "fire", "hit", "swing", "counter", "skill_sfx" -> e.step();
               default -> -1;
            };
            boolean isMelee = "luck_melee".equals(e.move());
            long beatTick = isMelee && !skillSfx ? 0L : e.tick();
            if (run.beats.add(new ClientLuckSound.Beat(e.event(), step, beatTick))) {
               long nowTick = world.getGameTime();
               run.last = nowTick;
               if (skillSfx) {
                  boolean follow = step == 7 || step == 8 || step == 9 || step == 10;
                  double anchor = e.tick() < nowTick && nowTick - e.tick() <= 10L ? nowTick : e.tick();

                  for (CloverLuckScore.Cue cue : skillSfxCues(step)) {
                     if (CloverSounds.move(cue.sound()) != null) {
                        CloverLuckScore.Clip clip = bank.clips().get(cue.sound());
                        double durTicks = clip != null ? clip.ticks() : skillSfxDurationTicks(cue.sound());
                        double when = anchor + cue.offset();
                        boolean fresh = cue.offset() <= 0.0;
                        if (fresh || when + durTicks > run.last) {
                           run.pending.add(new ClientLuckSound.Pending(cue, when, durTicks, e.pos(), follow, false, false, fresh));
                        }
                     }
                  }
               } else {
                  boolean cancel = e.event().equals("cancel") || e.event().equals("interrupt");
                  if (cancel || e.event().equals("off")) {
                     run.pending.clear();

                     for (ClientLuckSound.Voice voice : run.voices) {
                        if (cancel || voice.play.loop) {
                           voice.fade(run.last);
                        }
                     }
                  }

                  boolean follow = e.event().equals("cast") || e.event().equals("dash") || e.event().equals("dodge") || e.event().equals("swing");
                  boolean meleeHit = isMelee && "hit".equals(e.event());
                  boolean instant = "hit".equals(e.event())
                     || "swing".equals(e.event())
                     || "dodge".equals(e.event())
                     || "fire".equals(e.event())
                     || "counter".equals(e.event());
                  double anchor = instant && e.tick() < nowTick && nowTick - e.tick() <= 10L ? nowTick : e.tick();
                  if (meleeHit) {
                     MELEE_HITS_ACCEPTED.computeIfAbsent(e.casterId(), k -> new AtomicInteger()).incrementAndGet();
                     CloverLuckScore.Cue physical = physicalMeleeHit(step);
                     if (physical != null && CloverSounds.move(physical.sound()) != null) {
                        run.pending
                           .add(new ClientLuckSound.Pending(physical, anchor, physicalDurationTicks(physical.sound()), e.pos(), false, false, true, true));
                     }
                  }

                  if ("luck_thunder_god_boots".equals(e.move()) || "luck_thunder_god_gloves".equals(e.move())) {
                     EQUIPMENT_OWNERS.add(e.casterId());
                  }

                  for (CloverLuckScore.Cue cuex : score.getOrDefault(e.event() + "/" + step, List.of())) {
                     CloverLuckScore.Clip clip = bank.clips().get(cuex.sound());
                     if (clip != null) {
                        double when = anchor + cuex.offset();
                        boolean fresh = instant && cuex.offset() <= 0.0;
                        if (fresh || when + clip.ticks() > run.last) {
                           run.pending.add(new ClientLuckSound.Pending(cuex, when, clip.ticks(), e.pos(), follow, false, meleeHit, fresh));
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean hasActiveEquipmentRun(int ownerId) {
      for (ClientLuckSound.Key key : RUNS.keySet()) {
         if (key.owner() == ownerId && ("luck_thunder_god_boots".equals(key.move()) || "luck_thunder_god_gloves".equals(key.move()))) {
            return true;
         }
      }

      return false;
   }

   private static void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (level != mc.level) {
         reset(mc.level);
      }

      if (level != null && !mc.isPaused()) {
         double now = (float)level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         RUNS.entrySet().removeIf(entry -> {
            ClientLuckSound.Run run = entry.getValue();
            int ownerIdx = entry.getKey().owner();
            Entity ownerx = level.getEntity(ownerIdx);
            if (ownerx != null && ownerx.isAlive()) {
               Vec3 pos = ownerx.getEyePosition();
               run.voices.removeIf(voice -> {
                  if (voice.update(now, pos)) {
                     return false;
                  } else {
                     voice.cancel();
                     return true;
                  }
               });
               boolean localOwner = CloverLocalAudio.isLocalPlayer(ownerx);
               run.pending.removeIf(p -> {
                  if (now < p.tick) {
                     return false;
                  } else {
                     double launchTick = p.freshStart && !p.loop && now - p.tick <= 6.0 ? now : p.tick;
                     ClientLuckSound.Voice voice = new ClientLuckSound.Voice(ownerIdx, p, launchTick, run, localOwner);
                     if (voice.update(now, pos)) {
                        run.voices.add(voice);
                        mc.getSoundManager().play(voice);
                     }

                     return true;
                  }
               });
               return run.voices.isEmpty() && run.pending.isEmpty() && now - run.last > 160.0;
            } else {
               run.stop();
               return true;
            }
         });
         double nowSeconds = now / 20.0;
         if (mc.player != null) {
            CloverLuckStatus status = CloverLuckStatus.of(mc.player);
            if (status.boots() || status.gloves() || EQUIPMENT.containsKey(mc.player.getId())) {
               EQUIPMENT_OWNERS.add(mc.player.getId());
            }
         }

         Iterator<Integer> it = EQUIPMENT_OWNERS.iterator();

         while (it.hasNext()) {
            int ownerId = it.next();
            Entity entity = level.getEntity(ownerId);
            ClientLuckSound.EquipmentController controller = EQUIPMENT.get(ownerId);
            if (entity instanceof LivingEntity owner && owner.isAlive()) {
               CloverLuckStatus status = CloverLuckStatus.of(owner);
               CloverLuckEquipmentAudioRules.State wanted = CloverLuckEquipmentAudioRules.State.of(status.boots(), status.gloves());
               if (wanted == CloverLuckEquipmentAudioRules.State.OFF && controller == null) {
                  if (!hasActiveEquipmentRun(ownerId)) {
                     it.remove();
                  }
               } else {
                  if (controller == null) {
                     controller = new ClientLuckSound.EquipmentController();
                     EQUIPMENT.put(ownerId, controller);
                  }

                  controller.sync(wanted, nowSeconds, owner.getEyePosition(), CloverLocalAudio.isLocalPlayer(owner));
                  if (controller.isIdle()) {
                     EQUIPMENT.remove(ownerId);
                     if (!hasActiveEquipmentRun(ownerId)) {
                        it.remove();
                     }
                  }
               }
            } else {
               if (controller != null) {
                  controller.dispose(nowSeconds);
                  EQUIPMENT.remove(ownerId);
               }

               it.remove();
            }
         }
      }
   }

   public static int decoded(int caster, String move, long start) {
      ClientLuckSound.Run run = RUNS.get(new ClientLuckSound.Key(caster, move, start));
      return run == null ? 0 : run.decoded.get();
   }

   public static boolean looping(int caster, String move, long start) {
      ClientLuckSound.EquipmentController controller = EQUIPMENT.get(caster);
      if (controller != null && controller.hasActiveTargetVoice()) {
         CloverLuckEquipmentAudioRules.State state = controller.state();
         if ("luck_thunder_god_boots".equals(move)) {
            return state == CloverLuckEquipmentAudioRules.State.BOOTS || state == CloverLuckEquipmentAudioRules.State.BOTH;
         } else if ("luck_thunder_god_gloves".equals(move)) {
            return state == CloverLuckEquipmentAudioRules.State.GLOVES || state == CloverLuckEquipmentAudioRules.State.BOTH;
         } else {
            return "luck_full_charge".equals(move) ? state == CloverLuckEquipmentAudioRules.State.BOTH : false;
         }
      } else {
         return false;
      }
   }

   public static boolean decoded(int caster, String move, long start, String sound) {
      ClientLuckSound.Run run = RUNS.get(new ClientLuckSound.Key(caster, move, start));
      return run != null && run.audible.contains(sound);
   }

   public static int meleeHitCount(int caster) {
      AtomicInteger c = MELEE_HITS_ACCEPTED.get(caster);
      return c == null ? 0 : c.get();
   }

   public static int meleeHitDecoded(int caster) {
      AtomicInteger c = MELEE_HITS_DECODED.get(caster);
      return c == null ? 0 : c.get();
   }

   public static Set<String> meleeHitSounds(int caster) {
      Set<String> s = MELEE_HIT_SOUNDS.get(caster);
      return s == null ? Set.of() : Set.copyOf(s);
   }

   public static void clearMeleeTelemetry(int caster) {
      MELEE_HITS_ACCEPTED.remove(caster);
      MELEE_HITS_DECODED.remove(caster);
      MELEE_HIT_SOUNDS.remove(caster);
   }

   static void conceal(int owner) {
      RUNS.entrySet().removeIf(entry -> {
         if (entry.getKey().owner != owner) {
            return false;
         } else {
            entry.getValue().stop();
            return true;
         }
      });
      ClientLuckSound.EquipmentController equipment = EQUIPMENT.remove(owner);
      if (equipment != null) {
         equipment.dispose(level == null ? 0.0 : level.getGameTime() / 20.0);
      }

      EQUIPMENT_OWNERS.remove(owner);
   }

   private static void reset(@Nullable ClientLevel next) {
      double nowSeconds = level == null ? 0.0 : level.getGameTime() / 20.0;
      RUNS.values().forEach(ClientLuckSound.Run::stop);
      RUNS.clear();
      EQUIPMENT.values().forEach(controller -> controller.dispose(nowSeconds));
      EQUIPMENT.clear();
      EQUIPMENT_OWNERS.clear();
      MELEE_HITS_ACCEPTED.clear();
      MELEE_HITS_DECODED.clear();
      MELEE_HIT_SOUNDS.clear();
      level = next;
   }

   private record Beat(String event, int step, long tick) {
   }

   private static final class EquipmentController implements CloverLuckEquipmentAudioRules.Listener {
      final CloverLuckEquipmentAudioRules rules = new CloverLuckEquipmentAudioRules(CloverLuckScore.BANK.equipmentMix());
      final EnumMap<CloverLuckEquipmentAudioRules.State, ClientLuckSound.EquipmentVoice> voices = new EnumMap<>(CloverLuckEquipmentAudioRules.State.class);
      final List<ClientLuckSound.StoppingVoice> stopping = new ArrayList<>();
      Vec3 lastPos = Vec3.ZERO;
      boolean lastLocal;

      CloverLuckEquipmentAudioRules.State state() {
         return this.rules.state();
      }

      double clockSeconds() {
         return this.rules.clockSeconds();
      }

      boolean hasActiveTargetVoice() {
         return this.rules.hasActiveTargetBed() && this.voices.containsKey(this.rules.state());
      }

      boolean isIdle() {
         return this.rules.state() == CloverLuckEquipmentAudioRules.State.OFF && this.rules.isEmpty() && this.voices.isEmpty() && this.stopping.isEmpty();
      }

      void sync(CloverLuckEquipmentAudioRules.State wanted, double nowSeconds, Vec3 pos, boolean localOwner) {
         this.lastPos = pos;
         this.lastLocal = localOwner;
         double time = this.rules.advance(nowSeconds, this);
         this.rules.setState(wanted, time, this);

         for (ClientLuckSound.EquipmentVoice voice : this.voices.values()) {
            voice.update(time, pos, localOwner);
         }

         this.stopping.removeIf(entry -> {
            if (time >= entry.cancelAtSeconds) {
               entry.voice.cancel();
               return true;
            } else {
               entry.voice.updatePosition(pos, localOwner);
               return false;
            }
         });
      }

      void dispose(double nowSeconds) {
         this.rules.dispose(nowSeconds, this);
         this.voices.values().forEach(ClientLuckSound.EquipmentVoice::cancel);
         this.voices.clear();
         this.stopping.forEach(entry -> entry.voice.cancel());
         this.stopping.clear();
      }

      @Override
      public void onStart(CloverLuckEquipmentAudioRules.Bed bed, double timeSeconds) {
         String heldKey = bed.state().heldKey();
         if (heldKey != null) {
            String soundKey = CloverLuckScore.BANK.held().get(heldKey);
            if (soundKey != null) {
               CloverLuckScore.Clip clip = CloverLuckScore.BANK.clips().get(soundKey);
               if (clip != null && CloverSounds.move(soundKey) != null) {
                  ClientLuckSound.EquipmentVoice voice = new ClientLuckSound.EquipmentVoice(bed, soundKey, clip.seconds(), this.lastLocal, this.lastPos, this);
                  voice.update(timeSeconds, this.lastPos, this.lastLocal);
                  this.voices.put(bed.state(), voice);
                  Minecraft.getInstance().getSoundManager().play(voice);
               }
            }
         }
      }

      @Override
      public void onStop(CloverLuckEquipmentAudioRules.Bed bed, double timeSeconds, boolean immediate) {
         ClientLuckSound.EquipmentVoice voice = this.voices.remove(bed.state());
         if (voice != null) {
            if (immediate) {
               voice.cancel();
            } else {
               voice.finishSilent();
               this.stopping.add(new ClientLuckSound.StoppingVoice(voice, timeSeconds + 0.055));
            }
         }
      }
   }

   private static final class EquipmentVoice extends AbstractTickableSoundInstance {
      final CloverLuckEquipmentAudioRules.Bed bed;
      final double durationSeconds;
      final boolean localOwner;
      final ClientLuckSound.EquipmentController controller;
      volatile float offset;
      volatile boolean cancelled;
      volatile boolean finishedSilent;

      EquipmentVoice(
         CloverLuckEquipmentAudioRules.Bed bed,
         String soundKey,
         double durationSeconds,
         boolean localOwner,
         Vec3 pos,
         ClientLuckSound.EquipmentController controller
      ) {
         super(CloverSounds.move(soundKey), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.bed = bed;
         this.durationSeconds = durationSeconds;
         this.localOwner = localOwner;
         this.controller = controller;
         this.looping = true;
         this.volume = 0.0F;
         if (localOwner) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
         } else {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
         }
      }

      void update(double nowSeconds, Vec3 pos, boolean local) {
         if (!this.finishedSilent && !this.cancelled) {
            this.volume = (float)Math.clamp(this.bed.levelAt(nowSeconds), 0.0, 1.0);
            double phase = this.bed.phaseOffsetSeconds(nowSeconds, this.durationSeconds);
            this.offset = !(phase < 0.005) && !(phase >= this.durationSeconds - 0.01) ? (float)phase : 0.0F;
            this.updatePosition(pos, local);
         } else {
            this.volume = 0.0F;
         }
      }

      void updatePosition(Vec3 pos, boolean local) {
         if (!this.localOwner && !local) {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
         }
      }

      void finishSilent() {
         this.finishedSilent = true;
         this.volume = 0.0F;
      }

      void cancel() {
         this.cancelled = true;
         this.finishedSilent = true;
         this.volume = 0.0F;
         this.stop();
         Minecraft.getInstance().getSoundManager().stop(this);
      }

      public boolean canStartSilent() {
         return true;
      }

      public void tick() {
         if (!this.finishedSilent && !this.cancelled) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && !mc.isPaused()) {
               double tickSeconds = Math.max(this.controller.clockSeconds(), mc.level.getGameTime() / 20.0);
               this.volume = (float)Math.clamp(this.bed.levelAt(tickSeconds), 0.0, 1.0);
            }
         } else {
            this.volume = 0.0F;
         }
      }
   }

   private record Key(int owner, String move, long start) {
   }

   private record Pending(CloverLuckScore.Cue cue, double tick, double duration, Vec3 pos, boolean follow, boolean loop, boolean meleeHit, boolean freshStart) {
   }

   private static final class Run {
      final Set<ClientLuckSound.Beat> beats = new HashSet<>();
      final List<ClientLuckSound.Pending> pending = new ArrayList<>();
      final List<ClientLuckSound.Voice> voices = new ArrayList<>();
      final AtomicInteger decoded = new AtomicInteger();
      final Set<String> audible = ConcurrentHashMap.newKeySet();
      long last;

      void stop() {
         this.voices.forEach(ClientLuckSound.Voice::cancel);
      }
   }

   private record StoppingVoice(ClientLuckSound.EquipmentVoice voice, double cancelAtSeconds) {
   }

   private static final class Voice extends AbstractTickableSoundInstance {
      final int ownerId;
      final ClientLuckSound.Pending play;
      final double startTick;
      final double duration;
      final ClientLuckSound.Run run;
      final boolean localOwner;
      volatile float offset;
      volatile boolean cancelled;
      double fadeAt = Double.POSITIVE_INFINITY;

      Voice(int ownerId, ClientLuckSound.Pending cue, double startTick, ClientLuckSound.Run run, boolean localOwner) {
         super(CloverSounds.move(cue.cue.sound()), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.ownerId = ownerId;
         this.play = cue;
         this.startTick = startTick;
         this.duration = cue.duration;
         this.run = run;
         this.localOwner = localOwner;
         this.looping = cue.loop;
         this.volume = cue.cue.gain();
         if (localOwner) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
         }
      }

      void fade(double now) {
         this.fadeAt = Math.min(this.fadeAt, now);
      }

      boolean update(double now, Vec3 owner) {
         double elapsed = Math.max(0.0, now - this.startTick);
         if ((this.looping || !(elapsed >= this.duration)) && !(now >= this.fadeAt + 1.4) && !this.cancelled) {
            this.offset = (float)((this.looping ? elapsed % this.duration : elapsed) / 20.0);
            this.volume = this.play.cue.gain() * (float)Math.clamp(1.0 - (now - this.fadeAt) / 1.4, 0.0, 1.0);
            if (!this.localOwner) {
               Vec3 pos = this.play.follow ? owner : this.play.pos;
               this.x = pos.x;
               this.y = pos.y;
               this.z = pos.z;
            }

            return true;
         } else {
            return false;
         }
      }

      void cancel() {
         this.cancelled = true;
         this.stop();
         Minecraft.getInstance().getSoundManager().stop(this);
      }

      public void tick() {
      }
   }
}
