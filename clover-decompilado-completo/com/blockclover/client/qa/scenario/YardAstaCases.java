package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.GreatswordContacts;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverDemonSlayerRules;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.SiteGround;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class YardAstaCases {
   private static final double[] FORWARD = new double[]{2.65, 2.25, 2.37, 2.18, 2.7};
   private static final double[] LATERAL = new double[]{-0.15, 0.4, 0.24, 1.15, 1.65};
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private static final String FLANK = "asta_demon_slayer_flank_lunge";

   private YardAstaCases() {
   }

   static void add(List<YardCastCase> rows) {
      for (boolean low : List.of(false, true)) {
         for (int step = 0; step < ComboOneChain.COUNT; step++) {
            rows.add(cut(step, low));
         }

         rows.add(thrust(low));
         rows.add(slam(low));
         rows.add(flank(low));
      }
   }

   private static void draw(Minecraft mc, boolean low) throws Exception {
      health(mc, low);
      if (!CloverUnrealSword.held(mc.player)) {
         KeyMapping.click(BattleMode.slotKey(0).getKey());
      }
   }

   private static void health(Minecraft mc, boolean low) throws Exception {
      HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth() * (low ? 0.07F : 1.0F));
         return null;
      });
   }

   private static Vec3 face(Minecraft mc, int lead) {
      DrillProp disc = YardCastCase.target(mc);
      double angle = DrillRules.swing(mc.level.getGameTime() + lead, disc.spot());
      return disc.position().add(0.0, -1.125 * Math.cos(angle), -1.125 * Math.sin(angle));
   }

   private static void stand(Minecraft mc, int lead, double forward, double lateral) throws Exception {
      Vec3 where = face(mc, lead).add(-forward, 0.0, -lateral);
      HageQa.onServer(mc, p -> {
         double y = SiteGround.anchor("yard", "cast_stand").y;
         p.teleportTo(p.level(), where.x, y, where.z, Set.of(), -90.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      });
   }

   private static void east(Minecraft mc) {
      mc.player.setYRot(-90.0F);
      mc.player.yRotO = -90.0F;
      mc.player.setYHeadRot(-90.0F);
      mc.player.setXRot(0.0F);
      mc.player.xRotO = 0.0F;
   }

   private static float stairApproach(Minecraft mc, int lead) throws Exception {
      DrillProp prop = YardCastCase.target(mc);
      double x = prop.getX() - 0.94;
      double z = prop.getZ() - 2.3;
      Vec3 goal = face(mc, lead);
      float yaw = (float)(Math.toDegrees(Math.atan2(x - goal.x, goal.z - z)) - 9.0);
      HageQa.onServer(mc, p -> {
         BlockPos stair = BlockPos.containing(x, SiteGround.anchor("yard", "cast_stand").y, z);
         if (!p.level().getBlockState(stair).is(Blocks.SPRUCE_STAIRS)) {
            throw new IllegalStateException("Missing existing spruce step at " + stair);
         } else {
            p.teleportTo(p.level(), x, stair.getY() + 1, z, Set.of(), yaw - 20.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         }
      });
      return yaw;
   }

   private static void look(Minecraft mc, float desired) {
      float measured = CloverShoulderAim.strikeAim(mc.player).yaw();
      float error = Mth.wrapDegrees(desired - measured);
      float yaw = mc.player.getYRot() + Math.clamp(error, -12.0F, 12.0F);
      mc.player.setYRot(yaw);
      mc.player.yRotO = yaw;
      mc.player.setYHeadRot(yaw);
   }

   private static YardCastCase cut(int step, boolean low) {
      int[] presses = new int[step + 1];
      presses[0] = 55;
      double rate = CloverDemonSlayerRules.rate(low);

      for (int i = 1; i <= step; i++) {
         presses[i] = presses[i - 1] + (int)Math.ceil(ComboOneChain.chainTicks(i - 1) / rate) + 1;
      }

      if (step > 0) {
         presses[step] += 4;
      }

      int press = presses[step];
      int lead = (int)Math.ceil((ComboOneChain.contactFrame(step) - ComboOneChain.startFrame(step)) / (3.0 * rate));
      boolean jump = step == 0 || step == 2;
      int[] delay = new int[]{0};
      float[] approach = new float[]{-90.0F};
      long[] impact = new long[]{-1L};
      String name = (low ? "sword_strained_m1_" : "sword_m1_") + (step + 1);
      return new YardCastCase(
            "asta",
            name,
            FORWARD[step],
            press + 55 + (step == 1 ? 64 : 0),
            lead,
            (mc, elapsed) -> {
               if (step == 1 && elapsed == 0) {
                  double closest = Double.MAX_VALUE;

                  for (int d = 0; d < 64; d++) {
                     double error = Math.abs(face(mc, press + lead + 1 + d).z - (YardCastCase.target(mc).getZ() - 0.3));
                     if (error < closest) {
                        closest = error;
                        delay[0] = d;
                     }
                  }
               }

               int t = elapsed - delay[0];
               if (step == 1 && t >= press - 3) {
                  look(mc, approach[0]);
               } else {
                  east(mc);
               }

               if (t == 0 && step > 0) {
                  stand(mc, 0, 15.0, 0.0);
               }

               if (t == press - 4) {
                  if (step == 1) {
                     approach[0] = stairApproach(mc, 4 + lead + 1);
                  } else {
                     stand(mc, 4 + lead + 1, FORWARD[step], LATERAL[step]);
                  }

                  health(mc, low);
               }

               if (jump && t == press - 2) {
                  mc.options.keyJump.setDown(true);
               }

               if (jump && t == press) {
                  mc.options.keyJump.setDown(false);
               }

               for (int beat : presses) {
                  if (low && t == beat - 2) {
                     health(mc, true);
                  }

                  if (t == beat) {
                     KeyMapping.click(mc.options.keyAttack.getKey());
                  }
               }

               if (t > press && t <= press + lead + 12) {
                  CloverUnrealSword.Start stroke = CloverUnrealSword.start(mc.player);
                  if (stroke.strike() == step && stroke.strained() == low) {
                     impact[0] = stroke.strikeTick()
                        + (long)Math.ceil((ComboOneChain.contactFrame(step) - ComboOneChain.startFrame(step)) / (3.0 * stroke.rate()) - 1.0E-9);
                  }
               }
            }
         )
         .withSetup(mc -> draw(mc, low))
         .after(press)
         .confirmedBy(() -> impact[0] >= 0L)
         .impactAt(() -> impact[0]);
   }

   private static YardCastCase thrust(boolean low) {
      int[] run = new int[]{-1};
      boolean[] accepted = new boolean[]{false};
      String name = low ? "sword_strained_running_thrust" : "sword_running_thrust";
      return new YardCastCase("asta", name, 7.7, 134, 6, (mc, t) -> {
         east(mc);
         if (run[0] < 0 && t >= 45 && Math.abs(DrillRules.swing(mc.level.getGameTime() + 15L, 0)) < 0.05) {
            run[0] = t;
            stand(mc, 15, 7.46, 2.57);
            health(mc, low);
         }

         if (run[0] >= 0) {
            int age = t - run[0];
            if (age == 3) {
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
            }

            if (age == 8) {
               SwordQaInput.lunge(mc);
            }

            if (age == 16) {
               mc.options.keyUp.setDown(false);
               mc.options.keySprint.setDown(false);
            }

            CloverUnrealSword.Start stroke = CloverUnrealSword.start(mc.player);
            if (age > 8) {
               accepted[0] |= stroke.runAttack() && stroke.strained() == low;
            }
         }
      }).withSetup(mc -> draw(mc, low)).after(45).confirmedBy(() -> accepted[0]);
   }

   private static YardCastCase slam(boolean low) {
      boolean[] accepted = new boolean[]{false};
      return new YardCastCase("asta", "asta_demon_slayer_leap_slam" + (low ? "_strained" : ""), 3.55, 128, 32, (mc, t) -> {
         east(mc);
         if (t == 48) {
            stand(mc, 37, 3.53, 0.61);
            health(mc, low);
         }

         if (t == 54) {
            HageQa.castPage(mc, "asta_demon_slayer_leap_slam");
         }

         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (t >= 54 && cast != null && cast.moveId().equals("asta_demon_slayer_leap_slam")) {
            accepted[0] |= CloverDemonSlayerRpg.active(mc.player) == low;
         }
      }).withSetup(mc -> draw(mc, low)).after(54).confirmedBy(() -> accepted[0]);
   }

   private static YardCastCase flank(boolean low) {
      int[] target = new int[]{-1};
      Vec3[] before = new Vec3[]{Vec3.ZERO};
      boolean[] accepted = new boolean[]{false};
      boolean[] moved = new boolean[]{false};
      return new YardCastCase("asta", "asta_demon_slayer_flank_lunge" + (low ? "_strained" : ""), 5.0, 112, 0, (mc, t) -> {
         Entity body = mc.level.getEntity(target[0]);
         if (body != null && t < 65) {
            ShoulderAimScenario.aimAt(mc, body.getBoundingBox().getCenter(), new int[1]);
         }

         if (t == 48) {
            health(mc, low);
         }

         if (t == 54) {
            before[0] = mc.player.position();
            HageQa.castPage(mc, "asta_demon_slayer_flank_lunge");
         }

         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (t >= 54 && cast != null && "asta_demon_slayer_flank_lunge".equals(cast.moveId())) {
            accepted[0] |= CloverDemonSlayerRpg.active(mc.player) == low;
         }

         if (t > 54 && mc.player.position().distanceTo(before[0]) > 1.0) {
            moved[0] = true;
         }

         if (t == 108) {
            HageQa.onServer(mc, p -> {
               Entity mob = p.level().getEntity(target[0]);
               if (mob != null) {
                  mob.discard();
               }

               return null;
            });
         }
      }).withSetup(mc -> {
         draw(mc, low);
         Vec3 spot = face(mc, 0);
         target[0] = HageQa.onServer(mc, p -> {
            Cow mob = (Cow)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
            if (mob == null) {
               throw new IllegalStateException("Missing flank sparring partner");
            } else {
               mob.setNoAi(true);
               mob.snapTo(spot.x - 1.0, p.getY(), spot.z - 1.0, 90.0F, 0.0F);
               p.level().addFreshEntity(mob);
               return mob.getId();
            }
         });
      }).withoutCredit().confirmedBy(() -> accepted[0] && moved[0]);
   }

   static void trace(ServerPlayer p, DrillProp disc, long now, List<Map<String, Object>> samples) {
      CloverCastService.Running cast = CloverCastService.casting(p);
      if (cast != null && (now == cast.startTick() || now == cast.impactTick()) && samples.size() < 90) {
         samples.add(
            Map.of(
               "tick",
               now,
               "page",
               cast.moveId(),
               "start",
               cast.startTick(),
               "impact",
               cast.impactTick(),
               "strained",
               CloverDemonSlayerRpg.active(p),
               "held",
               CloverUnrealSword.held(p),
               "feet",
               xyz(p.position()),
               "disc",
               xyz(disc.getBoundingBox().getCenter())
            )
         );
      }

      CloverUnrealSword.Start st = CloverUnrealSword.start(p);
      if (st.strike() >= 0 && st.strikeTick() >= 0L && samples.size() < 90) {
         int first = GreatswordCues.firstFrame(st.strike());
         int frame = first + (int)Math.floor(st.sourceAge(now) * 3.0);
         int hit = GreatswordCues.strike(st.strike()).hit().frame();
         if (frame >= (st.runAttack() ? 13 : hit - 4) && frame <= hit + 3) {
            GreatswordContacts.Blade blade = GreatswordContacts.blade(p, st, Math.min(frame, hit));
            samples.add(
               Map.of(
                  "tick",
                  now,
                  "strike",
                  st.strike() + 1,
                  "start",
                  st.strikeTick(),
                  "frame",
                  frame,
                  "yaw",
                  st.yaw(),
                  "strained",
                  st.strained(),
                  "feet",
                  xyz(p.position()),
                  "steelBase",
                  xyz(blade.start()),
                  "steelTip",
                  xyz(blade.end()),
                  "disc",
                  xyz(disc.getBoundingBox().getCenter())
               )
            );
         }
      }
   }

   private static List<Double> xyz(Vec3 p) {
      return List.of(p.x, p.y, p.z);
   }
}
