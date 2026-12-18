package com.blockclover.client.qa.scenario;

import com.blockclover.audio.CombatMusicRules;
import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.audio.CloverSceneMusic;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.Combat;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Encounters;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.client.ClientHooks;

public final class RevchiMusicScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String QUEST = "prelude/m7";
   private static final String BOSS = "chain_bandit";
   private static final double MASTER = 0.5;
   private static final Gson JSON = new Gson();
   private double master;
   private double music;
   private double mod;
   private volatile float alGain = Float.NaN;
   private int mark;
   private String oldStory;
   private Difficulty savedDifficulty;
   private CloverSceneMusic cutsceneLoop;
   private int cutsceneStingCount;
   private int cutsceneLoopPlayCount;
   private boolean sawLiveBossForKill;

   @Override
   public String description() {
      return "Revchi boss music: cutscene bed -> fight loop carryover, gain buses, victory / defeat / reset / preview endings";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("live_player", ANY, 0.0F, 40.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      s.action("set_buses", ANY, 0.0F, (mc, a) -> {
         this.master = bus(mc, SoundSource.MASTER);
         this.music = bus(mc, SoundSource.MUSIC);
         this.mod = CloverClientConfig.modMusicVolume();
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.5);
         mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(1.0);
         CloverSceneMusic.option().set(1.0);
      });
      this.engage(s, "victory", true);
      this.stage(s, "combat_gain", mc -> {}, 0.5);
      this.stage(s, "vanilla_music_off", mc -> mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0), 0.5);
      this.stage(s, "mod_music_40", mc -> CloverSceneMusic.option().set(0.4), 0.2);
      s.action("mod_music_back", ANY, 0.0F, (mc, a) -> CloverSceneMusic.option().set(1.0));
      s.check("vanilla_music_held_off", ANY, 0.2F, mc -> CloverCombatMusic.holding() && ClientHooks.selectMusic(mc.getSituationalMusic(), null) == null);
      s.action("mark_before_kill_revchi", ANY, 0.0F, (mc, a) -> {
         this.sawLiveBossForKill = false;
         this.mark = CloverCombatMusic.events().size();
      });
      s.waitFor(
         "kill_revchi",
         ANY,
         0.0F,
         30.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     Mob boss = Encounters.foes(p).stream().filter(e -> "chain_bandit".equals(Combat.kitOf(e))).findFirst().orElse(null);
                     if (boss == null) {
                        return this.sawLiveBossForKill;
                     } else {
                        this.sawLiveBossForKill = true;
                        if (!boss.isAlive()) {
                           return true;
                        } else if (p.tickCount % 20 != 0) {
                           return false;
                        } else {
                           s.log(
                              "kill boss server id "
                                 + boss.getId()
                                 + " health "
                                 + boss.getHealth()
                                 + " client tracks "
                                 + CloverCombatMusic.bossId()
                                 + " page reveal "
                                 + CloverTaskLock.sceneActive(p)
                           );
                           MinecraftServer server = p.level().getServer();
                           server.getCommands()
                              .performPrefixedCommand(
                                 server.createCommandSourceStack(),
                                 "damage " + boss.getStringUUID() + " 1000000 minecraft:generic_kill by " + p.getScoreboardName()
                              );
                           return false;
                        }
                     }
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      this.ending(s, "victory", "victory", 0.3, 2.5);
      this.engage(s, "defeat", false);
      s.action("kill_player", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         MinecraftServer server = p.level().getServer();
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "kill " + p.getScoreboardName());
         return null;
      }));
      this.ending(s, "defeat", "defeat", 0.1, 0.8);
      s.waitFor("respawned_quiet", ANY, 0.0F, 30.0F, mc -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            return CloverCombatMusic.phase() == CloverCombatMusic.Phase.IDLE && CloverCombatMusic.sound("loop") == null;
         }
      });
      this.engage(s, "reset", false);
      s.action("restart_step", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> QuestQa.start(p, "prelude/m7")));
      this.ending(s, "reset", null, 0.0, 0.8);
      s.waitFor("preview_ready", ANY, 0.0F, 10.0F, mc -> !ClientRevchiCutscene.active() && CloverCombatMusic.phase() == CloverCombatMusic.Phase.IDLE);
      s.command("start_revchi_preview", ANY, 0.1F, "execute as @p run clover cutscene revchi");
      s.waitFor(
         "preview_music_active",
         ANY,
         0.0F,
         15.0F,
         mc -> ClientRevchiCutscene.active()
            && ClientRevchiCutscene.preview()
            && (CloverCombatMusic.phase() == CloverCombatMusic.Phase.BED || CloverCombatMusic.phase() == CloverCombatMusic.Phase.FIGHT)
            && (CloverCombatMusic.sound("bed") != null || CloverCombatMusic.sound("loop") != null)
      );
      s.action("skip_revchi_preview", ANY, 0.25F, (mc, a) -> ClientAudit.Script.tapKey(mc, 256));
      s.waitFor(
         "preview_fadeout",
         ANY,
         0.0F,
         15.0F,
         mc -> !ClientRevchiCutscene.active()
            && CloverCombatMusic.phase() == CloverCombatMusic.Phase.IDLE
            && CloverCombatMusic.sound("loop") == null
            && CloverCombatMusic.sound("bed") == null
      );
      s.action(
         "preview_fadeout_result",
         ANY,
         0.0F,
         (mc, a) -> {
            boolean ok = !ClientRevchiCutscene.active()
               && CloverCombatMusic.phase() == CloverCombatMusic.Phase.IDLE
               && CloverCombatMusic.sound("loop") == null
               && CloverCombatMusic.sound("bed") == null;
            HageQa.result(
               a,
               "preview_fadeout",
               ok,
               "active="
                  + ClientRevchiCutscene.active()
                  + " phase="
                  + CloverCombatMusic.phase()
                  + " loop="
                  + CloverCombatMusic.sound("loop")
                  + " bed="
                  + CloverCombatMusic.sound("bed")
            );
         }
      );
      s.action("dump_events", ANY, 0.0F, (mc, a) -> {
         for (CloverCombatMusic.Event e : CloverCombatMusic.events()) {
            a.log("MUSIC_EVENT " + JSON.toJson(e));
         }
      });
      s.action("restore", ANY, 0.0F, (mc, a) -> {
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
         mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(this.music);
         CloverSceneMusic.option().set(this.mod);
         HageQa.onServer(mc, p -> {
            RevchiAmbushCutscene.stopCommand(p);
            RevchiAmbushCutscene.resetAttempt(p);
            if (this.savedDifficulty != null) {
               p.level().getServer().setDifficulty(this.savedDifficulty, true);
            }

            if (this.oldStory != null) {
               QuestQa.load(p, this.oldStory);
            }

            ServerLevel world = p.level().getServer().overworld();
            p.teleportTo(world, 600.5, -60.0, 600.5, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
      });
      s.done(ANY, 0.5F);
   }

   private void engage(ClientAudit.Script s, String round, boolean watchFullCutscene) {
      s.action(round + "_setup", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.setup(p);
         QuestQa.start(p, "prelude/m7");
         QuestQa.step(p, "prelude/m7");
         if (!watchFullCutscene) {
            QuestState state = QuestService.state(p);
            if (state != null) {
               state.flags.put("prelude.m7.ambush_watched", true);
            }
         }

         QuestQa.goTo(p, "lane");
         return null;
      }));
      s.waitFor(round + "_step_s2", ANY, 0.0F, 60.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);

         try {
            return HageQa.onServer(mc, p -> {
               QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
               return step != null && step.id.equals("s2");
            });
         } catch (Exception var2x) {
            throw new IllegalStateException(var2x);
         }
      });
      if (watchFullCutscene) {
         s.waitFor(round + "_cutscene_bed", ANY, 0.0F, 40.0F, mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return ClientRevchiCutscene.active() && ClientRevchiCutscene.seconds(0.0F) < 4.2 && CloverCombatMusic.phase() == CloverCombatMusic.Phase.BED;
         });
         s.action(
            round + "_cutscene_bed_result",
            ANY,
            0.0F,
            (mc, a) -> HageQa.result(
               a,
               "cutscene_bed_starts",
               ClientRevchiCutscene.active() && CloverCombatMusic.phase() == CloverCombatMusic.Phase.BED,
               String.format(Locale.ROOT, "t=%.2f phase=%s", ClientRevchiCutscene.seconds(0.0F), CloverCombatMusic.phase())
            )
         );
         s.waitFor(
            round + "_cutscene_fight",
            ANY,
            0.0F,
            30.0F,
            mc -> {
               RoadQuestScenario.closeChapterCards(mc);
               return ClientRevchiCutscene.active()
                  && ClientRevchiCutscene.seconds(0.0F) >= 6.0
                  && CloverCombatMusic.phase() == CloverCombatMusic.Phase.FIGHT
                  && CloverCombatMusic.sound("loop") != null;
            }
         );
         s.action(
            round + "_cutscene_sting_and_capture",
            ANY,
            0.0F,
            (mc, a) -> {
               List<CloverCombatMusic.Event> ev = CloverCombatMusic.events();
               this.cutsceneLoop = CloverCombatMusic.sound("loop");
               this.cutsceneStingCount = count(ev, "play", "sting");
               this.cutsceneLoopPlayCount = count(ev, "play", "loop");
               CloverCombatMusic.Event sting = last(ev, "play", "sting");
               CloverCombatMusic.Event loop = last(ev, "play", "loop");
               boolean ok = ClientRevchiCutscene.active() && this.cutsceneLoop != null && sting != null && loop != null && loop.tick() - sting.tick() == 5L;
               HageQa.result(
                  a, round + "_sting_then_loop", ok, String.format(Locale.ROOT, "t=%.2f sting %s loop %s", ClientRevchiCutscene.seconds(0.0F), sting, loop)
               );
            }
         );
         this.stage(s, "cutscene_gain", mc -> {}, 0.5);
         s.waitFor(
            round + "_handoff_to_live",
            ANY,
            0.0F,
            45.0F,
            mc -> {
               RoadQuestScenario.closeChapterCards(mc);
               return !ClientRevchiCutscene.active()
                  && CloverCombatMusic.bossId() > 0
                  && CloverCombatMusic.phase() == CloverCombatMusic.Phase.FIGHT
                  && CloverCombatMusic.sound("loop") != null;
            }
         );
         s.action(
            round + "_cutscene_to_fight_carryover",
            ANY,
            0.5F,
            (mc, a) -> {
               List<CloverCombatMusic.Event> ev = CloverCombatMusic.events();
               CloverSceneMusic liveLoop = CloverCombatMusic.sound("loop");
               int liveStingCount = count(ev, "play", "sting");
               int liveLoopPlayCount = count(ev, "play", "loop");
               boolean sameInstance = this.cutsceneLoop != null && liveLoop == this.cutsceneLoop;
               boolean stillActive = sameInstance && mc.getSoundManager().isActive(this.cutsceneLoop);
               boolean noExtraPlays = liveStingCount == this.cutsceneStingCount && liveLoopPlayCount == this.cutsceneLoopPlayCount;
               boolean ok = sameInstance
                  && stillActive
                  && noExtraPlays
                  && CloverCombatMusic.phase() == CloverCombatMusic.Phase.FIGHT
                  && CloverCombatMusic.bossId() > 0;
               HageQa.result(
                  a,
                  "cutscene_to_fight_seamless_carryover",
                  ok,
                  "sameInstance="
                     + sameInstance
                     + " active="
                     + stillActive
                     + " stings="
                     + this.cutsceneStingCount
                     + "->"
                     + liveStingCount
                     + " loops="
                     + this.cutsceneLoopPlayCount
                     + "->"
                     + liveLoopPlayCount
                     + " phase="
                     + CloverCombatMusic.phase()
                     + " bossId="
                     + CloverCombatMusic.bossId()
               );
               this.mark = ev.size();
            }
         );
      } else {
         s.waitFor(
            round + "_engaged",
            ANY,
            0.0F,
            90.0F,
            mc -> {
               RoadQuestScenario.closeChapterCards(mc);
               if (ClientRevchiCutscene.active() && ClientRevchiCutscene.skippable()) {
                  ClientRevchiCutscene.skip();
                  return false;
               } else {
                  return !ClientRevchiCutscene.active()
                     && CloverCombatMusic.bossId() > 0
                     && CloverCombatMusic.phase() == CloverCombatMusic.Phase.FIGHT
                     && CloverCombatMusic.sound("loop") != null;
               }
            }
         );
         s.action(round + "_sting_and_loop", ANY, 1.6F, (mc, a) -> {
            List<CloverCombatMusic.Event> ev = CloverCombatMusic.events();
            this.mark = ev.size();
            CloverCombatMusic.Event sting = last(ev, "play", "sting");
            CloverCombatMusic.Event loop = last(ev, "play", "loop");
            boolean ok = sting != null && loop != null && loop.tick() - sting.tick() == 5L;
            HageQa.result(a, round + "_sting_then_loop", ok, "sting " + sting + " loop " + loop);
         });
      }
   }

   private void ending(ClientAudit.Script s, String round, String tail, double tailAt, double fade) {
      s.waitFor(round + "_ended", ANY, 0.0F, 20.0F, mc -> {
         List<CloverCombatMusic.Event> ev = this.since();
         return last(ev, "faded", "loop") != null && (tail == null || last(ev, "play", tail) != null) && CloverCombatMusic.sound("loop") == null;
      });
      s.action(
         round + "_timing",
         ANY,
         0.3F,
         (mc, a) -> {
            List<CloverCombatMusic.Event> ev = this.since();
            CloverCombatMusic.Event end = ev.stream().filter(e -> e.what().startsWith("end_")).findFirst().orElse(null);
            CloverCombatMusic.Event faded = last(ev, "faded", "loop");
            CloverCombatMusic.Event played = tail == null ? null : last(ev, "play", tail);
            boolean tailOk = tail == null
               ? ev.stream().noneMatch(e -> e.what().equals("play"))
               : played != null && end != null && played.tick() - end.tick() == Math.round(tailAt * 20.0);
            boolean ok = end != null
               && end.what().equals("end_" + (tail == null ? "dismissed" : tail))
               && faded != null
               && Math.abs(faded.tick() - end.tick() - fade * 20.0) <= 2.0
               && tailOk;
            HageQa.result(a, round + "_ending", ok, "end " + end + " faded " + faded + " tail " + played);
            this.mark = CloverCombatMusic.events().size();
         }
      );
   }

   private List<CloverCombatMusic.Event> since() {
      List<CloverCombatMusic.Event> ev = CloverCombatMusic.events();
      return ev.subList(Math.min(this.mark, ev.size()), ev.size());
   }

   private void stage(ClientAudit.Script s, String name, Consumer<Minecraft> change, double expected) {
      s.action(name, ANY, 0.1F, (mc, a) -> change.accept(mc));
      s.action(name + "_probe", ANY, 0.3F, (mc, a) -> {
         this.alGain = Float.NaN;
         ModMusicVolumeScenario.alGain(mc, CloverCombatMusic.sound("loop"), g -> this.alGain = g);
      });
      s.waitFor(name + "_probe_read", ANY, 0.0F, 3.0F, mc -> !Float.isNaN(this.alGain));
      s.action(
         name + "_gain",
         ANY,
         0.0F,
         (mc, a) -> {
            CloverSceneMusic loop = CloverCombatMusic.sound("loop");
            boolean ducked = QuestClientModel.dialogue() != null;
            double want = expected * (ducked ? CombatMusicRules.db(-12.0) : 1.0);
            String detail = String.format(
               "al_gain=%.4f expected=%.4f master=%.2f vanilla_music=%.2f mod_music=%.2f dialogue_duck=%s playing=%s",
               this.alGain,
               want,
               bus(mc, SoundSource.MASTER),
               bus(mc, SoundSource.MUSIC),
               CloverClientConfig.modMusicVolume(),
               ducked,
               loop != null && mc.getSoundManager().isActive(loop)
            );
            a.log("gain " + name + " " + detail);
            HageQa.result(a, name, loop != null && mc.getSoundManager().isActive(loop) && Math.abs(this.alGain - want) < 0.01, detail);
         }
      );
   }

   private void setup(ServerPlayer p) {
      if (this.oldStory == null) {
         this.oldStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
      }

      RevchiAmbushCutscene.stopCommand(p);
      RevchiAmbushCutscene.resetAttempt(p);
      if (!QuestQa.reset(p)) {
         QuestQa.load(p, "{}");
         QuestQa.reset(p);
      }

      p.setGameMode(GameType.SURVIVAL);
      HageQa.pastChurch(p, 5);
      MinecraftServer server = p.level().getServer();
      if (this.savedDifficulty == null) {
         this.savedDifficulty = server.getWorldData().getDifficulty();
      }

      server.setDifficulty(Difficulty.NORMAL, true);
      HageQa.hage(p).getGameRules().set(GameRules.SPAWN_MOBS, false, server);
      CloverRevchiCombat.forget(p);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, 4);
      CloverPlayerGrimoire.bind(p, CloverGrimoires.book("hage_three_leaf"));
      p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("hage_three_leaf")));
      CloverMana.fill(p);
      p.setHealth(p.getMaxHealth());
      p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 12000, 4, false, false));
   }

   private static int count(List<CloverCombatMusic.Event> ev, String what, String cue) {
      int n = 0;

      for (CloverCombatMusic.Event e : ev) {
         if (e.what().equals(what) && e.cue().equals(cue)) {
            n++;
         }
      }

      return n;
   }

   private static CloverCombatMusic.Event last(List<CloverCombatMusic.Event> ev, String what, String cue) {
      for (int i = ev.size() - 1; i >= 0; i--) {
         if (ev.get(i).what().equals(what) && ev.get(i).cue().equals(cue)) {
            return ev.get(i);
         }
      }

      return null;
   }

   private static double bus(Minecraft mc, SoundSource source) {
      return (Double)mc.options.getSoundSourceOptionInstance(source).get();
   }
}
