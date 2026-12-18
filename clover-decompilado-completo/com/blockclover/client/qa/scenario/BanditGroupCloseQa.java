package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.magic.CloverCastService;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class BanditGroupCloseQa implements ClientQaScenario {
   private static final String QUEST = "prelude/jul_wolves";
   private static final String PLACE = "rib_captain_arena";
   private static final Class<?> WORLD = ClientAudit.AnyScreen.class;
   private final List<Mob> bandits = new ArrayList<>();
   private final List<Mob> held = new ArrayList<>();
   private CameraType camera;
   private int fov;
   private boolean hidden;
   private Vec3 aim;
   private long start;
   private static BanditGroupCloseQa active;

   static void append(ClientAudit.Script script) {
      new BanditGroupCloseQa().appendPlates(script);
   }

   @Override
   public String description() {
      return "July captain group with native first-person and right-shoulder cameras, at noon and midnight";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", WORLD, 0.0F, 60.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      this.appendPlates(s);
      s.done(WORLD, 0.0F);
   }

   private void appendPlates(ClientAudit.Script s) {
      s.action("group_reach_july_captain", WORLD, 0.0F, (mc, audit) -> {
         active = this;
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         mc.setCameraEntity(mc.player);
         CloverShoulderCamera.setQaDisableShoulder(false);
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, player -> {
            player.setGameMode(GameType.SURVIVAL);
            HageQa.pastTower(player);
            QuestQa.month(player, "july");
            QuestQa.start(player, "prelude/jul_wolves");

            for (int i = 0; i < 4; i++) {
               QuestQa.step(player, "prelude/jul_wolves");
            }

            QuestData.Step step = QuestService.currentStep(player, "prelude/jul_wolves");
            if (step != null && "s5".equals(step.id) && QuestQa.goTo(player, "rib_captain_arena")) {
               return null;
            } else {
               throw new IllegalStateException("Could not open the July captain quest at its arena");
            }
         });
      });
      s.waitFor(
         "group_private_encounter",
         WORLD,
         0.0F,
         60.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);

            try {
               return HageQa.onServer(
                  mc, p -> Encounters.foes(p).stream().anyMatch(m -> "captain".equals(Combat.claimOf(m).role())) && Encounters.helpers(p).size() == 2
               );
            } catch (Exception var2) {
               throw new IllegalStateException(var2);
            }
         }
      );
      s.action(
         "group_frame_actual_fighters",
         WORLD,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               Mob captain = Encounters.foes(p).stream().filter(m -> "captain".equals(Combat.claimOf(m).role())).findFirst().orElseThrow();
               this.bandits.add(captain);
               this.bandits.addAll(Encounters.helpers(p));
               List<BanditRoll> rolls = this.bandits.stream().map(BanditMagic::roll).toList();
               HageQa.result(
                  audit,
                  "group_real_mixed_rolls",
                  rolls.stream().allMatch(roll -> roll.present()) && rolls.stream().map(roll -> roll.element()).distinct().count() >= 2L,
                  rolls.toString()
               );
               BanditWarningQa.checkCovers(audit, "july_captain_and_escort_covers", this.bandits);
               Vec3 centre = SiteGround.anchor("rib_captain_arena", "captain");
               if (centre == null) {
                  throw new IllegalStateException("Missing authored captain anchor");
               } else {
                  for (Mob ally : Encounters.companions(p.getUUID(), captain)) {
                     this.hold(ally);
                     Vec3 side = SiteGround.anchor("rib_captain_arena", "helper_3");
                     if (side != null) {
                        position(p, ally, side);
                     }
                  }

                  for (int i = 0; i < this.bandits.size(); i++) {
                     Mob m = this.bandits.get(i);
                     this.hold(m);
                     position(p, m, centre.add(i == 0 ? 0.0 : 0.65, 0.0, i == 1 ? -2.0 : (i == 2 ? 2.0 : 0.0)));
                     FighterStance stance = (FighterStance)m.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
                     m.setData(CloverAttachments.FIGHTER_STANCE, (stance == null ? FighterStance.IDLE : stance).engaged(true));
                  }

                  this.aim = ground(p, centre.add(5.25, 0.0, 0.0));
                  Vec3 focus = captain.position().add(0.0, 1.27, 0.0);
                  Vec3 look = focus.subtract(this.aim.add(0.0, p.getEyeHeight(), 0.0));
                  float pitch = (float)Math.toDegrees(-Math.atan2(look.y, look.horizontalDistance()));
                  float yaw = (float)Math.toDegrees(Math.atan2(-look.x, look.z));
                  p.teleportTo(p.level(), this.aim.x, this.aim.y, this.aim.z, Set.of(), yaw, pitch, true);
                  return null;
               }
            }
         )
      );

      for (String light : List.of("day", "night")) {
         s.command("group_light_" + light, WORLD, 0.1F, "execute in blockclover:hage run time set " + ("day".equals(light) ? "noon" : "midnight"));
         s.action("group_story_clock_" + light, WORLD, 0.0F, (mc, audit) -> HageQa.personalHour(mc, "day".equals(light) ? 12 : 0));
         s.waitFor("group_clock_synced_" + light, WORLD, 0.12F, 12.0F, mc -> {
            long clock = Math.floorMod(mc.level.getDefaultClockTime(), 24000);
            return Math.abs(clock - ("day".equals(light) ? 6000 : 18000)) < 120L;
         });

         for (boolean shoulder : List.of(false, true)) {
            this.plate(s, light, shoulder);
         }
      }

      s.action("group_end_portrait", WORLD, 0.0F, (mc, audit) -> cleanupActive(mc));
   }

   private void plate(ClientAudit.Script s, String light, boolean shoulder) {
      String name = "hage_group_" + light + (shoulder ? "_right_shoulder" : "_first_person");
      s.action(name + "_camera", WORLD, 0.3F, (mc, audit) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.setCameraEntity(mc.player);
         mc.options.fov().set(shoulder ? 54 : 58);
         if (shoulder) {
            CloverClientConfig.previewFraming(new CloverClientConfig.Framing(2.3, 1.1, 0.12));
         } else {
            CloverClientConfig.clearFramingPreview();
         }

         mc.options.setCameraType(shoulder ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
      });
      s.waitFor(
         name + "_tracked",
         WORLD,
         0.3F,
         15.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.gui.screen() == null
               && cameraMatches(mc, shoulder)
               && this.bandits.stream().allMatch(m -> mc.level.getEntity(m.getId()) != null && NpcBooks.sample(m.getId()) != null);
         }
      );
      if (light.equals("day") && !shoulder) {
         s.waitFor("group_start_and_hold_one_real_cast", WORLD, 0.0F, 20.0F, mc -> {
            try {
               return HageQa.onServer(mc, p -> {
                  Mob caster = this.bandits.getFirst();
                  String spell = BanditMagic.roll(caster).spells().getFirst();
                  if (!CloverCastService.tryCastNpc(caster, spell, () -> this.aim.add(0.0, 0.9, 0.0))) {
                     return false;
                  } else {
                     this.start = p.level().getGameTime();
                     ServerTickRateManager clock = p.level().getServer().tickRateManager();
                     clock.setFrozen(true);
                     if (!clock.stepGameIfPaused(10)) {
                        throw new IllegalStateException("Could not step the captain cast");
                     } else {
                        return true;
                     }
                  }
               });
            } catch (Exception var3x) {
               throw new IllegalStateException("Could not hold the July captain cast", var3x);
            }
         });
      }

      s.waitFor(name + "_open_book", WORLD, 0.0F, 6.0F, mc -> {
         NpcBooks.Sample book = NpcBooks.sample(this.bandits.get(0).getId());
         return mc.level.getGameTime() - this.start >= 10L && book != null && book.aura() > 0.05 && cameraMatches(mc, shoulder);
      });
      s.action(
         name + "_rendered_view",
         WORLD,
         0.0F,
         (mc, audit) -> {
            Camera lens = mc.gameRenderer.mainCamera();
            Vec3 eye = mc.player.getEyePosition();
            Vec3 delta = lens.position().subtract(eye);
            HageQa.result(
               audit,
               name + "_lens",
               cameraMatches(mc, shoulder),
               String.format(
                  Locale.ROOT,
                  "eye=%s renderer=%s detached=%s distance=%.3f behind=%.3f right=%.3f cast=%s tick=%d sun=%d",
                  eye,
                  lens.position(),
                  lens.isDetached(),
                  delta.length(),
                  -delta.dot(horizontalLook(mc)),
                  delta.dot(right(mc)),
                  BanditMagic.roll((Entity)this.bandits.getFirst()).spells().getFirst(),
                  mc.level.getGameTime() - this.start,
                  Math.floorMod(mc.level.getDefaultClockTime(), 24000)
               )
            );
         }
      );
      s.capture(name, WORLD, 0.0F);
   }

   private static Vec3 horizontalLook(Minecraft mc) {
      Vec3 look = mc.player.getLookAngle();
      return new Vec3(look.x, 0.0, look.z).normalize();
   }

   private static Vec3 right(Minecraft mc) {
      Vec3 look = horizontalLook(mc);
      return new Vec3(-look.z, 0.0, look.x);
   }

   private static boolean cameraMatches(Minecraft mc, boolean shoulder) {
      Camera lens = mc.gameRenderer.mainCamera();
      if (lens.entity() == mc.player && mc.getCameraEntity() == mc.player) {
         Vec3 delta = lens.position().subtract(mc.player.getEyePosition());
         return !shoulder
            ? !lens.isDetached() && mc.options.getCameraType() == CameraType.FIRST_PERSON && delta.length() < 0.12
            : lens.isDetached() && CloverShoulderCamera.applies(mc.player) && delta.dot(horizontalLook(mc)) < -0.65 && delta.dot(right(mc)) > 0.25;
      } else {
         return false;
      }
   }

   private void hold(Mob mob) {
      this.held.add(mob);
      mob.setNoAi(true);
      mob.getNavigation().stop();
      mob.setDeltaMovement(Vec3.ZERO);
      CloverCastService.cancel(mob);
   }

   private static Vec3 ground(ServerPlayer p, Vec3 point) {
      Vec3 stand = SiteGround.groundOf(p.level(), point);
      if (stand == null) {
         throw new IllegalStateException("No safe arena floor at " + point);
      } else {
         return stand;
      }
   }

   private static void position(ServerPlayer p, Mob m, Vec3 candidate) {
      Vec3 pt = ground(p, candidate);
      m.snapTo(pt.x, pt.y, pt.z, -90.0F, 0.0F);
      m.setYBodyRot(-90.0F);
      m.setYHeadRot(-90.0F);
   }

   private void restoreCamera(Minecraft mc) {
      CloverClientConfig.clearFramingPreview();
      CloverTaskCamera.setQaAllowFirstPerson(false);
      mc.options.setCameraType(this.camera);
      mc.options.fov().set(this.fov);
      if (mc.gui.hud.isHidden() != this.hidden) {
         mc.gui.hud.toggle();
      }
   }

   static void cleanupActive(Minecraft mc) {
      BanditGroupCloseQa scene = active;
      if (scene != null) {
         active = null;
         scene.restoreCamera(mc);

         try {
            HageQa.onServer(mc, p -> {
               p.level().getServer().tickRateManager().setFrozen(false);

               for (Mob m : scene.held) {
                  if (m.isAlive()) {
                     CloverCastService.cancel(m);
                     m.setNoAi(false);
                  }
               }

               return null;
            });
         } catch (Exception var3) {
            throw new IllegalStateException("Could not release the July captain fixture", var3);
         }
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      cleanupActive(mc);
   }
}
