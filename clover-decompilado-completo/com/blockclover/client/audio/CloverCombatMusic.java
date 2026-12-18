package com.blockclover.client.audio;

import com.blockclover.BlockClover;
import com.blockclover.audio.CombatMusicRules;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.cutscene.RevchiCutsceneData;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class CloverCombatMusic {
   private static final String BOSS = "chain_bandit";
   private static final String SET = "revchi";
   private static final double LEAVE = 64.0;
   private static final int SEARCH_TICKS = 10;
   private static final int GONE_TICKS = 5;
   private static final int CUTSCENE_HANDOFF_GRACE_TICKS = 60;
   @Nullable
   private static CombatMusicRules.Config config;
   private static CombatMusicRules.MusicSet set;
   private static CombatMusicRules.Duck duck;
   private static CloverCombatMusic.Phase phase = CloverCombatMusic.Phase.IDLE;
   @Nullable
   private static Mob boss;
   private static int musicBoss = -1;
   private static long now;
   private static long graceEnd;
   private static long goneSince = -1L;
   private static long cutsceneGraceUntil = -1L;
   private static boolean inCutscene;
   private static boolean cutscenePreview;
   private static final List<CloverCombatMusic.Voice> VOICES = new ArrayList<>();
   private static final CloverCombatMusic.Ramp DUCK = new CloverCombatMusic.Ramp(1.0);
   private static final CloverCombatMusic.Ramp SCENE = new CloverCombatMusic.Ramp(1.0);
   private static final List<CloverCombatMusic.Event> EVENTS = new ArrayList<>();

   private CloverCombatMusic() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> tick());
      NeoForge.EVENT_BUS.addListener(SelectMusicEvent.class, e -> {
         if (holding()) {
            e.overrideMusic(null);
         }
      });
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset());
   }

   public static CloverCombatMusic.Phase phase() {
      return phase;
   }

   public static boolean holding() {
      return phase != CloverCombatMusic.Phase.IDLE && phase != CloverCombatMusic.Phase.OVER || !VOICES.isEmpty();
   }

   public static List<CloverCombatMusic.Event> events() {
      return List.copyOf(EVENTS);
   }

   public static int bossId() {
      return boss == null ? -1 : boss.getId();
   }

   public static void conceal(int entityId) {
      if (entityId == musicBoss) {
         reset();
      }
   }

   @Nullable
   public static CloverSceneMusic sound(String cue) {
      for (CloverCombatMusic.Voice v : VOICES) {
         if (v.name.equals(cue) && v.started) {
            return v.sound;
         }
      }

      return null;
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isPaused()) {
         if (mc.player != null && mc.level != null) {
            if (config == null) {
               config = CombatMusicRules.load();
               set = config.sets().get("revchi");
               duck = config.duck();
            }

            now++;
            boolean cutsceneActive = ClientRevchiCutscene.active();
            if (cutsceneActive) {
               set = config.sets().get("revchi");
            }

            RevchiCutsceneData cutsceneData = cutsceneActive ? RevchiCutsceneData.get() : null;
            double cutsceneSec = cutsceneActive ? ClientRevchiCutscene.seconds(0.0F) : 0.0;
            if (boss != null && ClientFightGroups.hasGhost(boss.getId())) {
               reset();
            }

            if (boss != null && (boss.isRemoved() || boss.level() != mc.level)) {
               boss = null;
            }

            boolean eagerSearch = now <= cutsceneGraceUntil || cutsceneActive && cutsceneSec >= cutsceneData.handoffSeconds() - 0.5;
            if (boss == null && (eagerSearch || now % 10L == 0L)) {
               boss = (Mob)mc.level
                  .getEntitiesOfClass(
                     Mob.class, mc.player.getBoundingBox().inflate(96.0), m -> (m instanceof CloverPerson || m instanceof CloverBeast) && musicOf(m) != null
                  )
                  .stream()
                  .findFirst()
                  .orElse(null);
               if (boss != null) {
                  set = musicOf(boss);
                  musicBoss = boss.getId();
               }
            }

            boolean down = mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen;
            if (boss != null) {
               goneSince = -1L;
            } else if (goneSince < 0L) {
               goneSince = now;
            }

            FighterPhase fighterPhase = boss != null && !isRevchi(boss) ? FighterPhase.of(boss) : null;
            boolean stoodDown = boss != null && !isRevchi(boss) && fighterPhase == null;
            boolean present = boss != null && !stoodDown && !boss.isDeadOrDying() && mc.player.distanceTo(boss) <= 64.0;
            FighterStance stance = boss == null ? null : (FighterStance)boss.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
            boolean engaged = present && (stance != null && stance.engaged() || boss.hurtTime > 0);
            if (cutsceneActive) {
               inCutscene = true;
               cutscenePreview = ClientRevchiCutscene.preview();
               cutsceneGraceUntil = -1L;
               RevchiCutsceneData.MusicCues cues = cutsceneData.music();
               if (!down) {
                  if (cutsceneSec >= cues.fightAt()) {
                     if (phase != CloverCombatMusic.Phase.FIGHT || !hasActiveVoice("loop")) {
                        engage(mc);
                     }
                  } else if (cutsceneSec >= cues.bedAt() && (phase == CloverCombatMusic.Phase.IDLE || phase == CloverCombatMusic.Phase.OVER)) {
                     startBed(mc);
                  }
               } else if (phase == CloverCombatMusic.Phase.BED) {
                  fadeOut("bed", set.bed().fadeOut());
                  phase = CloverCombatMusic.Phase.IDLE;
               } else if (phase == CloverCombatMusic.Phase.FIGHT || phase == CloverCombatMusic.Phase.GRACE) {
                  end(set.defeat(), "defeat");
               }
            } else {
               if (inCutscene) {
                  inCutscene = false;
                  if (!cutscenePreview && RevchiCutsceneData.get().music().carryIntoLiveFight()) {
                     cutsceneGraceUntil = now + 60L;
                  } else {
                     if (phase == CloverCombatMusic.Phase.BED) {
                        fadeOut("bed", set.bed().fadeOut());
                        phase = CloverCombatMusic.Phase.IDLE;
                     } else if (phase == CloverCombatMusic.Phase.FIGHT || phase == CloverCombatMusic.Phase.GRACE) {
                        end(null, "dismissed");
                        if (boss == null) {
                           phase = CloverCombatMusic.Phase.IDLE;
                        }
                     }

                     cutsceneGraceUntil = -1L;
                  }

                  cutscenePreview = false;
               }

               boolean handoffGrace = now <= cutsceneGraceUntil;
               if (boss != null && engaged) {
                  cutsceneGraceUntil = -1L;
               }

               switch (phase) {
                  case IDLE:
                     if (present && !down) {
                        if (engaged) {
                           engage(mc);
                        } else if (set.bed() != null) {
                           startBed(mc);
                        }
                     }
                     break;
                  case BED:
                     if ((present || handoffGrace) && !down) {
                        if (engaged) {
                           engage(mc);
                        }
                     } else {
                        if (set.bed() != null) {
                           fadeOut("bed", set.bed().fadeOut());
                        }

                        phase = CloverCombatMusic.Phase.IDLE;
                     }
                     break;
                  case FIGHT:
                  case GRACE:
                     if (down) {
                        end(set.defeat(), "defeat");
                     } else if (boss != null && boss.isDeadOrDying()) {
                        end(set.victory(), "victory");
                     } else if (boss == null) {
                        if (!handoffGrace && now - goneSince >= 5L) {
                           end(null, "dismissed");
                        }
                     } else if (!present) {
                        if (!handoffGrace) {
                           end(null, stoodDown ? "stood_down" : "left");
                        }
                     } else if (engaged) {
                        phase = CloverCombatMusic.Phase.FIGHT;
                     } else if (!handoffGrace) {
                        if (phase == CloverCombatMusic.Phase.FIGHT) {
                           phase = CloverCombatMusic.Phase.GRACE;
                           graceEnd = now + ticks(set.disengage().grace());
                        } else if (now >= graceEnd) {
                           end(null, "lost");
                        }
                     }
                     break;
                  case OVER:
                     if (boss == null || stoodDown) {
                        phase = CloverCombatMusic.Phase.IDLE;
                     } else if (engaged && !down) {
                        engage(mc);
                     }
               }

               if (stoodDown && phase == CloverCombatMusic.Phase.IDLE) {
                  boss = null;
               }
            }

            DUCK.to(
               QuestClientModel.dialogue() != null ? CombatMusicRules.db(duck.dialogueDb()) : 1.0,
               QuestClientModel.dialogue() != null ? duck.attack() : duck.release(),
               now
            );
            boolean scene = ClientCeremony.active() || ClientKikka.active() || ClientOverlookCutscene.active();
            SCENE.to(scene ? 0.0 : 1.0, scene ? duck.sceneFadeOut() : duck.sceneResume(), now);
            int reached = fighterPhase == null ? 0 : fighterPhase.index();

            for (CloverCombatMusic.Voice v : VOICES) {
               if (v.held) {
                  double target = v.layerIndex >= 0 ? set.layerGain(v.layerIndex, reached) : set.layerGain(reached);
                  v.level.to(target, target > v.level.to ? v.cue.fadeIn() : v.cue.fadeOut(), now);
               }
            }

            double shared = DUCK.at(now) * SCENE.at(now);
            SoundManager sounds = mc.getSoundManager();
            VOICES.removeIf(vx -> {
               if (!vx.started && vx.level.to == 0.0 && !vx.held) {
                  return true;
               } else {
                  if (!vx.started && now >= vx.startAt) {
                     vx.started = true;
                     vx.sound.gain(vx.level.at(now) * vx.cue.gain() * shared);
                     sounds.play(vx.sound);
                     log("play", vx.name, vx.cue.gain());
                  }

                  if (!vx.started) {
                     return false;
                  } else {
                     double level = vx.level.at(now);
                     vx.sound.gain(level * vx.cue.gain() * shared);
                     boolean faded = vx.level.to == 0.0 && level == 0.0 && !vx.held;
                     boolean finished = !vx.looping && now - vx.startAt > 4L && !sounds.isActive(vx.sound);
                     if (!faded && !finished) {
                        return false;
                     } else {
                        sounds.stop(vx.sound);
                        log(faded ? "faded" : "ended", vx.name, 0.0);
                        return true;
                     }
                  }
               }
            });
         } else {
            if (phase != CloverCombatMusic.Phase.IDLE || !VOICES.isEmpty() || inCutscene || cutsceneGraceUntil >= 0L) {
               reset();
            }
         }
      }
   }

   private static void startBed(Minecraft mc) {
      if (set.bed() != null) {
         mc.getMusicManager().stopPlaying();
         voice("bed", set.bed(), true, 0L).level.to(1.0, set.bed().fadeIn(), now);
         phase = CloverCombatMusic.Phase.BED;
      }
   }

   private static void engage(Minecraft mc) {
      mc.getMusicManager().stopPlaying();
      if (set.bed() != null) {
         fadeOut("bed", set.bed().fadeOut());
      }

      if (set.sting() != null) {
         voice("sting", set.sting(), false, 0L).level.set(1.0);
      }

      long delay = ticks(set.loop().loopDelay());
      voice("loop", set.loop(), true, delay).level.to(1.0, set.loop().fadeIn(), now + delay);
      if (set.layer() != null) {
         voice("layer", set.layer(), true, delay).held = true;
      }

      if (set.layers() != null) {
         int i = 0;

         while (i < set.layers().size()) {
            CloverCombatMusic.Voice v = voice("layer:" + i, set.layers().get(i).asCue(), true, delay);
            v.held = true;
            v.layerIndex = i++;
         }
      }

      phase = CloverCombatMusic.Phase.FIGHT;
   }

   private static boolean isRevchi(@Nullable Mob mob) {
      return mob instanceof CloverPerson p && "chain_bandit".equals(p.npcId());
   }

   @Nullable
   private static CombatMusicRules.MusicSet musicOf(Mob mob) {
      if (ClientFightGroups.visibility(mob) != ClientFightGroups.Visibility.FULL) {
         return null;
      } else if (isRevchi(mob)) {
         return config.sets().get("revchi");
      } else {
         FighterPhase fighting = FighterPhase.of(mob);
         CombatTable.Kit kit = fighting == null ? null : CombatTable.get().kit(fighting.kit());
         return kit != null && kit.json().has("music") ? config.sets().get(kit.json().get("music").getAsString()) : null;
      }
   }

   private static void end(@Nullable CombatMusicRules.Cue tail, String why) {
      double fade = tail != null ? tail.fadeOut() : (why.equals("dismissed") ? set.defeat().fadeOut() : set.disengage().fadeOut());
      log("end_" + why, "loop", 0.0);
      fadeOut("loop", fade);
      fadeOut("sting", fade);

      for (CloverCombatMusic.Voice v : VOICES) {
         v.held = false;
         if (v.name.equals("layer") || v.name.startsWith("layer:")) {
            v.level.to(0.0, fade, now);
         }
      }

      if (tail != null) {
         voice(tail == set.victory() ? "victory" : "defeat", tail, false, ticks(tail.tailAt())).level.set(1.0);
      }

      phase = CloverCombatMusic.Phase.OVER;
   }

   private static boolean hasActiveVoice(String name) {
      for (CloverCombatMusic.Voice v : VOICES) {
         if (v.name.equals(name) && v.level.to > 0.0) {
            return true;
         }
      }

      return false;
   }

   private static void fadeOut(String name, double seconds) {
      for (CloverCombatMusic.Voice v : VOICES) {
         if (v.name.equals(name)) {
            v.level.to(0.0, seconds, now);
         }
      }
   }

   private static CloverCombatMusic.Voice voice(String name, CombatMusicRules.Cue cue, boolean loop, long delay) {
      CloverCombatMusic.Voice v = new CloverCombatMusic.Voice(name, cue, loop, now + delay);
      VOICES.add(v);
      return v;
   }

   private static long ticks(double seconds) {
      return Math.round(seconds * 20.0);
   }

   private static void log(String what, String cue, double gain) {
      long millis = System.currentTimeMillis();
      EVENTS.add(new CloverCombatMusic.Event(now, millis, what, cue, gain));
      if (EVENTS.size() > 200) {
         EVENTS.removeFirst();
      }

      BlockClover.LOGGER.info("Combat music: {} {} (tick {}, gain {}, phase {})", new Object[]{what, cue, now, String.format("%.3f", gain), phase});
   }

   private static void reset() {
      SoundManager sounds = Minecraft.getInstance().getSoundManager();
      VOICES.forEach(v -> sounds.stop(v.sound));
      VOICES.clear();
      phase = CloverCombatMusic.Phase.IDLE;
      boss = null;
      musicBoss = -1;
      inCutscene = false;
      cutscenePreview = false;
      cutsceneGraceUntil = -1L;
      goneSince = -1L;
   }

   public record Event(long tick, long millis, String what, String cue, double gain) {
   }

   public static enum Phase {
      IDLE,
      BED,
      FIGHT,
      GRACE,
      OVER;
   }

   private static final class Ramp {
      double from;
      double to;
      long start;
      double seconds;

      Ramp(double value) {
         this.from = this.to = value;
      }

      void set(double value) {
         this.from = this.to = value;
         this.seconds = 0.0;
      }

      void to(double target, double over, long at) {
         if (target != this.to) {
            this.from = this.at(Math.min(at, CloverCombatMusic.now));
            this.to = target;
            this.start = at;
            this.seconds = over;
         }
      }

      double at(long tick) {
         return CombatMusicRules.ramp(this.from, this.to, (tick - this.start) / 20.0, this.seconds);
      }
   }

   private static final class Voice {
      final String name;
      final CombatMusicRules.Cue cue;
      final boolean looping;
      final long startAt;
      final CloverSceneMusic sound;
      final CloverCombatMusic.Ramp level = new CloverCombatMusic.Ramp(0.0);
      boolean started;
      boolean held;
      int layerIndex = -1;

      Voice(String name, CombatMusicRules.Cue cue, boolean looping, long startAt) {
         this.name = name;
         this.cue = cue;
         this.looping = looping;
         this.startAt = startAt;
         this.sound = new CloverSceneMusic(SoundEvent.createVariableRangeEvent(Identifier.parse(cue.sound())), 0.0, looping);
      }
   }
}
