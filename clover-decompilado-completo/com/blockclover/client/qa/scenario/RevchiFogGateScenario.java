package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightTracking;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Encounters;
import com.blockclover.stats.CloverStats;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class RevchiFogGateScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String QUEST = "prelude/m7";
   private static final int FRAMES = 41;
   private Vec3 center;
   private Vec3 gate;
   private Vec3 spot;
   private CameraType view;
   private boolean hidden;
   private int fov;
   private Difficulty difficulty;
   private String story;
   private int bossId;
   private int packets;
   private long start;
   private long until;
   private double closest = Double.POSITIVE_INFINITY;
   private double farthest;
   private boolean frozen;

   @Override
   public String description() {
      return "Revchi's Tower Lane fog gate across motion, admission and repeated arena packets";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("ready", ANY, 0.0F, 45.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      s.action("enter_story", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         this.difficulty = p.level().getServer().getWorldData().getDifficulty();
         p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         if (!QuestQa.reset(p)) {
            QuestQa.load(p, "{}");
            QuestQa.reset(p);
         }

         p.setGameMode(GameType.SURVIVAL);
         HageQa.pastChurch(p, 5);
         CloverStats.setRace(p, "human", "commoner");
         CloverStats.setLevel(p, 4);
         CloverGrimoires.Book book = CloverGrimoires.book("hage_three_leaf");
         CloverPlayerGrimoire.bind(p, book);
         p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
         p.setHealth(p.getMaxHealth());
         p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 6000, 4, false, false));
         QuestQa.start(p, "prelude/m7");
         QuestQa.step(p, "prelude/m7");
         QuestService.state(p).flags.put("prelude.m7.ambush_watched", true);
         QuestQa.goTo(p, "lane");
         return null;
      }));
      s.waitFor("live_m7", ANY, 0.0F, 90.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (ClientRevchiCutscene.active()) {
            if (ClientRevchiCutscene.skippable()) {
               ClientRevchiCutscene.skip();
            }

            return false;
         } else if (!ClientFightGroups.hasArena()) {
            return false;
         } else {
            try {
               return HageQa.onServer(mc, p -> {
                  for (Mob boss : Encounters.foes(p)) {
                     if (boss.isAlive() && "chain_bandit".equals(Combat.kitOf(boss))) {
                        this.bossId = boss.getId();
                        this.center = FightGroups.arenaCenter(boss).orElse(null);
                        return this.center != null && FightGroups.inPrivateArena(p);
                     }
                  }

                  return false;
               });
            } catch (Exception var3x) {
               throw new IllegalStateException(var3x);
            }
         }
      });
      s.action("lane_camera", ANY, 0.0F, (mc, a) -> {
         this.view = mc.options.getCameraType();
         this.hidden = mc.gui.hud.isHidden();
         this.fov = (Integer)mc.options.fov().get();
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }

         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(48);
         HageQa.personalHour(mc, 12);
      });
      s.waitFor(
         "survey_lane",
         ANY,
         0.0F,
         45.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.level != null
               && mc.level.getEntity(this.bossId) != null
               && mc.gui.screen() == null
               && ClientFightGroups.gateViews().stream().anyMatch(g -> !g.following() && g.opacity() == 1.0F);
         }
      );
      s.action(
         "track_scanned_gate",
         ANY,
         0.0F,
         (mc, a) -> {
            a.log("Revchi id=" + this.bossId + " origin=" + this.center + " gates=" + ClientFightGroups.gateViews());
            this.gate = ClientFightGroups.gateViews()
               .stream()
               .filter(g -> !g.following())
               .min(Comparator.comparingDouble(g -> Math.abs(g.feet().z - this.center.z)))
               .orElseThrow()
               .feet();
            this.packets = ClientFightGroups.arenaPackets();
            HageQa.onServer(mc, p -> {
               p.level().getServer().tickRateManager().setFrozen(true);
               this.frozen = true;
               return null;
            });
         }
      );
      s.waitFor("clock_stopped", ANY, 0.12F, 6.0F, mc -> mc.level.tickRateManager().isFrozen());

      for (int i = 0; i < 41; i++) {
         double phase = i * 2 * Math.PI / 40.0;
         this.sample(s, String.format(Locale.ROOT, "gate_%03d", 2 * i), i, 31.5 - 6.5 * Math.cos(phase), 1.85 * Math.sin(phase * 2.0));
      }

      s.action(
         "coverage",
         ANY,
         0.0F,
         (mc, a) -> {
            int received = ClientFightGroups.arenaPackets() - this.packets;
            HageQa.result(
               a,
               "crossed_old_cutoff_under_resends",
               this.closest < 29.0 && this.farthest > 35.0 && received >= 10,
               "min=" + this.closest + " max=" + this.farthest + " packets=" + received
            );
         }
      );
      this.sample(s, "gate_inside_far", 41, 22.0, 0.6);
      s.action("wide_view", ANY, 0.0F, (mc, a) -> mc.options.fov().set(84));
      this.sample(s, "gate_close", 42, 7.0, 0.6);
      this.sample(s, "gate_approach", 43, 1.18, 0.2);
      this.sample(s, "gate_touch", 44, 0.44, 0.2);
      this.sample(s, "gate_recoil", 45, 1.24, 0.2);
      this.sample(s, "gate_ripple", 46, 2.04, 0.2);
      this.sample(s, "gate_outside", 47, -7.0, -0.5);
      s.action("lane_view", ANY, 0.0F, (mc, a) -> mc.options.fov().set(48));
      this.sample(s, "gate_outside_far", 48, -21.0, -0.5);
      s.action("end_encounter", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(false);
         this.frozen = false;
         QuestQa.start(p, "prelude/m7");
         Encounters.qaClear(p);
         return null;
      }));
      s.waitFor("off_after_end", ANY, 0.6F, 10.0F, mc -> !ClientFightGroups.hasArena() && ClientFightGroups.gateViews().isEmpty());
      s.done(ANY, 0.1F);
   }

   private void sample(ClientAudit.Script s, String id, int i, double distance, double side) {
      s.action(
         id + "_move",
         ANY,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Binds.free(p);
               HitStun.hyperArmour(p, p.level().getGameTime() + 3L);
               double sign = Math.signum(this.center.x - this.gate.x);
               this.spot = new Vec3(this.gate.x + sign * distance, this.gate.y, this.gate.z + side);
               double aim = Math.abs(distance) >= 20.0 ? 5.0 : (Math.abs(distance) >= 7.0 ? 4.0 : 1.45);
               Vec3 look = this.gate.add(0.0, aim, 0.0).subtract(this.spot.add(0.0, 1.62, 0.0));
               p.teleportTo(
                  p.level(),
                  this.spot.x,
                  this.spot.y,
                  this.spot.z,
                  Set.of(),
                  (float)Math.toDegrees(Math.atan2(-look.x, look.z)),
                  (float)(-Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()))),
                  true
               );
               if (i % 3 == 0) {
                  FightTracking.arena(p, this.center, 24.0F);
               }

               if (i == 0) {
                  this.start = p.level().getGameTime();
               }

               this.until = this.start + (i + 1) * 2L;
               p.level().getServer().tickRateManager().stepGameIfPaused(2);
               return null;
            }
         )
      );
      s.waitFor(
         id + "_shown",
         ANY,
         0.12F,
         6.0F,
         mc -> {
            if (mc.level.getGameTime() >= this.until
               && mc.level.tickRateManager().isFrozen()
               && mc.player.position().subtract(this.spot).horizontalDistance() < 0.25) {
               return true;
            } else {
               try {
                  HageQa.onServer(mc, p -> {
                     ServerTickRateManager clock = p.level().getServer().tickRateManager();
                     int left = (int)(this.until - p.level().getGameTime());
                     return left > 0 && !clock.isSteppingForward() && clock.stepGameIfPaused(left);
                  });
                  return false;
               } catch (Exception var3x) {
                  throw new IllegalStateException(var3x);
               }
            }
         }
      );
      s.action(
         id,
         ANY,
         0.16F,
         (mc, a) -> {
            ClientFightGroups.GateView draw = ClientFightGroups.gateViews().stream().filter(g -> g.feet().equals(this.gate)).findFirst().orElse(null);
            double d = mc.gameRenderer.mainCamera().position().distanceTo(this.gate);
            if (i < 41) {
               this.closest = Math.min(this.closest, d);
               this.farthest = Math.max(this.farthest, d);
            }

            long actual = HageQa.onServer(mc, p -> {
               Entity boss = p.level().getEntity(this.bossId);
               return boss != null && boss.isAlive() ? p.level().getGameTime() : -1L;
            });
            HageQa.result(
               a,
               id,
               draw != null
                  && draw.rendered()
                  && draw.opacity() == 1.0F
                  && draw.height() == 11.0F
                  && ClientFightGroups.hasArena()
                  && (distance < 0.0 || mc.level.getEntity(this.bossId) != null)
                  && actual == this.start + 2L * (i + 1),
               String.format(
                  Locale.ROOT,
                  "tick=%d client=%d distance=%.2f packets=%d gate=%s",
                  actual,
                  mc.level.getGameTime(),
                  d,
                  ClientFightGroups.arenaPackets() - this.packets,
                  draw
               )
            );
            if (id.equals("gate_ripple")) {
               HageQa.result(a, "touch_wave", draw != null && draw.rippleAge() < 0.72F, String.valueOf(draw));
            }

            a.captureFrame(mc, id);
         }
      );
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.view != null) {
         mc.options.setCameraType(this.view);
         mc.options.fov().set(this.fov);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         CloverTaskCamera.setQaAllowFirstPerson(false);
      }

      if (mc.getSingleplayerServer() != null && this.story != null) {
         try {
            HageQa.onServer(mc, p -> {
               if (this.frozen) {
                  p.level().getServer().tickRateManager().setFrozen(false);
               }

               HitStun.hyperArmour(p, 0L);
               p.level().getServer().setDifficulty(this.difficulty, true);
               p.removeEffect(MobEffects.RESISTANCE);
               QuestQa.load(p, this.story);
               return null;
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      }
   }
}
