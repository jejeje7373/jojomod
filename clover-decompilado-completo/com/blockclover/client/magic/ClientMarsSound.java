package com.blockclover.client.magic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMarsScore;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientMarsSound {
   private static final Map<String, List<CloverMarsScore.Cue>> TREE_CUES = Map.of(
      "set_the_edge",
      List.of(new CloverMarsScore.Cue("mars/mars_tree_edge_tick", 0.8F, 0.0)),
      "chisel_edge",
      List.of(new CloverMarsScore.Cue("mars/mars_tree_edge_tick", 0.9F, 0.0), new CloverMarsScore.Cue("mars/mars_tree_chisel_tick", 0.7F, 0.0)),
      "sheltering_shoulder",
      List.of(new CloverMarsScore.Cue("mars/mars_tree_shelter_chip", 0.8F, 0.0)),
      "crystal_debt",
      List.of(new CloverMarsScore.Cue("mars/mars_tree_debt_glint", 0.9F, 0.0)),
      "crystal_debt_mana",
      List.of(new CloverMarsScore.Cue("mars/mars_tree_debt_glint", 0.9F, 0.0)),
      "spiked_plates",
      List.of(new CloverMarsScore.Cue("mars/mars_harpe_bite", 0.68391F, 0.0))
   );
   private static final Map<String, Double> TREE_CLIP_TICKS = Map.of(
      "mars/mars_tree_edge_tick", 4.0, "mars/mars_tree_chisel_tick", 6.0, "mars/mars_tree_shelter_chip", 19.0, "mars/mars_tree_debt_glint", 25.0
   );
   private static final Map<ClientMarsSound.Key, ClientMarsSound.Run> RUNS = new HashMap<>();
   private static final Set<ClientMarsSound.TreeCueKey> SEEN_TREE_CUES = new HashSet<>();
   private static final List<ClientMarsSound.Voice> TREE_VOICES = new ArrayList<>();
   private static final Set<String> TREE_AUDIBLE = ConcurrentHashMap.newKeySet();
   @Nullable
   private static ClientLevel level;

   private ClientMarsSound() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> frame());
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset(null));
      NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, e -> {
         if (e.getSound() instanceof ClientMarsSound.Voice voice) {
            if (!voice.cancelled) {
               if (voice.run != null) {
                  voice.run.decoded.incrementAndGet();
                  voice.run.audible.add(voice.play.cue.sound());
               } else {
                  TREE_AUDIBLE.add(voice.play.cue.sound());
               }
            }

            CloverCastSound.seek(e, voice.cancelled, voice.offset);
         }
      });
   }

   public static void accept(CloverMarsEventPayload e) {
      CloverMarsScore bank = CloverMarsScore.BANK;
      Map<String, List<CloverMarsScore.Cue>> score = bank.scores().get(e.move());
      if (score != null) {
         ClientLevel world = Minecraft.getInstance().level;
         if (level != world) {
            reset(world);
         }

         if (world != null) {
            ClientMarsSound.Key key = new ClientMarsSound.Key(e.casterId(), e.move(), e.start());
            ClientMarsSound.Run run = RUNS.computeIfAbsent(key, k -> new ClientMarsSound.Run());
            String cancel = e.event();

            int step = switch (cancel) {
               case "release" -> e.move().equals("mars_harpe") ? e.step() : -1;
               case "order", "swing", "hit", "miss", "ground", "plant" -> e.step();
               default -> -1;
            };
            if (run.beats.add(new ClientMarsSound.Beat(e.event(), step, e.tick()))) {
               run.last = world.getGameTime();
               if (e.event().equals("order") && e.move().equals("mars_talos_puppet_cluster") && e.step() >= 0 && e.step() < 5) {
                  run.landing[e.step()] = e.pos();
               }

               boolean cancel = e.event().equals("cancel") || e.event().equals("interrupt");
               if (cancel || e.event().equals("off")) {
                  run.pending.clear();

                  for (ClientMarsSound.Voice voice : run.voices) {
                     if (cancel || voice.play.loop) {
                        voice.fade(run.last);
                     }
                  }
               }

               boolean follow = e.event().equals("cast") || e.event().equals("absorb");

               for (CloverMarsScore.Cue cue : score.getOrDefault(e.event() + "/" + step, List.of())) {
                  double when = e.tick() + cue.offset();
                  if (when + bank.clips().get(cue.sound()).ticks() > run.last) {
                     run.pending.add(new ClientMarsSound.Pending(cue, when, run.position(e, cue), follow, false));
                  }
               }

               String held = bank.held().get(e.move());
               if (held != null && e.event().equals("release")) {
                  run.pending.add(new ClientMarsSound.Pending(new CloverMarsScore.Cue(held, 0.65F, 0.0), (double)e.tick(), e.pos(), true, true));
               }
            }
         }
      }
   }

   private static void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (level != mc.level) {
         reset(mc.level);
      }

      if (level != null && !mc.isPaused()) {
         double now = (float)level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         RUNS.entrySet().removeIf(entry -> {
            ClientMarsSound.Run run = entry.getValue();
            Entity owner = level.getEntity(entry.getKey().owner());
            if (owner != null && owner.isAlive()) {
               Vec3 pos = owner.getEyePosition();
               run.voices.removeIf(voice -> {
                  if (voice.update(now, pos)) {
                     return false;
                  } else {
                     voice.cancel();
                     return true;
                  }
               });
               boolean localOwner = CloverLocalAudio.isLocalPlayer(owner);
               run.pending.removeIf(p -> {
                  if (now < p.tick) {
                     return false;
                  } else {
                     ClientMarsSound.Voice voice = new ClientMarsSound.Voice(p, run, localOwner, owner.getId());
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
         updateTreeCues(mc, now);
      }
   }

   private static void updateTreeCues(Minecraft mc, double now) {
      if (level != null) {
         TREE_VOICES.removeIf(voicex -> {
            if (voicex.update(now, voicex.play.pos)) {
               return false;
            } else {
               voicex.cancel();
               return true;
            }
         });
         long tick = level.getGameTime();
         SEEN_TREE_CUES.removeIf(k -> tick - k.from() > 120L);

         for (AbstractClientPlayer player : level.players()) {
            List<SkillCueState> cues = ClientSkills.cues(player.getId());
            if (!cues.isEmpty()) {
               boolean localOwner = CloverLocalAudio.isLocalPlayer(player);

               for (SkillCueState cue : cues) {
                  if (cue.activeAt(tick)) {
                     List<CloverMarsScore.Cue> tracks = TREE_CUES.get(cue.kind());
                     if (tracks != null && !"1".equals(cue.text("silent", "")) && (!cue.own() || localOwner)) {
                        ClientMarsSound.TreeCueKey key = new ClientMarsSound.TreeCueKey(player.getId(), cue.kind(), cue.id(), cue.from(), cue.text("at", ""));
                        if (SEEN_TREE_CUES.add(key)) {
                           for (CloverMarsScore.Cue sound : tracks) {
                              SoundEvent soundEv = CloverSounds.move(sound.sound());
                              Identifier eventId = soundEv == null ? null : soundEv.location();
                              if (eventId != null && mc.getSoundManager().getSoundEvent(eventId) != null) {
                                 ClientMarsSound.Pending p = new ClientMarsSound.Pending(sound, cue.from() + sound.offset(), cue.pos(), false, false);
                                 ClientMarsSound.Voice voice = new ClientMarsSound.Voice(p, null, localOwner, player.getId());
                                 if (voice.update(now, cue.pos())) {
                                    TREE_VOICES.add(voice);
                                    mc.getSoundManager().play(voice);
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public static int decoded(int caster, String move, long start) {
      ClientMarsSound.Run run = RUNS.get(new ClientMarsSound.Key(caster, move, start));
      return run == null ? 0 : run.decoded.get();
   }

   public static boolean looping(int caster, String move, long start) {
      ClientMarsSound.Run run = RUNS.get(new ClientMarsSound.Key(caster, move, start));
      return run != null && run.voices.stream().anyMatch(v -> v.play.loop && !Double.isFinite(v.fadeAt));
   }

   public static boolean decoded(int caster, String move, long start, String sound) {
      ClientMarsSound.Run run = RUNS.get(new ClientMarsSound.Key(caster, move, start));
      return run != null && run.audible.contains(sound);
   }

   public static boolean decodedTree(String sound) {
      return TREE_AUDIBLE.contains(sound);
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
      TREE_VOICES.removeIf(voice -> {
         if (voice.owner != owner) {
            return false;
         } else {
            voice.cancel();
            return true;
         }
      });
   }

   private static void reset(@Nullable ClientLevel next) {
      RUNS.values().forEach(ClientMarsSound.Run::stop);
      RUNS.clear();
      TREE_VOICES.forEach(ClientMarsSound.Voice::cancel);
      TREE_VOICES.clear();
      SEEN_TREE_CUES.clear();
      TREE_AUDIBLE.clear();
      level = next;
   }

   private record Beat(String event, int step, long tick) {
   }

   private record Key(int owner, String move, long start) {
   }

   private record Pending(CloverMarsScore.Cue cue, double tick, Vec3 pos, boolean follow, boolean loop) {
   }

   private static final class Run {
      final Set<ClientMarsSound.Beat> beats = new HashSet<>();
      final List<ClientMarsSound.Pending> pending = new ArrayList<>();
      final List<ClientMarsSound.Voice> voices = new ArrayList<>();
      final AtomicInteger decoded = new AtomicInteger();
      final Set<String> audible = ConcurrentHashMap.newKeySet();
      final Vec3[] landing = new Vec3[5];
      long last;

      Vec3 position(CloverMarsEventPayload e, CloverMarsScore.Cue cue) {
         if (!e.move().equals("mars_talos_puppet_cluster")) {
            return e.pos();
         } else if (e.event().equals("release")) {
            return e.origin().lerp(e.pos(), Math.clamp(cue.offset() / 40.0, 0.0, 1.0));
         } else {
            if (e.event().equals("off")) {
               Vec3 sum = Vec3.ZERO;
               int count = 0;

               for (Vec3 at : this.landing) {
                  if (at != null) {
                     sum = sum.add(at);
                     count++;
                  }
               }

               if (count > 0) {
                  return sum.scale(1.0 / count);
               }
            }

            return e.pos();
         }
      }

      void stop() {
         this.voices.forEach(ClientMarsSound.Voice::cancel);
      }
   }

   private record TreeCueKey(int caster, String kind, int subject, long from, String tag) {
   }

   private static final class Voice extends AbstractTickableSoundInstance {
      final ClientMarsSound.Pending play;
      final double duration;
      final ClientMarsSound.Run run;
      final boolean localOwner;
      volatile float offset;
      volatile boolean cancelled;
      double fadeAt = Double.POSITIVE_INFINITY;
      final int owner;

      Voice(ClientMarsSound.Pending cue, @Nullable ClientMarsSound.Run run, boolean localOwner, int owner) {
         super(CloverSounds.move(cue.cue.sound()), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
         this.play = cue;
         this.owner = owner;
         CloverMarsScore.Clip clip = CloverMarsScore.BANK.clips().get(cue.cue.sound());
         this.duration = clip != null ? clip.ticks() : ClientMarsSound.TREE_CLIP_TICKS.getOrDefault(cue.cue.sound(), 40.0);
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
         double elapsed = Math.max(0.0, now - this.play.tick);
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
