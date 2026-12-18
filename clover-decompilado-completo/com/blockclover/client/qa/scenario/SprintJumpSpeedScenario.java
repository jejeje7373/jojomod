package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.neoforged.neoforge.common.NeoForge;

public final class SprintJumpSpeedScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = -400;
   private static final int Z = -200;
   private static final int WALK = 20;
   private static final int SPRINT = 120;
   private static final int HOP = 240;
   private static final int END = 420;
   private static final double VANILLA_WALK = 4.317;
   private static final double VANILLA_SPRINT = 5.612;
   private static final double VANILLA_HOP = 7.125;
   private static final double VANILLA_APEX = 1.2522;
   private final Map<Long, SprintJumpSpeedScenario.Sample> client = new ConcurrentHashMap<>();
   private final Map<Long, SprintJumpSpeedScenario.Sample> server = new ConcurrentHashMap<>();
   private volatile long t0 = Long.MIN_VALUE;
   private volatile double groundY;
   private boolean savedToggle;

   @Override
   public String description() {
      return "Walk, sprint and sprint-jump speeds from held keys on flat ground, client and server (D-184)";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("respawn_if_needed", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      script.action("stage_flat_straight", GAME, 0.2F, this::prepare);
      script.waitForTicks("grounded", GAME, 0.0F, 100, 20.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getZ() - -199.5) < 0.1);
      script.action("start_input", GAME, 0.0F, (mc, a) -> this.t0 = mc.level.getGameTime() + 10L);
      script.waitForTicks("run_finished", GAME, 0.0F, 460, 60.0F, mc -> this.t0 != Long.MIN_VALUE && mc.level.getGameTime() > this.t0 + 420L + 5L);
      script.action("measure", GAME, 0.0F, this::measure);
      script.done(GAME, 0.2F);
   }

   private void prepare(Minecraft mc, ClientAudit.Script script) throws Exception {
      this.savedToggle = (Boolean)mc.options.toggleSprint().get();
      mc.options.toggleSprint().set(false);
      HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.removeAllEffects();
         p.getFoodData().setFoodLevel(20);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
         ServerLevel level = p.level().getServer().overworld();
         this.groundY = level.getChunk(-25, -13).getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 0, 8) + 1;
         return p.teleportTo(level, -399.5, this.groundY, -199.5, Set.of(), 0.0F, 0.0F, true);
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (mc.player != null && mc.level != null && this.t0 != Long.MIN_VALUE) {
            long t = mc.level.getGameTime() - this.t0;
            mc.player.setYRot(0.0F);
            mc.player.setXRot(0.0F);
            mc.options.keyUp.setDown(t >= 20L && t < 420L);
            mc.options.keySprint.setDown(t >= 120L && t < 420L);
            mc.options.keyJump.setDown(t >= 240L && t < 420L);
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               if (mc.player != null && mc.level != null && this.t0 != Long.MIN_VALUE) {
                  LocalPlayer p = mc.player;
                  this.client
                     .put(
                        mc.level.getGameTime() - this.t0,
                        new SprintJumpSpeedScenario.Sample(p.getX(), p.getY(), p.getZ(), p.onGround(), p.isSprinting(), p.horizontalCollision)
                     );
               }
            }
         );
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               if (e.getEntity() instanceof ServerPlayer p && this.t0 != Long.MIN_VALUE) {
                  this.server
                     .put(
                        p.level().getGameTime() - this.t0,
                        new SprintJumpSpeedScenario.Sample(p.getX(), p.getY(), p.getZ(), p.onGround(), p.isSprinting(), p.horizontalCollision)
                     );
               }
            }
         );
   }

   private static double speed(Map<Long, SprintJumpSpeedScenario.Sample> s, long a, long b) {
      SprintJumpSpeedScenario.Sample from = s.get(a);
      SprintJumpSpeedScenario.Sample to = s.get(b);
      return from != null && to != null && b > a ? Math.hypot(to.x - from.x, to.z - from.z) / (b - a) * 20.0 : Double.NaN;
   }

   private static double hopSpeed(Map<Long, SprintJumpSpeedScenario.Sample> s, long[] window) {
      long first = -1L;
      long last = -1L;

      for (long t = 300L; t < 418L; t++) {
         SprintJumpSpeedScenario.Sample was = s.get(t - 1L);
         SprintJumpSpeedScenario.Sample now = s.get(t);
         if (was != null && now != null && was.ground && !now.ground) {
            if (first < 0L) {
               first = t;
            }

            last = t;
         }
      }

      window[0] = first;
      window[1] = last;
      return first >= 0L && last > first ? speed(s, first, last) : Double.NaN;
   }

   private void measure(Minecraft mc, ClientAudit.Script script) {
      mc.options.keyUp.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.options.toggleSprint().set(this.savedToggle);
      long[] cw = new long[2];
      long[] sw = new long[2];
      double walkC = speed(this.client, 70L, 120L);
      double walkS = speed(this.server, 70L, 120L);
      double sprintC = speed(this.client, 170L, 240L);
      double sprintS = speed(this.server, 170L, 240L);
      double hopC = hopSpeed(this.client, cw);
      double hopS = hopSpeed(this.server, sw);
      double apex = 0.0;
      boolean sprinting = true;
      boolean collided = false;

      for (long t = 170L; t < 420L; t++) {
         SprintJumpSpeedScenario.Sample c = this.client.get(t);
         if (c != null) {
            if (t >= 300L) {
               apex = Math.max(apex, c.y - this.groundY);
            }

            sprinting &= c.sprinting;
            collided |= c.collided;
         }
      }

      script.log(
         String.format(
            Locale.ROOT,
            "speeds b/s: walk client %.3f server %.3f | sprint client %.3f server %.3f | sprint-jump client %.3f (ticks %d-%d) server %.3f (ticks %d-%d) | apex %.4f | vanilla walk %.3f sprint %.3f hop %.3f apex %.4f",
            walkC,
            walkS,
            sprintC,
            sprintS,
            hopC,
            cw[0],
            cw[1],
            hopS,
            sw[0],
            sw[1],
            apex,
            4.317,
            5.612,
            7.125,
            1.2522
         )
      );
      HageQa.result(script, "kept_sprinting_no_collision", sprinting && !collided, "sprinting " + sprinting + " collided " + collided);
      HageQa.result(script, "walk_unchanged", Math.abs(walkC - 4.317) < 0.05 && Math.abs(walkS - 4.317) < 0.08, walkC + " / " + walkS);
      HageQa.result(script, "sprint_unchanged", Math.abs(sprintC - 5.612) < 0.05 && Math.abs(sprintS - 5.612) < 0.08, sprintC + " / " + sprintS);
      HageQa.result(script, "jump_height_unchanged", Math.abs(apex - 1.2522) < 0.01, String.valueOf(apex));
      HageQa.result(script, "client_hop_matches_sprint", Math.abs(hopC / sprintC - 1.0) < 0.01, hopC + " vs " + sprintC);
      HageQa.result(script, "server_hop_matches_sprint", Math.abs(hopS / sprintS - 1.0) < 0.01, hopS + " vs " + sprintS);
      HageQa.result(script, "client_server_agree", Math.abs(hopC - hopS) / hopC < 0.02, hopC + " vs " + hopS);
   }

   private record Sample(double x, double y, double z, boolean ground, boolean sprinting, boolean collided) {
   }
}
