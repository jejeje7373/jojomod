package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestSites;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

final class MeleeRetargetScenario {
   private static final float ZERO_FLICK_DEG = 0.05F;
   private static final String TAG = "clover_qa_melee_retarget";
   private static final BlockPos HAGE_PAD = new BlockPos(0, 220, 0);

   private MeleeRetargetScenario() {
   }

   static void addProbes(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier) {
      CloverClientConfig.Framing[] savedFraming = new CloverClientConfig.Framing[]{CloverClientConfig.Framing.DEFAULTS};
      CloverPlayerGrimoire[] savedBooks = new CloverPlayerGrimoire[]{null};
      ItemStack[] savedHand = new ItemStack[]{ItemStack.EMPTY};
      Difficulty[] savedDiff = new Difficulty[]{Difficulty.NORMAL};
      GameType[] savedMode = new GameType[]{GameType.SURVIVAL};
      boolean[] savedBattle = new boolean[]{false};
      s.action("retarget_stage", game, 0.3F, (mc, log) -> {
         savedFraming[0] = CloverClientConfig.savedFraming();
         savedBattle[0] = BattleMode.on();
         CloverClientConfig.saveFraming(CloverClientConfig.Framing.DEFAULTS);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            savedBooks[0] = CloverPlayerGrimoire.of(p);
            savedHand[0] = p.getMainHandItem().copy();
            savedDiff[0] = p.level().getServer().getWorldData().getDifficulty();
            savedMode[0] = p.gameMode();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            p.getInventory().setSelectedSlot(0);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.setInvulnerable(true);
            return null;
         });
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor(
         "retarget_fists_ready",
         game,
         0.2F,
         6.0F,
         mc -> BattleMode.on() && !mc.player.isCreative() && !CloverUnrealSword.held(mc.player) && CloverMeleeCombo.supported(mc.player)
      );
      probeLivePair(s, game, baseSupplier, "husk_fists", false, false);
      s.action("retarget_enter_hage", game, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         preparePad(hage, HAGE_PAD);
         clearFixtures(hage, HAGE_PAD);
         p.teleportTo(hage, HAGE_PAD.getX() + 0.5, HAGE_PAD.getY(), HAGE_PAD.getZ() + 0.5, Set.of(), 0.0F, 4.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      s.waitFor(
         "retarget_in_hage",
         game,
         0.3F,
         20.0F,
         mc -> mc.level.dimension() == HageWorld.LEVEL
            && mc.player.onGround()
            && mc.player.position().distanceTo(new Vec3(HAGE_PAD.getX() + 0.5, HAGE_PAD.getY(), HAGE_PAD.getZ() + 0.5)) < 1.5
      );
      probeDummyPair(s, game, () -> HAGE_PAD, "dummy_fists", false, false);
      probeDummyTurnedOpener(s, game, () -> HAGE_PAD, "dummy_fists_turned");
      s.action("retarget_bind_asta", game, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPages.qaOpenAll(p);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
         return null;
      }));
      s.waitFor("retarget_unlock_clear", game, 0.2F, 30.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.action("retarget_draw_sword", game, 0.15F, (mc, log) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            if (!CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            return null;
         });
      });
      s.waitFor("retarget_sword_ready", game, 0.2F, 8.0F, mc -> CloverUnrealSword.held(mc.player));
      probeDummyPair(s, game, () -> HAGE_PAD, "dummy_sword", true, true);
      probeLivePair(s, game, () -> HAGE_PAD, "boar_sword", true, true);
      s.action("retarget_restore", game, 0.3F, (mc, log) -> {
         CloverClientConfig.saveFraming(savedFraming[0]);
         if (BattleMode.on() != savedBattle[0]) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            clearFixtures(hage, HAGE_PAD);
            clearPad(hage, HAGE_PAD);
            ServerLevel overworld = p.level().getServer().overworld();
            BlockPos base = baseSupplier.get();
            clearFixtures(overworld, base);
            CloverMeleeCombo.stop(p);
            CloverUnrealSword.stopSwing(p);
            if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            if (savedBooks[0] != null) {
               p.setData(CloverAttachments.BOUND_GRIMOIRES, savedBooks[0]);
            }

            p.setItemInHand(InteractionHand.MAIN_HAND, savedHand[0]);
            p.level().getServer().setDifficulty(savedDiff[0], true);
            p.setGameMode(savedMode[0]);
            p.setInvulnerable(false);
            p.teleportTo(overworld, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         });
      });
      s.waitFor("retarget_returned_overworld", game, 0.2F, 15.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
   }

   private static void probeDummyPair(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier, String name, boolean sword, boolean checkMiss) {
      int[] ids = new int[]{-1, -1};
      long[] hitStampA = new long[]{-1L};
      long[] hitStampB = new long[]{-1L};
      float[] beforeLook = new float[]{0.0F, 0.0F, 0.0F, 0.0F};
      int[] steady = new int[]{0};
      double aX = sword ? 0.8 : 2.86;
      double aZ = sword ? 4.4 : 2.86;
      double bX = sword ? -0.15 : 0.85;
      double bZ = sword ? 1.65 : 1.1;
      double stageAX = sword ? aX + 1.3 : aX + 1.85;
      double stageAZ = sword ? aZ - 1.2 : aZ - 0.75;
      float stageAYaw = sword ? 47.0F : 68.0F;
      float offBYaw = sword ? -18.0F : -45.0F;
      float offBPitch = -12.0F;
      s.action(name + "_setup", game, 0.2F, (mc, log) -> {
         steady[0] = 0;
         HageQa.onServer(mc, p -> {
            BlockPos base = baseSupplier.get();
            preparePad(p.level(), base);
            clearFixtures(p.level(), base);
            CloverMeleeCombo.stop(p);
            CloverUnrealSword.stopSwing(p);
            double ox = base.getX() + 0.5;
            double oy = base.getY();
            double oz = base.getZ() + 0.5;
            DrillProp a = spawnDummy(p.level(), 0, ox + aX, oy, oz + aZ);
            DrillProp b = spawnDummy(p.level(), 1, ox + bX, oy, oz + bZ);
            ids[0] = a.getId();
            ids[1] = b.getId();
            hitStampA[0] = -1L;
            hitStampB[0] = -1L;
            p.teleportTo(p.level(), ox + stageAX, oy, oz + stageAZ, Set.of(), stageAYaw, 4.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         });
      });
      s.waitFor(name + "_aim_a", game, 0.15F, 8.0F, mc -> {
         Entity a = mc.level.getEntity(ids[0]);
         if (a != null && mc.level.getEntity(ids[1]) != null && mc.player.onGround()) {
            ShoulderAimScenario.aimAt(mc, a.getBoundingBox().getCenter().add(0.0, 0.15, 0.0), steady);
            return CloverShoulderAim.strikeAim(mc.player).targetId() == ids[0] && EnemyBars.shownTarget() == ids[0] && steady[0] >= 3;
         } else {
            return false;
         }
      });
      s.action(name + "_hit_a", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(
         name + "_a_confirmed",
         game,
         0.0F,
         4.0F,
         mc -> mc.level.getEntity(ids[0]) instanceof DrillProp a && a.sinceHit() >= 0L && a.sinceHit() < 10L && activeTarget(mc, sword) == ids[0]
      );
      s.action(
         name + "_record_a_hit",
         game,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               long now = p.level().getGameTime();
               DrillProp a = (DrillProp)p.level().getEntity(ids[0]);
               DrillProp b = (DrillProp)p.level().getEntity(ids[1]);
               hitStampA[0] = a.sinceHit() < 0L ? -1L : now - a.sinceHit();
               hitStampB[0] = b.sinceHit() < 0L ? -1L : now - b.sinceHit();
               HageQa.result(
                  log,
                  name + "_initial_hit_a_only",
                  hitStampA[0] >= 0L && hitStampB[0] < 0L,
                  "A id=" + ids[0] + " stamp=" + hitStampA[0] + ", B id=" + ids[1] + " stamp=" + hitStampB[0]
               );
               return null;
            }
         )
      );
      if (checkMiss && sword) {
         s.waitFor(name + "_miss_idle", game, 0.0F, 5.0F, mc -> !swingActive(mc, true));
         s.action(name + "_miss_setup", game, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
            BlockPos base = baseSupplier.get();
            p.teleportTo(p.level(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5 - 2.35, Set.of(), -14.0F, 4.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         }));
         s.waitFor(
            name + "_miss_ready",
            game,
            0.05F,
            3.0F,
            mc -> {
               BlockPos base = baseSupplier.get();
               return mc.player.position().distanceTo(new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5 - 2.35)) < 0.35
                  && CloverShoulderAim.strikeAim(mc.player).targetId() == -1;
            }
         );
         s.action(name + "_miss_swing", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(name + "_miss_resolved", game, 0.45F, 4.0F, mc -> CloverUnrealSword.start(mc.player).strike() >= 0);
         s.action(
            name + "_miss_verify",
            game,
            0.0F,
            (mc, log) -> {
               int shown = EnemyBars.shownTarget();
               HageQa.onServer(
                  mc,
                  p -> {
                     DrillProp b = (DrillProp)p.level().getEntity(ids[1]);
                     long now = p.level().getGameTime();
                     long stampB = b.sinceHit() < 0L ? -1L : now - b.sinceHit();
                     HageQa.result(
                        log,
                        name + "_miss_does_not_steal_focus",
                        stampB == hitStampB[0] && shown != ids[1],
                        "B stamp=" + stampB + " (expected " + hitStampB[0] + "), shownTarget=" + shown + " (B=" + ids[1] + ")"
                     );
                     return null;
                  }
               );
            }
         );
         s.waitFor(name + "_miss_recover", game, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
         s.action(name + "_re_stage_a", game, 0.0F, (mc, log) -> {
            steady[0] = 0;
            HageQa.onServer(mc, p -> {
               BlockPos base = baseSupplier.get();
               p.teleportTo(p.level(), base.getX() + 0.5 + stageAX, base.getY(), base.getZ() + 0.5 + stageAZ, Set.of(), stageAYaw, 4.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               return null;
            });
         });
         s.waitFor(name + "_re_aim_a", game, 0.1F, 6.0F, mc -> {
            Entity a = mc.level.getEntity(ids[0]);
            if (a == null) {
               return false;
            } else {
               ShoulderAimScenario.aimAt(mc, a.getBoundingBox().getCenter().add(0.0, 0.15, 0.0), steady);
               return CloverShoulderAim.strikeAim(mc.player).targetId() == ids[0] && EnemyBars.shownTarget() == ids[0];
            }
         });
         s.action(name + "_re_hit_a", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(
            name + "_re_a_confirmed",
            game,
            0.0F,
            4.0F,
            mc -> mc.level.getEntity(ids[0]) instanceof DrillProp a && a.sinceHit() >= 0L && a.sinceHit() < 8L && activeTarget(mc, true) == ids[0]
         );
         s.action(name + "_re_stamp_a", game, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
            long now = p.level().getGameTime();
            DrillProp a = (DrillProp)p.level().getEntity(ids[0]);
            hitStampA[0] = a.sinceHit() < 0L ? -1L : now - a.sinceHit();
            return null;
         }));
      }

      s.waitFor(name + "_opener_clear", game, 0.0F, 4.0F, mc -> readyForSecondSwing(mc, sword));
      s.action(name + "_step_beside_b", game, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            BlockPos base = baseSupplier.get();
            p.teleportTo(p.level(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), offBYaw, offBPitch, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         });
         mc.player.setYRot(offBYaw);
         mc.player.yRotO = offBYaw;
         mc.player.setXRot(offBPitch);
         mc.player.xRotO = offBPitch;
      });
      s.waitFor(name + "_ready_off_b_with_a_focused", game, 0.05F, 4.0F, mc -> {
         BlockPos base = baseSupplier.get();
         Entity b = mc.level.getEntity(ids[1]);
         if (b != null && !(mc.player.position().distanceTo(new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5)) > 0.35)) {
            mc.player.setYRot(offBYaw);
            mc.player.yRotO = offBYaw;
            mc.player.setXRot(offBPitch);
            mc.player.xRotO = offBPitch;
            CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
            boolean hitNotAB = !(mc.hitResult instanceof EntityHitResult e && (e.getEntity().getId() == ids[1] || e.getEntity().getId() == ids[0]));
            return pick.targetId() == -1 && hitNotAB && EnemyBars.shownTarget() == ids[0];
         } else {
            return false;
         }
      });
      if (!sword) {
         s.capture("retarget_01_dummy_a_focused", game, 0.05F);
      }

      s.action(
         name + "_strike_b_off_crosshair",
         game,
         0.0F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            beforeLook[0] = mc.player.getYRot();
            beforeLook[1] = mc.player.getXRot();
            beforeLook[2] = cam.yRot();
            beforeLook[3] = cam.xRot();
            CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
            log.log(
               String.format(
                  Locale.ROOT,
                  "%s BEFORE swing: shown=%d pick=%d yaw=%.2f player=%.2f/%.2f cam=%.2f/%.2f A=%d B=%d",
                  name,
                  EnemyBars.shownTarget(),
                  pick.targetId(),
                  pick.yaw(),
                  beforeLook[0],
                  beforeLook[1],
                  beforeLook[2],
                  beforeLook[3],
                  ids[0],
                  ids[1]
               )
            );
            KeyMapping.click(mc.options.keyAttack.getKey());
         }
      );
      s.waitFor(
         name + "_b_physically_struck", game, 0.0F, 4.0F, mc -> mc.level.getEntity(ids[1]) instanceof DrillProp b && b.sinceHit() >= 0L && b.sinceHit() < 8L
      );
      s.waitFor(name + "_focus_synced_b", game, 0.0F, 1.5F, mc -> EnemyBars.shownTarget() == ids[1]);
      s.action(
         name + "_verify_retargeted_to_b",
         game,
         0.05F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            int shown = EnemyBars.shownTarget();
            CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
            float dPy = Math.abs(Mth.wrapDegrees(mc.player.getYRot() - beforeLook[0]));
            float dPx = Math.abs(mc.player.getXRot() - beforeLook[1]);
            float dCy = Math.abs(Mth.wrapDegrees(cam.yRot() - beforeLook[2]));
            float dCx = Math.abs(cam.xRot() - beforeLook[3]);
            long[] stamps = HageQa.onServer(mc, p -> {
               long now = p.level().getGameTime();
               DrillProp a = (DrillProp)p.level().getEntity(ids[0]);
               DrillProp b = (DrillProp)p.level().getEntity(ids[1]);
               return new long[]{a.sinceHit() < 0L ? -1L : now - a.sinceHit(), b.sinceHit() < 0L ? -1L : now - b.sinceHit()};
            });
            boolean hitOnlyB = stamps[1] > hitStampB[0] && stamps[0] == hitStampA[0];
            boolean cursorStillOffB = pick.targetId() == -1;
            boolean switchedToB = shown == ids[1];
            boolean noFlick = dPy < 0.05F && dPx < 0.05F && dCy < 0.05F && dCx < 0.05F;
            HageQa.result(
               log,
               name + "_actual_hit_b_only",
               hitOnlyB,
               "A stamp=" + stamps[0] + " (was " + hitStampA[0] + "), B stamp=" + stamps[1] + " (was " + hitStampB[0] + ")"
            );
            HageQa.result(
               log,
               name + "_focus_switches_to_b_off_crosshair",
               switchedToB && cursorStillOffB,
               "shownTarget="
                  + shown
                  + " (expected B="
                  + ids[1]
                  + ", old A="
                  + ids[0]
                  + "), directPick="
                  + pick.targetId()
                  + ", strikeYaw="
                  + String.format(Locale.ROOT, "%.2f", pick.yaw())
            );
            HageQa.result(log, name + "_no_camera_flick", noFlick, String.format(Locale.ROOT, "dPlayer=%.3f/%.3f dCam=%.3f/%.3f", dPy, dPx, dCy, dCx));
         }
      );
      s.capture(sword ? "retarget_03_dummy_b_after_sword_hit" : "retarget_02_dummy_b_after_fist_hit", game, 0.05F);
      s.action(name + "_followup_click", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(name + "_followup_runs", game, 0.2F, 4.0F, mc -> activeTarget(mc, sword) == ids[1] || queuedTarget(mc, sword) == ids[1]);
      s.action(
         name + "_followup_verify",
         game,
         0.0F,
         (mc, log) -> {
            int accepted = activeTarget(mc, sword);
            int queued = queuedTarget(mc, sword);
            HageQa.result(
               log,
               name + "_followup_tracks_b",
               accepted == ids[1] || queued == ids[1],
               "server activeTarget=" + accepted + ", queuedTarget=" + queued + ", expected B=" + ids[1]
            );
            float targetYaw = Mth.wrapDegrees(mc.player.getYRot() + 45.0F);
            mc.player.setYRot(targetYaw);
            mc.player.yRotO = targetYaw;
            beforeLook[0] = targetYaw;
         }
      );
      s.action(
         name + "_free_look_verify",
         game,
         0.15F,
         (mc, log) -> {
            float err = Math.abs(Mth.wrapDegrees(mc.player.getYRot() - beforeLook[0]));
            HageQa.result(
               log,
               name + "_free_look_preserved",
               err < 0.05F,
               String.format(Locale.ROOT, "expected=%.2f actual=%.2f err=%.3f", beforeLook[0], mc.player.getYRot(), err)
            );
         }
      );
      s.waitFor(name + "_recovered", game, 0.0F, 6.0F, mc -> !swingActive(mc, sword));
   }

   private static void probeDummyTurnedOpener(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier, String name) {
      int[] ids = new int[]{-1, -1};
      int[] steady = new int[]{0};
      s.action(name + "_setup", game, 0.2F, (mc, log) -> {
         steady[0] = 0;
         HageQa.onServer(mc, p -> {
            BlockPos base = baseSupplier.get();
            preparePad(p.level(), base);
            clearFixtures(p.level(), base);
            CloverMeleeCombo.stop(p);
            double ox = base.getX() + 0.5;
            double oy = base.getY();
            double oz = base.getZ() + 0.5;
            DrillProp a = spawnDummy(p.level(), 0, ox, oy, oz - 2.1);
            DrillProp b = spawnDummy(p.level(), 1, ox + 1.55, oy, oz + 1.35);
            ids[0] = a.getId();
            ids[1] = b.getId();
            p.teleportTo(p.level(), ox, oy, oz, Set.of(), 180.0F, -12.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         });
      });
      s.waitFor(name + "_aim_a", game, 0.1F, 6.0F, mc -> {
         Entity a = mc.level.getEntity(ids[0]);
         if (a == null) {
            return false;
         } else {
            ShoulderAimScenario.aimAt(mc, a.getBoundingBox().getCenter().add(0.0, 0.15, 0.0), steady);
            return CloverShoulderAim.strikeAim(mc.player).targetId() == ids[0] && EnemyBars.shownTarget() == ids[0];
         }
      });
      s.action(name + "_hit_a", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(name + "_a_hit", game, 0.0F, 4.0F, mc -> mc.level.getEntity(ids[0]) instanceof DrillProp a && a.sinceHit() >= 0L && a.sinceHit() < 8L);
      s.waitFor(name + "_a_recover", game, 0.0F, 4.0F, mc -> !swingActive(mc, false));
      s.action(name + "_face_off_b", game, 0.0F, (mc, log) -> {
         mc.player.setYRot(-62.0F);
         mc.player.yRotO = -62.0F;
         mc.player.setXRot(-12.0F);
         mc.player.xRotO = -12.0F;
      });
      s.waitFor(name + "_turn_just_off_b", game, 0.1F, 4.0F, mc -> {
         mc.player.setYRot(-62.0F);
         mc.player.yRotO = -62.0F;
         mc.player.setXRot(-12.0F);
         mc.player.xRotO = -12.0F;
         CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
         return pick.targetId() == -1 && EnemyBars.shownTarget() == -1;
      });
      s.action(name + "_strike_b_off_crosshair", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(name + "_b_hit", game, 0.0F, 4.0F, mc -> mc.level.getEntity(ids[1]) instanceof DrillProp b && b.sinceHit() >= 0L && b.sinceHit() < 8L);
      s.waitFor(name + "_b_synced", game, 0.0F, 1.5F, mc -> EnemyBars.shownTarget() == ids[1]);
      s.action(
         name + "_verify_b_acquired",
         game,
         0.05F,
         (mc, log) -> {
            int shown = EnemyBars.shownTarget();
            CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
            HageQa.result(
               log,
               name + "_acquires_b_off_crosshair",
               shown == ids[1] && pick.targetId() == -1,
               "shownTarget=" + shown + " (expected B=" + ids[1] + "), directPick=" + pick.targetId()
            );
         }
      );
      s.waitFor(name + "_recover", game, 0.0F, 6.0F, mc -> !swingActive(mc, false));
   }

   private static void probeLivePair(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier, String name, boolean sword, boolean kitFighters) {
      int[] ids = new int[]{-1, -1};
      float[] hpA = new float[]{0.0F};
      float[] hpB = new float[]{0.0F};
      float[] beforeLook = new float[]{0.0F, 0.0F, 0.0F, 0.0F};
      int[] steady = new int[]{0};
      double aX = sword ? 0.95 : 0.7;
      double aZ = sword ? 4.7 : 2.75;
      double bX = sword ? -0.15 : -0.1;
      double bZ = sword ? 1.7 : 1.15;
      double stageAX = sword ? aX + 1.45 : aX + 1.1;
      double stageAZ = sword ? aZ - 1.25 : aZ - 1.1;
      float stageAYaw = sword ? 49.0F : 45.0F;
      float offBYaw = sword ? -16.0F : -26.0F;
      float offBPitch = sword ? -10.0F : -12.0F;
      s.action(name + "_setup", game, 0.2F, (mc, log) -> {
         steady[0] = 0;
         HageQa.onServer(mc, p -> {
            BlockPos base = baseSupplier.get();
            preparePad(p.level(), base);
            clearFixtures(p.level(), base);
            CloverMeleeCombo.stop(p);
            CloverUnrealSword.stopSwing(p);
            double ox = base.getX() + 0.5;
            double oy = base.getY();
            double oz = base.getZ() + 0.5;
            Mob a = spawnEnemy(p, kitFighters, ox + aX, oy, oz + aZ);
            Mob b = spawnEnemy(p, kitFighters, ox + bX, oy, oz + bZ);
            ids[0] = a.getId();
            ids[1] = b.getId();
            hpA[0] = a.getHealth();
            hpB[0] = b.getHealth();
            p.teleportTo(p.level(), ox + stageAX, oy, oz + stageAZ, Set.of(), stageAYaw, 6.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         });
      });
      s.waitFor(name + "_aim_a", game, 0.15F, 8.0F, mc -> {
         Entity a = mc.level.getEntity(ids[0]);
         if (a != null && mc.level.getEntity(ids[1]) != null && mc.player.onGround()) {
            ShoulderAimScenario.aimAt(mc, a.getBoundingBox().getCenter().add(0.0, 0.1, 0.0), steady);
            return CloverShoulderAim.strikeAim(mc.player).targetId() == ids[0] && EnemyBars.shownTarget() == ids[0] && steady[0] >= 3;
         } else {
            return false;
         }
      });
      s.action(name + "_hit_a", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(name + "_a_damaged", game, 0.0F, 4.0F, mc -> mc.level.getEntity(ids[0]) instanceof LivingEntity a && a.getHealth() < hpA[0]);
      s.action(name + "_record_a_hp", game, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         LivingEntity a = (LivingEntity)p.level().getEntity(ids[0]);
         LivingEntity b = (LivingEntity)p.level().getEntity(ids[1]);
         boolean hitAOnly = a.getHealth() < hpA[0] && b.getHealth() == hpB[0];
         hpA[0] = a.getHealth();
         hpB[0] = b.getHealth();
         HageQa.result(log, name + "_initial_hit_a_only", hitAOnly, "A hp=" + hpA[0] + ", B hp=" + hpB[0] + ", shown=" + EnemyBars.shownTarget());
         return null;
      }));
      if (!sword) {
         s.waitFor(name + "_miss_idle", game, 0.0F, 5.0F, mc -> !swingActive(mc, false));
         s.action(name + "_miss_setup", game, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
            BlockPos base = baseSupplier.get();
            p.teleportTo(p.level(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5 - 1.2, Set.of(), -14.0F, 4.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         }));
         s.waitFor(
            name + "_miss_ready",
            game,
            0.05F,
            3.0F,
            mc -> {
               BlockPos base = baseSupplier.get();
               return mc.player.position().distanceTo(new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5 - 1.2)) < 0.35
                  && CloverShoulderAim.strikeAim(mc.player).targetId() == -1;
            }
         );
         s.action(name + "_miss_swing", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(name + "_miss_done", game, 0.35F, 4.0F, mc -> CloverMeleeCombo.state(mc.player).step() >= 0);
         s.action(
            name + "_miss_verify",
            game,
            0.0F,
            (mc, log) -> {
               int shown = EnemyBars.shownTarget();
               HageQa.onServer(
                  mc,
                  p -> {
                     LivingEntity b = (LivingEntity)p.level().getEntity(ids[1]);
                     HageQa.result(
                        log,
                        name + "_miss_does_not_steal_focus",
                        b.getHealth() == hpB[0] && shown != ids[1],
                        "B hp=" + b.getHealth() + " (expected " + hpB[0] + "), shownTarget=" + shown + " (B=" + ids[1] + ")"
                     );
                     return null;
                  }
               );
            }
         );
         s.waitFor(name + "_miss_recover", game, 0.0F, 5.0F, mc -> !swingActive(mc, false));
         s.action(name + "_re_stage_a", game, 0.0F, (mc, log) -> {
            steady[0] = 0;
            HageQa.onServer(mc, p -> {
               BlockPos base = baseSupplier.get();
               p.teleportTo(p.level(), base.getX() + 0.5 + stageAX, base.getY(), base.getZ() + 0.5 + stageAZ, Set.of(), stageAYaw, 6.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               return null;
            });
         });
         s.waitFor(name + "_re_aim_a", game, 0.1F, 6.0F, mc -> {
            Entity a = mc.level.getEntity(ids[0]);
            if (a == null) {
               return false;
            } else {
               ShoulderAimScenario.aimAt(mc, a.getBoundingBox().getCenter().add(0.0, 0.1, 0.0), steady);
               return CloverShoulderAim.strikeAim(mc.player).targetId() == ids[0] && EnemyBars.shownTarget() == ids[0];
            }
         });
         s.action(name + "_re_hit_a", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(name + "_re_a_damaged", game, 0.0F, 4.0F, mc -> mc.level.getEntity(ids[0]) instanceof LivingEntity a && a.getHealth() < hpA[0]);
         s.action(name + "_re_record_a", game, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
            hpA[0] = ((LivingEntity)p.level().getEntity(ids[0])).getHealth();
            return null;
         }));
      }

      s.waitFor(name + "_opener_clear", game, 0.0F, 4.0F, mc -> readyForSecondSwing(mc, sword));
      s.action(name + "_step_beside_b", game, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            BlockPos base = baseSupplier.get();
            p.teleportTo(p.level(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), offBYaw, offBPitch, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         });
         mc.player.setYRot(offBYaw);
         mc.player.yRotO = offBYaw;
         mc.player.setXRot(offBPitch);
         mc.player.xRotO = offBPitch;
      });
      s.waitFor(name + "_ready_off_b_with_a_focused", game, 0.05F, 4.0F, mc -> {
         BlockPos base = baseSupplier.get();
         Entity b = mc.level.getEntity(ids[1]);
         if (b != null && !(mc.player.position().distanceTo(new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5)) > 0.35)) {
            mc.player.setYRot(offBYaw);
            mc.player.yRotO = offBYaw;
            mc.player.setXRot(offBPitch);
            mc.player.xRotO = offBPitch;
            CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
            boolean hitNotAB = !(mc.hitResult instanceof EntityHitResult e && (e.getEntity().getId() == ids[1] || e.getEntity().getId() == ids[0]));
            return pick.targetId() == -1 && hitNotAB && EnemyBars.shownTarget() == ids[0];
         } else {
            return false;
         }
      });
      s.action(
         name + "_strike_b_off_crosshair",
         game,
         0.0F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            beforeLook[0] = mc.player.getYRot();
            beforeLook[1] = mc.player.getXRot();
            beforeLook[2] = cam.yRot();
            beforeLook[3] = cam.xRot();
            CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
            log.log(
               String.format(
                  Locale.ROOT,
                  "%s BEFORE swing: shown=%d barFocus=%d pick=%d yaw=%.2f player=%.2f/%.2f cam=%.2f/%.2f A=%d B=%d",
                  name,
                  EnemyBars.shownTarget(),
                  EnemyBars.focused(),
                  pick.targetId(),
                  pick.yaw(),
                  beforeLook[0],
                  beforeLook[1],
                  beforeLook[2],
                  beforeLook[3],
                  ids[0],
                  ids[1]
               )
            );
            KeyMapping.click(mc.options.keyAttack.getKey());
         }
      );
      s.waitFor(name + "_b_damaged", game, 0.0F, 4.0F, mc -> mc.level.getEntity(ids[1]) instanceof LivingEntity b && b.getHealth() < hpB[0]);
      s.waitFor(name + "_focus_synced_b", game, 0.0F, 1.5F, mc -> EnemyBars.shownTarget() == ids[1] && (!kitFighters || EnemyBars.focused() == ids[1]));
      s.action(
         name + "_verify_retargeted_to_b",
         game,
         0.05F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            int shown = EnemyBars.shownTarget();
            int barFocus = EnemyBars.focused();
            CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
            float dPy = Math.abs(Mth.wrapDegrees(mc.player.getYRot() - beforeLook[0]));
            float dPx = Math.abs(mc.player.getXRot() - beforeLook[1]);
            float dCy = Math.abs(Mth.wrapDegrees(cam.yRot() - beforeLook[2]));
            float dCx = Math.abs(cam.xRot() - beforeLook[3]);
            float[] afterHp = HageQa.onServer(
               mc, p -> new float[]{((LivingEntity)p.level().getEntity(ids[0])).getHealth(), ((LivingEntity)p.level().getEntity(ids[1])).getHealth()}
            );
            boolean hitOnlyB = afterHp[1] < hpB[0] && afterHp[0] == hpA[0];
            boolean cursorStillOffB = pick.targetId() == -1;
            boolean switchedToB = shown == ids[1];
            boolean noFlick = dPy < 0.05F && dPx < 0.05F && dCy < 0.05F && dCx < 0.05F;
            HageQa.result(
               log, name + "_actual_hit_b_only", hitOnlyB, "A hp=" + afterHp[0] + " (was " + hpA[0] + "), B hp=" + afterHp[1] + " (was " + hpB[0] + ")"
            );
            HageQa.result(
               log,
               name + "_focus_switches_to_b_off_crosshair",
               switchedToB && cursorStillOffB,
               "shownTarget="
                  + shown
                  + " (expected B="
                  + ids[1]
                  + ", old A="
                  + ids[0]
                  + "), directPick="
                  + pick.targetId()
                  + ", strikeYaw="
                  + String.format(Locale.ROOT, "%.2f", pick.yaw())
            );
            HageQa.result(log, name + "_no_camera_flick", noFlick, String.format(Locale.ROOT, "dPlayer=%.3f/%.3f dCam=%.3f/%.3f", dPy, dPx, dCy, dCx));
            if (kitFighters) {
               boolean bBarShown = EnemyBars.shown().stream().anyMatch(bar -> bar.entity() == ids[1] && bar.health() < 1.0);
               HageQa.result(
                  log,
                  name + "_enemy_bar_focuses_b",
                  bBarShown && barFocus == ids[1],
                  "barFocus="
                     + barFocus
                     + " (expected B="
                     + ids[1]
                     + "), bars="
                     + EnemyBars.shown().stream().map(b -> b.entity() + ":" + String.format(Locale.ROOT, "%.2f", b.health())).toList()
               );
            }

            hpB[0] = afterHp[1];
         }
      );
      s.capture(kitFighters ? "retarget_05_fighter_b_after_sword_hit" : "retarget_04_enemy_b_after_fist_hit", game, 0.05F);
      s.action(name + "_followup_click", game, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(name + "_followup_runs", game, 0.2F, 4.0F, mc -> activeTarget(mc, sword) == ids[1] || queuedTarget(mc, sword) == ids[1]);
      s.action(
         name + "_followup_verify",
         game,
         0.0F,
         (mc, log) -> {
            int accepted = activeTarget(mc, sword);
            int queued = queuedTarget(mc, sword);
            HageQa.result(
               log,
               name + "_followup_tracks_b",
               accepted == ids[1] || queued == ids[1],
               "server activeTarget=" + accepted + ", queuedTarget=" + queued + ", expected B=" + ids[1]
            );
         }
      );
      s.waitFor(name + "_recovered", game, 0.0F, 6.0F, mc -> !swingActive(mc, sword));
   }

   private static boolean readyForSecondSwing(Minecraft mc, boolean sword) {
      if (!sword) {
         return !swingActive(mc, false);
      } else {
         CloverUnrealSword.Start start = CloverUnrealSword.start(mc.player);
         return start.strike() < 0 || mc.level.getGameTime() >= start.handoffTick();
      }
   }

   private static boolean swingActive(Minecraft mc, boolean sword) {
      return sword ? CloverUnrealSword.start(mc.player).strike() >= 0 : CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime());
   }

   private static int activeTarget(Minecraft mc, boolean sword) {
      return sword ? CloverUnrealSword.start(mc.player).targetId() : CloverMeleeCombo.state(mc.player).targetId();
   }

   private static int queuedTarget(Minecraft mc, boolean sword) {
      return sword ? CloverUnrealSword.start(mc.player).queuedTargetId() : CloverMeleeCombo.state(mc.player).queuedTargetId();
   }

   private static void preparePad(ServerLevel level, BlockPos base) {
      for (int dx = -6; dx <= 6; dx++) {
         for (int dz = -6; dz <= 8; dz++) {
            level.setBlockAndUpdate(base.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState());

            for (int dy = 0; dy <= 4; dy++) {
               level.setBlockAndUpdate(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
            }
         }
      }
   }

   private static void clearPad(ServerLevel level, BlockPos base) {
      for (int dx = -6; dx <= 6; dx++) {
         for (int dz = -6; dz <= 8; dz++) {
            level.setBlockAndUpdate(base.offset(dx, -1, dz), Blocks.AIR.defaultBlockState());
         }
      }
   }

   private static void clearFixtures(ServerLevel level, BlockPos base) {
      AABB box = new AABB(base).inflate(30.0);

      for (Entity e : level.getEntities((Entity)null, box, ent -> ent.entityTags().contains("clover_qa_melee_retarget") || ent instanceof ItemEntity)) {
         e.discard();
      }
   }

   private static DrillProp spawnDummy(ServerLevel level, int spot, double x, double y, double z) {
      DrillProp dummy = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(DrillProp.Kind.DUMMY).get(), level);
      dummy.addTag("clover_qa_melee_retarget");

      try {
         Method setSpot = DrillProp.class.getDeclaredMethod("setSpot", int.class);
         setSpot.setAccessible(true);
         setSpot.invoke(dummy, spot);
      } catch (ReflectiveOperationException var10) {
         throw new IllegalStateException("Cannot set DrillProp spot", var10);
      }

      dummy.snapTo(x, y, z, 180.0F, 0.0F);
      level.addFreshEntity(dummy);
      return dummy;
   }

   private static Mob spawnEnemy(ServerPlayer p, boolean kitBoar, double x, double y, double z) {
      Mob mob;
      if (kitBoar) {
         mob = CloverNpcs.spawnBeast(p.level(), (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), new Vec3(x, y, z), 180.0F, true);
         FighterKits.attach(mob, "boar", 8, p.getUUID());
      } else {
         mob = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         mob.snapTo(x, y, z, 180.0F, 0.0F);
         p.level().addFreshEntity(mob);
      }

      mob.addTag("clover_qa_melee_retarget");
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
      mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      mob.setHealth(mob.getMaxHealth());
      return mob;
   }
}
