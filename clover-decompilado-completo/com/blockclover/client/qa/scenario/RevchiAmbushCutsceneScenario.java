package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.cutscene.RevchiCutsceneData;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.site.Encounters;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class RevchiAmbushCutsceneScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String M7 = "prelude/m7";
   private final Set<String> seenShots = new HashSet<>();
   private final Set<String> seenCaptions = new HashSet<>();
   private CameraType savedCamera;
   private String savedQuests;
   private Difficulty savedDifficulty = Difficulty.NORMAL;

   @Override
   public String description() {
      return "Verify Episode 1 Revchi cutscene overhaul, real chains, first-viewing no-skip, seamless handoff, and death replay";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.command("daytime_lane", ANY, 0.05F, "execute in blockclover:hage run time set 4000");
      s.action("stage_m7_lane_arrival", ANY, 0.05F, (mc, log) -> {
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedDifficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            PagePresentation.clear(p);
            ServerLevel hage = HageQa.hage(p);
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, hage.getServer());
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.removeData(CloverAttachments.PAGE_BOOKMARKS);
            p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
            QuestQa.reset(p);
            CloverStats.setLevel(p, 5);

            for (int n : List.of(6, 1, 2, 3, 4, 5)) {
               QuestQa.complete(p, "prelude/m" + n);
            }

            QuestQa.start(p, "prelude/m7");
            QuestQa.step(p, "prelude/m7");
            boolean moved = QuestQa.goTo(p, "lane");
            log.log("Staged m7 at lane moved=" + moved + " pos=" + p.position());
            return null;
         });
      });
      s.waitFor("cutscene_starts_automatically_in_lane", ANY, 0.05F, 20.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (!ClientRevchiCutscene.active()) {
            return false;
         } else {
            this.recordSample(mc);
            return ClientRevchiCutscene.currentFrame() != null;
         }
      });
      s.action(
         "verify_beats12_cast_and_unskippable",
         ANY,
         0.05F,
         (mc, log) -> {
            boolean skippable = ClientRevchiCutscene.skippable();
            HageQa.onServer(
               mc,
               p -> {
                  FakePlayer other = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "OtherCutsceneViewer"));
                  List<CloverPerson> actors = p.level()
                     .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(32.0), a -> a.npcId().startsWith("cutscene_") && a.broadcastToPlayer(p));
                  List<String> ids = actors.stream().map(CloverPerson::npcId).sorted().toList();
                  boolean privateToOwner = actors.stream().noneMatch(a -> a.broadcastToPlayer(other));
                  boolean bossHeld = Encounters.foes(p).isEmpty();
                  boolean serverActive = RevchiAmbushCutscene.active(p);
                  HageQa.result(
                     log,
                     "beats12_no_asta_and_unskippable",
                     serverActive && privateToOwner && bossHeld && !skippable && ids.equals(List.of("cutscene_revchi", "cutscene_yuno")),
                     "serverActive=" + serverActive + " private=" + privateToOwner + " bossHeld=" + bossHeld + " skippable=" + skippable + " cast=" + ids
                  );
                  return null;
               }
            );
         }
      );
      s.waitFor("beat1_ambush", ANY, 0.05F, 15.0F, mc -> {
         this.recordSample(mc);
         return ClientRevchiCutscene.active() && ClientRevchiCutscene.seconds(0.0F) >= 1.9;
      });
      s.action("verify_beat1_framing", ANY, 0.02F, (mc, log) -> this.assertActorsFramed(mc, log, "beat1_ambush", List.of("cutscene_revchi", "cutscene_yuno")));
      s.capture("revchi_beat1_ambush", ANY, 0.05F);
      s.action("try_escape_on_first_viewing", ANY, 0.25F, (mc, log) -> ClientAudit.Script.tapKey(mc, 256));
      s.action(
         "verify_first_viewing_skip_blocked",
         ANY,
         0.1F,
         (mc, log) -> {
            boolean stillActive = ClientRevchiCutscene.active() && mc.gui.screen() == null;
            boolean serverActive = serverBool(mc, RevchiAmbushCutscene::active);
            HageQa.result(
               log,
               "first_viewing_escape_blocked",
               stillActive && serverActive,
               "clientActive=" + ClientRevchiCutscene.active() + " serverActive=" + serverActive + " screenNull=" + (mc.gui.screen() == null)
            );
         }
      );
      s.waitFor("beat2_chains", ANY, 0.05F, 15.0F, mc -> {
         this.recordSample(mc);
         return ClientRevchiCutscene.active() && ClientRevchiCutscene.seconds(0.0F) >= 6.0;
      });
      s.action(
         "verify_real_chain_binding_on_yuno",
         ANY,
         0.02F,
         (mc, log) -> {
            this.assertActorsFramed(mc, log, "beat2_chains", List.of("cutscene_revchi", "cutscene_yuno"));
            HageQa.onServer(
               mc,
               p -> {
                  CloverPerson yuno = (CloverPerson)p.level()
                     .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(32.0), a -> "cutscene_yuno".equals(a.npcId()) && a.broadcastToPlayer(p))
                     .stream()
                     .findFirst()
                     .orElse(null);
                  boolean bound = yuno != null && CloverRevchiStatus.of(yuno).bound(p.level().getGameTime());
                  boolean noAstaYet = p.level()
                     .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(32.0), a -> "cutscene_asta".equals(a.npcId()) && a.broadcastToPlayer(p))
                     .isEmpty();
                  HageQa.result(log, "beat2_real_chains_bound_no_asta", bound && noAstaYet, "yunoBound=" + bound + " noAstaYet=" + noAstaYet);
                  return null;
               }
            );
         }
      );
      s.capture("revchi_beat2_chains", ANY, 0.05F);
      s.waitFor("beat3_viper", ANY, 0.05F, 15.0F, mc -> {
         this.recordSample(mc);
         return ClientRevchiCutscene.active() && ClientRevchiCutscene.seconds(0.0F) >= 10.4;
      });
      s.action(
         "verify_asta_entered_in_beat3",
         ANY,
         0.02F,
         (mc, log) -> {
            this.assertActorsFramed(mc, log, "beat3_viper", List.of("cutscene_revchi", "cutscene_yuno", "cutscene_asta"));
            HageQa.onServer(
               mc,
               p -> {
                  boolean astaPresent = !p.level()
                     .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(32.0), a -> "cutscene_asta".equals(a.npcId()) && a.broadcastToPlayer(p))
                     .isEmpty();
                  HageQa.result(log, "beat3_asta_entered", astaPresent, "astaPresent=" + astaPresent);
                  return null;
               }
            );
         }
      );
      s.capture("revchi_beat3_viper", ANY, 0.05F);
      this.drawShot(s, "revchi_draw_reach", 15.6, "reach");
      this.drawShot(s, "revchi_draw_pull", 16.8, "pull");
      this.drawShot(s, "revchi_draw_throw", 17.6, "throw");
      this.drawShot(s, "revchi_draw_in_hand", 18.2, "held");
      this.drawShot(s, "revchi_draw_cleave", 19.8, "cleave");
      s.waitFor("beat5_shatter", ANY, 0.05F, 15.0F, mc -> {
         this.recordSample(mc);
         return ClientRevchiCutscene.active() && ClientRevchiCutscene.seconds(0.0F) >= 20.1;
      });
      s.action(
         "verify_beat5_framing",
         ANY,
         0.02F,
         (mc, log) -> this.assertActorsFramed(mc, log, "beat5_shatter", List.of("cutscene_revchi", "cutscene_yuno", "cutscene_asta"))
      );
      s.capture("revchi_beat5_shatter", ANY, 0.05F);
      s.waitFor(
         "cutscene_finishes_and_spawns_live_revchi",
         ANY,
         0.1F,
         25.0F,
         mc -> {
            if (ClientRevchiCutscene.active()) {
               this.recordSample(mc);
               return false;
            } else {
               return serverBool(
                  mc,
                  p -> !RevchiAmbushCutscene.active(p)
                     && Encounters.foes(p).stream().anyMatch(m -> m instanceof CloverPerson cp && "chain_bandit".equals(cp.npcId()))
               );
            }
         }
      );
      s.capture("revchi_live_handoff", ANY, 0.05F);
      s.action(
         "verify_shots_captions_and_cleanup",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               List<CloverPerson> leftovers = p.level()
                  .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(32.0), a -> a.npcId().startsWith("cutscene_"));
               boolean shotsOk = this.seenShots.containsAll(List.of("ambush_reveal", "chain_binding", "pitless_viper", "five_leaf_rise", "chain_shatter"));
               boolean captionsHyphenFree = !this.seenCaptions.isEmpty()
                  && this.seenCaptions.stream().noneMatch(t -> t.contains("-") || t.contains("–") || t.contains("—"));
               HageQa.result(
                  log,
                  "cutscene_beats_captions_and_cleanup",
                  shotsOk && captionsHyphenFree && leftovers.isEmpty(),
                  "shots=" + this.seenShots + " captions=" + this.seenCaptions.size() + " hyphenFree=" + captionsHyphenFree + " leftovers=" + leftovers.size()
               );
               return null;
            }
         )
      );
      s.action("die_during_revchi_fight", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.kill(p.level());
         return null;
      }));
      s.waitFor("respawn_after_revchi_death", ANY, 0.1F, 15.0F, mc -> {
         if (!(mc.gui.screen() instanceof DeathScreen) && (mc.player == null || !mc.player.isDeadOrDying())) {
            return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
         } else {
            if (mc.player != null) {
               mc.player.respawn();
            }

            return false;
         }
      });
      s.action("return_to_lane_after_death", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         QuestQa.goTo(p, "lane");
         return null;
      }));
      s.waitFor("death_replay_starts_automatically", ANY, 0.05F, 20.0F, mc -> ClientRevchiCutscene.active());
      s.action("verify_replay_is_skippable_and_escape", ANY, 0.25F, (mc, log) -> {
         boolean replaySkippable = ClientRevchiCutscene.skippable();
         HageQa.result(log, "death_replay_is_skippable", replaySkippable, "skippable=" + replaySkippable);
         ClientAudit.Script.tapKey(mc, 256);
      });
      s.waitFor("replay_skip_exits_cleanly", ANY, 0.05F, 12.0F, mc -> !ClientRevchiCutscene.active() && serverBool(mc, p -> !RevchiAmbushCutscene.active(p)));
      s.action(
         "verify_replay_skip_and_restore",
         ANY,
         0.1F,
         (mc, log) -> {
            boolean restoredCamera = mc.gui.screen() == null && !ClientRevchiCutscene.active();
            mc.options.setCameraType(this.savedCamera);
            HageQa.onServer(
               mc,
               p -> {
                  List<CloverPerson> leftovers = p.level()
                     .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(32.0), a -> a.npcId().startsWith("cutscene_"));
                  HageQa.result(
                     log,
                     "escape_skip_restores_control",
                     restoredCamera && leftovers.isEmpty(),
                     "screenNull=" + (mc.gui.screen() == null) + " leftovers=" + leftovers.size()
                  );
                  p.level().getServer().setDifficulty(this.savedDifficulty, true);
                  if (this.savedQuests != null) {
                     QuestQa.load(p, this.savedQuests);
                  }

                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.1F);
   }

   private void drawShot(ClientAudit.Script s, String name, double at, String stage) {
      s.waitFor(name + "_time", ANY, 0.0F, 25.0F, mc -> {
         this.recordSample(mc);
         return ClientRevchiCutscene.active() && ClientRevchiCutscene.seconds(0.0F) >= at;
      });
      s.action(
         name + "_check",
         ANY,
         0.0F,
         (mc, log) -> {
            boolean drawing = !stage.equals("held") && !stage.equals("cleave");
            String sword = "asta_demon_slayer_sword";
            CloverPerson actor = null;

            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson cp && "cutscene_asta".equals(cp.npcId())) {
                  actor = cp;
               }
            }

            double now = (float)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            int id = actor == null ? -1 : actor.getId();
            ClientModes.Mode mode = actor == null ? null : ClientModes.get(id, now);
            ClientModes.Phase phase = mode == null ? null : mode.phase(now);
            FighterPoses.Shown shown = actor == null ? null : FighterPoses.shown(id);
            boolean posed = shown != null && shown.gameTick() >= now - 3.0;
            boolean strike = actor != null && ClientCombos.current(id, now) != null;
            boolean clientOk = mode != null
               && sword.equals(mode.state().moveId())
               && posed
               && phase == (drawing ? ClientModes.Phase.ACTIVATION : ClientModes.Phase.HELD)
               && (!stage.equals("cleave") || strike);
            String server = HageQa.onServer(
               mc,
               p -> {
                  CloverPerson a = (CloverPerson)p.level()
                     .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(48.0), c -> "cutscene_asta".equals(c.npcId()) && c.broadcastToPlayer(p))
                     .stream()
                     .findFirst()
                     .orElse(null);
                  if (a == null) {
                     return "noActor";
                  } else {
                     boolean in = CloverModeService.in(a, sword);
                     boolean held = CloverModeService.held(a, sword);
                     return in && held != drawing ? "ok" : "in=" + in + " held=" + held;
                  }
               }
            );
            HageQa.result(
               log,
               name + "_sword_mode_owns_body",
               clientOk && "ok".equals(server),
               "t="
                  + String.format(Locale.ROOT, "%.2f", ClientRevchiCutscene.seconds(0.0F))
                  + " stage="
                  + stage
                  + " server="
                  + server
                  + " mode="
                  + (mode == null ? null : mode.state().moveId())
                  + " phase="
                  + phase
                  + " posed="
                  + posed
                  + " clip="
                  + (shown == null ? null : shown.clip())
                  + " strike="
                  + strike
            );
            this.assertActorsFramed(mc, log, name, List.of("cutscene_revchi", "cutscene_yuno", "cutscene_asta"));
         }
      );
      s.capture(name, ANY, 0.0F);
   }

   private void assertActorsFramed(Minecraft mc, ClientAudit.Script log, String label, List<String> expectedIds) {
      RevchiCutsceneData.CameraFrame frame = ClientRevchiCutscene.currentFrame();
      if (frame != null && mc.level != null) {
         double aspect = (double)mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
         Vec3 fwd = frame.at().subtract(frame.eye());
         double fl = fwd.length();
         Vec3 f = fl > 1.0E-6 ? fwd.scale(1.0 / fl) : new Vec3(0.0, 0.0, -1.0);
         double rl = Math.hypot(-f.z, f.x);
         Vec3 r = rl > 1.0E-6 ? new Vec3(-f.z / rl, 0.0, f.x / rl) : new Vec3(1.0, 0.0, 0.0);
         Vec3 u = r.cross(f);
         double tanY = Math.tan(Math.toRadians(frame.fov()) * 0.5);
         double tanX = tanY * aspect;
         HashMap<String, CloverPerson> found = new HashMap<>();

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson cp && expectedIds.contains(cp.npcId())) {
               found.put(cp.npcId(), cp);
            }
         }

         boolean ok = true;
         StringBuilder detail = new StringBuilder();

         for (String id : expectedIds) {
            CloverPerson actor = found.get(id);
            if (actor == null) {
               ok = false;
               detail.append(id).append("=MISSING ");
            } else {
               Vec3 feet = actor.position();
               Vec3 head = feet.add(0.0, 1.8, 0.0);
               Vec3 df = feet.subtract(frame.eye());
               Vec3 dh = head.subtract(frame.eye());
               double czF = df.dot(f);
               double czH = dh.dot(f);
               if (!(czF <= 0.5) && !(czH <= 0.5)) {
                  double xF = df.dot(r) / (czF * tanX);
                  double yF = df.dot(u) / (czF * tanY);
                  double xH = dh.dot(r) / (czH * tanX);
                  double yH = dh.dot(u) / (czH * tanY);
                  double absX = Math.max(Math.abs(xF), Math.abs(xH));
                  double hFrac = (yH - yF) * 0.5;
                  boolean actorOk = absX <= 0.94 && yF >= -0.94 && yH <= 0.94 && hFrac >= 0.14 && hFrac <= 0.78;
                  if (!actorOk) {
                     ok = false;
                  }

                  detail.append(String.format(Locale.ROOT, "%s(x=%.2f,y=[%.2f..%.2f],h=%.2f) ", id.replace("cutscene_", ""), absX, yF, yH, hFrac));
               } else {
                  ok = false;
                  detail.append(id).append("=BEHIND ");
               }
            }
         }

         HageQa.result(log, label + "_actors_framed", ok, detail.toString().trim());
      } else {
         HageQa.result(log, label + "_actors_framed", false, "missing frame or level");
      }
   }

   private void recordSample(Minecraft mc) {
      RevchiCutsceneData.CameraFrame frame = ClientRevchiCutscene.currentFrame();
      if (frame != null) {
         if (frame.shot() != null && !frame.shot().isEmpty()) {
            this.seenShots.add(frame.shot());
         }

         if (frame.caption() != null) {
            String line = I18n.get(frame.caption().key(), new Object[0]);
            if (!line.isEmpty()) {
               this.seenCaptions.add(line);
            }
         }
      }
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
