package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class CombatCameraFlickScenario {
   private static final float ZERO_INPUT_TOLERANCE_DEG = 0.05F;

   private CombatCameraFlickScenario() {
   }

   static void addProbes(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier) {
      CloverClientConfig.Framing[] savedFraming = new CloverClientConfig.Framing[]{CloverClientConfig.Framing.DEFAULTS};
      CloverPlayerGrimoire[] savedBooks = new CloverPlayerGrimoire[]{null};
      ItemStack[] savedHand = new ItemStack[]{ItemStack.EMPTY};
      Difficulty[] savedDiff = new Difficulty[]{Difficulty.PEACEFUL};
      GameType[] savedMode = new GameType[]{GameType.SURVIVAL};
      s.action("flick_stage", game, 0.3F, (mc, log) -> {
         savedFraming[0] = CloverClientConfig.savedFraming();
         CloverClientConfig.saveFraming(CloverClientConfig.Framing.DEFAULTS);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            savedBooks[0] = CloverPlayerGrimoire.of(p);
            savedHand[0] = p.getMainHandItem().copy();
            savedDiff[0] = p.level().getServer().getWorldData().getDifficulty();
            savedMode[0] = p.gameMode();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setInvulnerable(true);
            return null;
         });
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor("flick_battle_on", game, 0.2F, 5.0F, mc -> BattleMode.on() && !mc.player.isCreative());
      probeCrossing(s, game, baseSupplier, "cross_right_free", false, false, false, false);
      probeCrossing(s, game, baseSupplier, "cross_left_free", true, false, false, false);
      probeCrossing(s, game, baseSupplier, "m1_fists_moving_right", false, true, false, true);
      probeCrossing(s, game, baseSupplier, "m1_fists_moving_left", true, true, false, true);
      probeMultiAndLoss(s, game, baseSupplier);
      s.action("flick_bind_asta", game, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPages.qaOpenAll(p);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
         return null;
      }));
      s.waitFor("flick_unlock_clear", game, 0.2F, 30.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.action("flick_draw_sword", game, 0.15F, (mc, log) -> {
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
      s.waitFor("flick_sword_ready", game, 0.2F, 8.0F, mc -> CloverUnrealSword.held(mc.player));
      probeCrossing(s, game, baseSupplier, "m1_sword_moving_right", false, true, true, true);
      probeAiEnemyRush(s, game, baseSupplier, "ai_enemy_rush_right", false);
      probeAiEnemyRush(s, game, baseSupplier, "ai_enemy_rush_left", true);
      probeManualLookDuringAttack(s, game, baseSupplier, "manual_look_right", false);
      probeManualLookDuringAttack(s, game, baseSupplier, "manual_look_left", true);
      s.action("flick_restore", game, 0.3F, (mc, log) -> {
         mc.options.keyUp.setDown(false);
         CloverClientConfig.saveFraming(savedFraming[0]);
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            p.setInvulnerable(false);
            if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            p.level().getServer().setDifficulty(savedDiff[0], true);
            if (savedBooks[0] != null) {
               p.setData(CloverAttachments.BOUND_GRIMOIRES, savedBooks[0]);
            }

            p.setItemInHand(InteractionHand.MAIN_HAND, savedHand[0]);
            p.setGameMode(savedMode[0]);
            return null;
         });
         ClientAudit.Script.runCommand(mc, "kill @e[type=minecraft:husk]");
      });
   }

   private static void probeCrossing(
      ClientAudit.Script s,
      Class<?> game,
      Supplier<BlockPos> baseSupplier,
      String name,
      boolean leftShoulder,
      boolean attack,
      boolean sword,
      boolean withCurbAndWalk
   ) {
      List<CombatCameraFlickScenario.Sample> trace = new ArrayList<>();
      int[] entityId = new int[]{-1};
      float[] startRot = new float[]{0.0F, 8.0F, 0.0F, 0.0F};
      int[] tickCounter = new int[]{0};
      int[] hitsLanded = new int[]{0};
      s.action(name + "_setup", game, 0.2F, (mc, log) -> {
         trace.clear();
         tickCounter[0] = 0;
         hitsLanded[0] = 0;
         mc.options.keyUp.setDown(false);
         CloverClientConfig.saveFraming(new CloverClientConfig.Framing(4.5, leftShoulder ? -1.5 : 1.5, 0.0));
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         BlockPos base = baseSupplier.get();
         entityId[0] = HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();

            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-5, 0, -4), base.offset(5, 4, 14))) {
               level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }

            for (Husk e : level.getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(32.0))) {
               e.discard();
            }

            if (withCurbAndWalk) {
               int cx = base.getX() + (leftShoulder ? 1 : -1);
               level.setBlockAndUpdate(new BlockPos(cx, base.getY(), base.getZ() + 2), Blocks.STONE.defaultBlockState());
            }

            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 8.0F, true);
            Husk husk = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            husk.setNoAi(true);
            husk.setSilent(true);
            husk.setHealth(husk.getMaxHealth());
            double startX = base.getX() + 0.5 + (leftShoulder ? 1.5 : -1.5);
            husk.snapTo(startX, base.getY(), base.getZ() + 2.3, 180.0F, 0.0F);
            level.addFreshEntity(husk);
            return husk.getId();
         });
         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         mc.player.yRotO = 0.0F;
         mc.player.xRotO = 8.0F;
      });
      int[] settle = new int[]{0};
      s.waitFor(name + "_settled", game, 0.2F, 4.0F, mc -> {
         if (++settle[0] < 6) {
            return false;
         } else {
            Camera cam = mc.gameRenderer.mainCamera();
            startRot[0] = mc.player.getYRot();
            startRot[1] = mc.player.getXRot();
            startRot[2] = cam.yRot();
            startRot[3] = cam.xRot();
            return CloverFollowCamera.owns(cam);
         }
      });
      if (name.equals("m1_sword_moving_right")) {
         s.capture("combat_flick_01_before_crossing", game, 0.05F);
      }

      s.waitFor(name + "_run", game, 0.05F, 8.0F, mc -> {
         int t = (int)(tickCounter[0]++);
         BlockPos base = baseSupplier.get();
         double u = (double)t / 54.0;
         double sideSign = leftShoulder ? 1.0 : -1.0;
         double ex = base.getX() + 0.5 + sideSign * (1.5 - 2.6 * u);
         double ez = base.getZ() + 0.5 + (1.8 - 1.3 * Math.sin(u * Math.PI));
         float[] srvData = new float[]{Float.NaN, Float.NaN, -1.0F};

         try {
            srvData = HageQa.onServer(mc, p -> {
               Entity e = p.level().getEntity(entityId[0]);
               if (e instanceof Husk h && h.isAlive()) {
                  if (h.getHealth() < h.getMaxHealth() - 0.1F) {
                     hitsLanded[0]++;
                     h.setHealth(h.getMaxHealth());
                  }

                  h.setPos(ex, base.getY(), ez);
                  h.setDeltaMovement(Vec3.ZERO);
               }

               float hp = e instanceof Husk h ? h.getHealth() : -1.0F;
               return new float[]{p.getYRot(), p.getXRot(), hp};
            });
         } catch (Exception var22) {
         }

         if (attack && (t == true || t == 7 || t == 13 || t == 19 || t == 25 || t == 31 || t == 37 || t == 43)) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         if (withCurbAndWalk) {
            mc.options.keyUp.setDown(t >= 10 && t <= 42);
         }

         trace.add(recordSample(mc, t, srvData[0], srvData[1], srvData[2], sword));
         return t >= 54;
      });
      if (name.equals("m1_sword_moving_right")) {
         s.capture("combat_flick_02_after_crossing_m1", game, 0.05F);
      }

      s.action(name + "_analyze", game, 0.1F, (mc, log) -> {
         mc.options.keyUp.setDown(false);
         analyzeZeroInputTrace(log, name, startRot, trace, attack, hitsLanded[0]);
      });
   }

   private static void probeMultiAndLoss(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier) {
      List<CombatCameraFlickScenario.Sample> trace = new ArrayList<>();
      int[] ids = new int[]{-1, -1};
      float[] startRot = new float[]{0.0F, 8.0F, 0.0F, 0.0F};
      int[] tickCounter = new int[]{0};
      int[] hitsLanded = new int[]{0};
      s.action("multi_loss_setup", game, 0.2F, (mc, log) -> {
         trace.clear();
         tickCounter[0] = 0;
         hitsLanded[0] = 0;
         mc.options.keyUp.setDown(false);
         CloverClientConfig.saveFraming(CloverClientConfig.Framing.DEFAULTS);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         BlockPos base = baseSupplier.get();
         int[] created = HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();

            for (Husk e : level.getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(32.0))) {
               e.discard();
            }

            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 8.0F, true);
            Husk a = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            a.setNoAi(true);
            a.setSilent(true);
            a.snapTo(base.getX() - 0.95, base.getY(), base.getZ() + 2.3, 180.0F, 0.0F);
            level.addFreshEntity(a);
            Husk b = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            b.setNoAi(true);
            b.setSilent(true);
            b.snapTo(base.getX() + 1.6, base.getY(), base.getZ() + 2.1, 180.0F, 0.0F);
            level.addFreshEntity(b);
            return new int[]{a.getId(), b.getId()};
         });
         ids[0] = created[0];
         ids[1] = created[1];
         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         mc.player.yRotO = 0.0F;
         mc.player.xRotO = 8.0F;
      });
      int[] settle = new int[]{0};
      s.waitFor("multi_loss_settled", game, 0.2F, 4.0F, mc -> {
         if (++settle[0] < 6) {
            return false;
         } else {
            Camera cam = mc.gameRenderer.mainCamera();
            startRot[0] = mc.player.getYRot();
            startRot[1] = mc.player.getXRot();
            startRot[2] = cam.yRot();
            startRot[3] = cam.xRot();
            return CloverFollowCamera.owns(cam);
         }
      });
      s.waitFor("multi_loss_run", game, 0.05F, 8.0F, mc -> {
         int t = (int)(tickCounter[0]++);
         BlockPos base = baseSupplier.get();
         float[] srvData = new float[]{Float.NaN, Float.NaN, -1.0F};

         try {
            srvData = HageQa.onServer(mc, p -> {
               Entity ea = p.level().getEntity(ids[0]);
               Entity eb = p.level().getEntity(ids[1]);
               double u = t / 44.0;
               if (ea instanceof Husk ha && ha.isAlive()) {
                  if (ha.getHealth() < ha.getMaxHealth() - 0.1F) {
                     hitsLanded[0]++;
                     ha.setHealth(ha.getMaxHealth());
                  }

                  if (t == 22) {
                     ha.discard();
                  } else {
                     ha.setPos(base.getX() - 0.95 + 1.5 * u, base.getY(), base.getZ() + 2.3 - 0.8 * u);
                  }
               }

               if (eb instanceof Husk hb && hb.isAlive()) {
                  if (hb.getHealth() < hb.getMaxHealth() - 0.1F) {
                     hitsLanded[0]++;
                     hb.setHealth(hb.getMaxHealth());
                  }

                  hb.setPos(base.getX() + 1.6 - 2.6 * u, base.getY(), base.getZ() + 2.1 - 0.5 * Math.sin(u * Math.PI));
               }

               return new float[]{p.getYRot(), p.getXRot(), eb instanceof Husk hb ? hb.getHealth() : -1.0F};
            });
         } catch (Exception var10) {
         }

         if (t == true || t == 7 || t == 13 || t == 19 || t == 25 || t == 31 || t == 37) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         mc.options.keyUp.setDown(t >= 12 && t <= 36);
         trace.add(recordSample(mc, t, srvData[0], srvData[1], srvData[2], false));
         return t >= 44;
      });
      s.action("multi_loss_analyze", game, 0.1F, (mc, log) -> {
         mc.options.keyUp.setDown(false);
         analyzeZeroInputTrace(log, "multi_targets_and_loss", startRot, trace, true, hitsLanded[0]);
      });
   }

   private static void probeAiEnemyRush(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier, String name, boolean leftShoulder) {
      List<CombatCameraFlickScenario.Sample> trace = new ArrayList<>();
      int[] entityId = new int[]{-1};
      float[] startRot = new float[]{0.0F, 8.0F, 0.0F, 0.0F};
      int[] tickCounter = new int[]{0};
      int[] hitsLanded = new int[]{0};
      s.action(name + "_setup", game, 0.2F, (mc, log) -> {
         trace.clear();
         tickCounter[0] = 0;
         hitsLanded[0] = 0;
         mc.options.keyUp.setDown(false);
         CloverClientConfig.saveFraming(new CloverClientConfig.Framing(4.5, leftShoulder ? -1.5 : 1.5, 0.0));
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         BlockPos base = baseSupplier.get();
         entityId[0] = HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();

            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-5, 0, -4), base.offset(5, 4, 14))) {
               level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }

            for (Husk e : level.getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(32.0))) {
               e.discard();
            }

            for (int dx = -2; dx <= 2; dx++) {
               level.setBlockAndUpdate(new BlockPos(base.getX() + dx, base.getY(), base.getZ() + 4), Blocks.STONE.defaultBlockState());
               level.setBlockAndUpdate(new BlockPos(base.getX() + dx, base.getY() + 1, base.getZ() + 4), Blocks.STONE.defaultBlockState());
            }

            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 8.0F, true);
            Husk h = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            h.setNoAi(false);
            h.setSilent(true);
            double hx = base.getX() + 0.5 + (leftShoulder ? 1.35 : -1.35);
            h.snapTo(hx, base.getY(), base.getZ() + 2.55, 180.0F, 0.0F);
            h.setTarget(p);
            level.addFreshEntity(h);
            return h.getId();
         });
         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         mc.player.yRotO = 0.0F;
         mc.player.xRotO = 8.0F;
      });
      int[] settle = new int[]{0};
      s.waitFor(name + "_settled", game, 0.2F, 4.0F, mc -> {
         if (++settle[0] < 5) {
            return false;
         } else {
            Camera cam = mc.gameRenderer.mainCamera();
            startRot[0] = mc.player.getYRot();
            startRot[1] = mc.player.getXRot();
            startRot[2] = cam.yRot();
            startRot[3] = cam.xRot();
            return CloverFollowCamera.owns(cam);
         }
      });
      s.waitFor(name + "_phase1", game, 0.05F, 6.0F, mc -> {
         int t = (int)(tickCounter[0]++);
         stepAiRushTick(mc, entityId[0], hitsLanded, trace, t);
         return t >= 23;
      });
      if (!leftShoulder) {
         s.capture("combat_flick_03_right_after_correction", game, 0.0F);
      } else {
         s.capture("combat_flick_04_left_after_correction", game, 0.0F);
      }

      s.waitFor(name + "_phase2", game, 0.05F, 6.0F, mc -> {
         int t = (int)(tickCounter[0]++);
         stepAiRushTick(mc, entityId[0], hitsLanded, trace, t);
         return t >= 48;
      });
      s.action(
         name + "_analyze",
         game,
         0.1F,
         (mc, log) -> {
            mc.options.keyUp.setDown(false);
            analyzeZeroInputTrace(log, name, startRot, trace, true, hitsLanded[0]);
            float srvAfter = Float.NaN;

            for (CombatCameraFlickScenario.Sample smp : trace) {
               if (smp.tick() == 22) {
                  srvAfter = smp.serverYaw();
               }
            }

            boolean stayedConverged = !Float.isNaN(srvAfter) && Math.abs(Mth.wrapDegrees(srvAfter - startRot[0])) > 10.0F;
            HageQa.result(
               log,
               name + "_server_aim_continuous_across_correction",
               stayedConverged,
               String.format(Locale.ROOT, "t22 srvYaw=%.2f (start=%.2f) hits=%d", srvAfter, startRot[0], hitsLanded[0])
            );
         }
      );
   }

   private static void stepAiRushTick(Minecraft mc, int entityId, int[] hitsLanded, List<CombatCameraFlickScenario.Sample> trace, int t) {
      float[] srvData = new float[]{Float.NaN, Float.NaN, -1.0F};

      try {
         srvData = HageQa.onServer(mc, p -> {
            Entity e = p.level().getEntity(entityId);
            if (e instanceof Husk h && h.isAlive()) {
               h.setTarget(p);
               if (h.getHealth() < h.getMaxHealth() - 0.1F) {
                  hitsLanded[0]++;
                  h.setHealth(h.getMaxHealth());
               }
            }

            if (t == 20) {
               p.setPos(p.getX() + 0.45, p.getY(), p.getZ() + 0.45);
            }

            return new float[]{p.getYRot(), p.getXRot(), e instanceof Husk hx ? hx.getHealth() : -1.0F};
         });
      } catch (Exception var7) {
      }

      if (t == 2 || t == 8 || t == 14 || t == 20 || t == 26 || t == 32 || t == 38) {
         KeyMapping.click(mc.options.keyAttack.getKey());
      }

      mc.options.keyUp.setDown(t >= 6 && t <= 42);
      trace.add(recordSample(mc, t, srvData[0], srvData[1], srvData[2], CloverUnrealSword.held(mc.player)));
   }

   private static void probeManualLookDuringAttack(ClientAudit.Script s, Class<?> game, Supplier<BlockPos> baseSupplier, String name, boolean leftShoulder) {
      int[] entityId = new int[]{-1};
      int[] tickCounter = new int[]{0};
      float[] expectedYaw = new float[]{0.0F};
      float[] maxErr = new float[]{0.0F};
      float[] totalTurn = new float[]{0.0F};
      s.action(name + "_setup", game, 0.2F, (mc, log) -> {
         tickCounter[0] = 0;
         maxErr[0] = 0.0F;
         totalTurn[0] = 0.0F;
         mc.options.keyUp.setDown(false);
         CloverClientConfig.saveFraming(new CloverClientConfig.Framing(4.5, leftShoulder ? -1.5 : 1.5, 0.0));
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         BlockPos base = baseSupplier.get();
         entityId[0] = HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();

            for (Husk e : level.getEntitiesOfClass(Husk.class, p.getBoundingBox().inflate(32.0))) {
               e.discard();
            }

            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 8.0F, true);
            Husk h = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            h.setNoAi(false);
            h.setSilent(true);
            h.snapTo(base.getX() + 0.5 + (leftShoulder ? 1.35 : -1.35), base.getY(), base.getZ() + 2.35, 180.0F, 0.0F);
            h.setTarget(p);
            level.addFreshEntity(h);
            return h.getId();
         });
         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         mc.player.yRotO = 0.0F;
         mc.player.xRotO = 8.0F;
         expectedYaw[0] = 0.0F;
      });
      int[] settle = new int[]{0};
      s.waitFor(name + "_settled", game, 0.2F, 4.0F, mc -> {
         if (++settle[0] < 5) {
            return false;
         } else {
            expectedYaw[0] = mc.player.getYRot();
            return CloverFollowCamera.owns(mc.gameRenderer.mainCamera());
         }
      });
      s.waitFor(name + "_run", game, 0.05F, 6.0F, mc -> {
         int t = (int)(tickCounter[0]++);
         if (t == true || t == 7 || t == 13 || t == 19) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         if (t == 12) {
            try {
               HageQa.onServer(mc, p -> {
                  p.setPos(p.getX() + 0.45, p.getY(), p.getZ() + 0.45);
                  return null;
               });
            } catch (Exception var8x) {
            }
         }

         float before = mc.player.getYRot();
         float errBeforeTurn = Math.abs(Mth.wrapDegrees(before - expectedYaw[0]));
         maxErr[0] = Math.max(maxErr[0], errBeforeTurn);
         mc.player.turn(20.0, 0.0);
         expectedYaw[0] = mc.player.getYRot();
         totalTurn[0] += Mth.wrapDegrees(expectedYaw[0] - before);
         return t >= 24;
      });
      s.action(
         name + "_check",
         game,
         0.1F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            float camOff = Math.abs(Mth.wrapDegrees(cam.yRot() - mc.player.getYRot()));
            boolean ok = maxErr[0] < 0.1F && Math.abs(totalTurn[0] - 75.0F) < 2.0F && camOff < 0.5F;
            HageQa.result(
               log,
               name + "_manual_look_free",
               ok,
               String.format(Locale.ROOT, "maxUnexpectedErr=%.3fdeg totalTurn=%.2fdeg camOff=%.3fdeg", maxErr[0], totalTurn[0], camOff)
            );
         }
      );
   }

   private static CombatCameraFlickScenario.Sample recordSample(Minecraft mc, int tick, float srvYaw, float srvPitch, float hp, boolean sword) {
      LocalPlayer p = mc.player;
      Camera cam = mc.gameRenderer.mainCamera();
      int targetId = sword ? CloverUnrealSword.start(p).targetId() : CloverMeleeCombo.state(p).targetId();
      return new CombatCameraFlickScenario.Sample(
         tick,
         cam.yRot(),
         cam.xRot(),
         p.getYRot(),
         p.getXRot(),
         p.yHeadRot,
         p.yBodyRot,
         srvYaw,
         srvPitch,
         cam.position().x,
         cam.position().y,
         cam.position().z,
         p.getX(),
         p.getZ(),
         targetId,
         hp
      );
   }

   private static void analyzeZeroInputTrace(
      ClientAudit.Script log, String name, float[] startRot, List<CombatCameraFlickScenario.Sample> trace, boolean expectServerTrack, int hitsLanded
   ) {
      float maxPlayerYawDrift = 0.0F;
      float maxPlayerPitchDrift = 0.0F;
      float maxCamYawDrift = 0.0F;
      float maxCamPitchDrift = 0.0F;
      float maxPlayerYawStep = 0.0F;
      float maxCamYawStep = 0.0F;
      float maxServerYawDiv = 0.0F;
      float maxHeadDiv = 0.0F;
      int flickTick = -1;
      String flickDetail = "";
      int engagedTicks = 0;

      for (int i = 0; i < trace.size(); i++) {
         CombatCameraFlickScenario.Sample c = trace.get(i);
         float pyDrift = Math.abs(Mth.wrapDegrees(c.playerYaw() - startRot[0]));
         float pxDrift = Math.abs(c.playerPitch() - startRot[1]);
         float cyDrift = Math.abs(Mth.wrapDegrees(c.camYaw() - startRot[2]));
         float cxDrift = Math.abs(c.camPitch() - startRot[3]);
         maxPlayerYawDrift = Math.max(maxPlayerYawDrift, pyDrift);
         maxPlayerPitchDrift = Math.max(maxPlayerPitchDrift, pxDrift);
         maxCamYawDrift = Math.max(maxCamYawDrift, cyDrift);
         maxCamPitchDrift = Math.max(maxCamPitchDrift, cxDrift);
         if (!Float.isNaN(c.serverYaw())) {
            maxServerYawDiv = Math.max(maxServerYawDiv, Math.abs(Mth.wrapDegrees(c.serverYaw() - startRot[0])));
         }

         maxHeadDiv = Math.max(maxHeadDiv, Math.abs(Mth.wrapDegrees(c.headYaw() - startRot[0])));
         if (c.strikeTarget() >= 0) {
            engagedTicks++;
         }

         if (i > 0) {
            CombatCameraFlickScenario.Sample prev = trace.get(i - 1);
            float pyStep = Math.abs(Mth.wrapDegrees(c.playerYaw() - prev.playerYaw()));
            float cyStep = Math.abs(Mth.wrapDegrees(c.camYaw() - prev.camYaw()));
            maxPlayerYawStep = Math.max(maxPlayerYawStep, pyStep);
            maxCamYawStep = Math.max(maxCamYawStep, cyStep);
            if (flickTick < 0 && (pyDrift > 0.05F || cyDrift > 0.05F || pxDrift > 0.05F || cxDrift > 0.05F)) {
               flickTick = c.tick();
               flickDetail = String.format(
                  Locale.ROOT,
                  "t=%d prev(p=%.2f/%.2f cam=%.2f/%.2f) -> now(p=%.2f/%.2f cam=%.2f/%.2f srv=%.2f/%.2f head=%.1f body=%.1f tgt=%d)",
                  c.tick(),
                  prev.playerYaw(),
                  prev.playerPitch(),
                  prev.camYaw(),
                  prev.camPitch(),
                  c.playerYaw(),
                  c.playerPitch(),
                  c.camYaw(),
                  c.camPitch(),
                  c.serverYaw(),
                  c.serverPitch(),
                  c.headYaw(),
                  c.bodyYaw(),
                  c.strikeTarget()
               );
            }
         }
      }

      StringBuilder sb = new StringBuilder(name).append(" trace:");

      for (CombatCameraFlickScenario.Sample cx : trace) {
         if (cx.tick() % 5 == 0 || cx.tick() >= 19 && cx.tick() <= 23 || cx.tick() == flickTick) {
            sb.append(
               String.format(
                  Locale.ROOT,
                  " [t%d p=%.2f/%.2f cam=%.2f/%.2f srv=%.1f head=%.1f body=%.1f tgt=%d]",
                  cx.tick(),
                  cx.playerYaw(),
                  cx.playerPitch(),
                  cx.camYaw(),
                  cx.camPitch(),
                  cx.serverYaw(),
                  cx.headYaw(),
                  cx.bodyYaw(),
                  cx.strikeTarget()
               )
            );
         }
      }

      log.log(sb.toString());
      boolean noFlick = maxPlayerYawDrift <= 0.05F && maxPlayerPitchDrift <= 0.05F && maxCamYawDrift <= 0.05F && maxCamPitchDrift <= 0.05F;
      HageQa.result(
         log,
         name + "_no_camera_flick",
         noFlick,
         String.format(
            Locale.ROOT,
            "maxPDrift=%.3f/%.3f maxCamDrift=%.3f/%.3f maxStep=%.3f/%.3f srvDiv=%.1f headDiv=%.1f engaged=%d hits=%d %s",
            maxPlayerYawDrift,
            maxPlayerPitchDrift,
            maxCamYawDrift,
            maxCamPitchDrift,
            maxPlayerYawStep,
            maxCamYawStep,
            maxServerYawDiv,
            maxHeadDiv,
            engagedTicks,
            hitsLanded,
            flickTick >= 0 ? "FIRST_FLICK=" + flickDetail : "steady"
         )
      );
      if (expectServerTrack) {
         HageQa.result(
            log,
            name + "_preserves_hit_tracking",
            maxServerYawDiv > 8.0F && (engagedTicks > 0 || hitsLanded > 0),
            String.format(Locale.ROOT, "srvDiv=%.1f headDiv=%.1f engagedTicks=%d hits=%d", maxServerYawDiv, maxHeadDiv, engagedTicks, hitsLanded)
         );
      }
   }

   private record Sample(
      int tick,
      float camYaw,
      float camPitch,
      float playerYaw,
      float playerPitch,
      float headYaw,
      float bodyYaw,
      float serverYaw,
      float serverPitch,
      double camX,
      double camY,
      double camZ,
      double px,
      double pz,
      int strikeTarget,
      float hp
   ) {
   }
}
