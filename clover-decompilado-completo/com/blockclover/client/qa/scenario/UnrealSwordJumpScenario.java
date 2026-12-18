package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealSwordJumpScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String PREFIX = "ue_great_sword_s2_";
   private final Set<String> all = new HashSet<>();
   private final Set<String> rendered = new HashSet<>();
   private final Map<BlockPos, BlockState> fixture = new LinkedHashMap<>();
   private UnrealSwordScenario.SavedPlayer previous;
   private CameraType view;
   private boolean recording;
   private boolean hadAir;
   private boolean leftAir;
   private boolean previousGround;
   private volatile boolean built;
   private double baseY;
   private double rise;
   private double low;
   private double clockError;
   private double lowestLandingSole;
   private double lastSeconds;
   private double landingSource;
   private double lastLandingSource;
   private double lastTakeoffSource;
   private double contactSole;
   private long lastTick;
   private String lastTake;
   private String firstAir;
   private int intervals;
   private int ordinary;
   private int airTicks;
   private int lateLand;
   private double lastJumpDraw = Double.NaN;
   private double lastJumpDrawSeconds;
   private String lastJumpDrawClip = "";
   private UnrealSwordJumpScenario.MovingLanding moving;

   @Override
   public String description() {
      return "Test sword native directional takeoffs, airborne loops, and physical landings";
   }

   private static String clip(Minecraft mc) {
      ClientSwordLocomotion.Frame f = ClientSwordLocomotion.sample(mc.player, 0.0F);
      return f == null ? "" : f.clipId().replace("ue_great_sword_s2_", "");
   }

   private void begin(Minecraft mc) {
      this.baseY = mc.player.getY();
      this.rise = this.low = this.clockError = 0.0;
      this.lowestLandingSole = Double.POSITIVE_INFINITY;
      this.hadAir = this.leftAir = false;
      this.previousGround = mc.player.onGround();
      this.landingSource = this.lastLandingSource = this.lastTakeoffSource = -1.0;
      this.contactSole = Double.POSITIVE_INFINITY;
      this.intervals = this.ordinary = this.airTicks = this.lateLand = 0;
      this.lastJumpDraw = Double.NaN;
      this.lastJumpDrawClip = "";
      this.lastTick = Long.MIN_VALUE;
      this.firstAir = this.lastTake = "";
      this.rendered.clear();
      this.recording = true;
   }

   private void tick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.recording && mc.player != null && !mc.isPaused()) {
         LocalPlayer p = mc.player;
         ClientSwordLocomotion.Frame f = ClientSwordLocomotion.sample(p, 0.0F);
         String take = f == null ? "" : f.clipId().replace("ue_great_sword_s2_", "");
         long now = p.level().getGameTime();
         boolean grounded = p.onGround();
         if (!grounded) {
            if (!this.hadAir) {
               this.firstAir = take;
            }

            this.hadAir = true;
            this.airTicks++;
         }

         boolean impact = !this.previousGround && grounded && this.hadAir;
         if (this.moving != null) {
            this.moving.tick(mc, f, take, now, impact);
         }

         if (impact) {
            this.leftAir = true;
            if (f != null) {
               this.contactSole = paintedSole(f.pose());
            }
         }

         if (this.hadAir && !grounded && take.contains("_end_") && f.seconds() > 0.16499999999999998) {
            this.lateLand++;
         }

         this.previousGround = grounded;
         this.rise = Math.max(this.rise, p.getY() - this.baseY);
         this.low = Math.min(this.low, p.getY() - this.baseY);
         if (f != null && take.startsWith("jump")) {
            if (take.contains("_end_") && grounded && this.landingSource < 0.0) {
               this.landingSource = f.seconds();
            }

            if (take.contains("_end_") && grounded) {
               this.lastLandingSource = f.seconds();
            }

            if (take.contains("_start_")) {
               this.lastTakeoffSource = f.seconds();
            }

            if (take.equals(this.lastTake) && now == this.lastTick + 1L && !impact) {
               double dt = f.seconds() - this.lastSeconds;
               if (dt < 0.0 && take.contains("_loop_")) {
                  dt += ComboOneMotion.locomotionDuration(f.clipId());
               }

               this.clockError = Math.max(this.clockError, Math.abs(dt - 0.05));
               this.intervals++;
            }

            this.lastSeconds = f.seconds();
         }

         this.lastTake = take;
         this.lastTick = now;
      }
   }

   private static void keys(Minecraft mc, String direction, boolean down) {
      mc.options.keyUp.setDown(down && direction.equals("f_0"));
      mc.options.keyDown.setDown(down && direction.equals("b_180"));
      mc.options.keyLeft.setDown(down && direction.equals("l_90"));
      mc.options.keyRight.setDown(down && direction.equals("r_90"));
   }

   private static double paintedSole(ComboOneMotion.Pose pose) {
      double min = Double.POSITIVE_INFINITY;

      for (int side : new int[]{-1, 1}) {
         String bone = side > 0 ? "bipedRightShin" : "bipedLeftShin";

         for (float x : new float[]{-2.24F, 2.24F}) {
            for (float z : new float[]{-2.24F, 2.24F}) {
               Vector3f sole = new Vector3f(side * 2 + x, -0.24F, z);
               pose.transform(bone, sole, new Vector3f());
               min = Math.min(min, (double)sole.y);
            }
         }

         for (float toe : new float[]{-1.77F, 1.98F}) {
            Vector3f point = new Vector3f(side * (2.0F + toe), -0.017931F, -3.085317F);
            pose.transform(bone, point, new Vector3f());
            min = Math.min(min, (double)point.y);
         }
      }

      return min;
   }

   private boolean result(ClientAudit.Script s, String name, String start, String end) {
      this.recording = false;
      s.log(
         name
            + " rendered "
            + this.rendered
            + ", first air "
            + this.firstAir
            + ", vanilla feet rise/drop "
            + this.rise
            + "/"
            + this.low
            + " blocks, air ticks "
            + this.airTicks
            + ", last launch/first landing source "
            + this.lastTakeoffSource
            + "/"
            + this.landingSource
            + " s, "
            + this.intervals
            + " native intervals, max time error "
            + this.clockError
            + " s, min landing sole "
            + this.lowestLandingSole
            + " model px, first physical touchdown sole "
            + this.contactSole
            + " px, ordinary draws "
            + this.ordinary
            + ", early landing ticks "
            + this.lateLand
      );
      return this.hadAir
         && this.leftAir
         && this.rendered.contains(start)
         && this.rendered.contains(end)
         && this.ordinary == 0
         && this.lateLand == 0
         && Math.abs(this.landingSource - 0.15) < 0.052
         && this.intervals >= 1
         && this.clockError < 1.0E-4
         && this.lowestLandingSole > -1.25
         && this.lowestLandingSole < 1.0
         && this.contactSole < 1.5
         && this.contactSole > -1.25;
   }

   private void jump(ClientAudit.Script s, String variant, String dir, boolean lowCeiling) {
      String stem = "jump" + variant;
      String name = lowCeiling ? "low_ceiling_forward_jump" : stem + "_" + dir;
      s.action(name + "_press", GAME, 0.12F, (mc, script) -> {
         this.begin(mc);
         keys(mc, dir, true);
         mc.options.keyJump.setDown(true);
      });
      s.waitFor(name + "_feet_leave_ground", GAME, 0.0F, 2.0F, mc -> this.hadAir);
      s.action(name + "_release_jump", GAME, 0.0F, (mc, script) -> mc.options.keyJump.setDown(false));
      if (!lowCeiling && dir.equals("0")) {
         s.capture(stem + "_airborne", GAME, 0.12F);
      }

      s.waitFor(name + "_physical_impact", GAME, 0.0F, 3.0F, mc -> this.leftAir && mc.player.onGround());
      if (!lowCeiling && dir.equals("0") && !variant.isEmpty()) {
         s.capture("combat_jump_physical_landing", GAME, 0.09F);
      }

      s.action(name + "_release_movement", GAME, 0.0F, (mc, script) -> keys(mc, dir, false));
      s.waitFor(name + "_land_and_settle", GAME, 0.15F, 5.0F, mc -> clip(mc).equals("idle" + variant));
      s.check(
         name + "_authored_animation_and_vanilla_physics",
         GAME,
         0.0F,
         mc -> {
            boolean ok = this.result(s, name, stem + "_start_" + dir, stem + "_end_" + dir);
            if (dir.equals("0")) {
               double duration = ComboOneMotion.locomotionDuration("ue_great_sword_s2_" + stem + "_end_0");
               s.log("Stationary landing's last native sample " + this.lastLandingSource + " / " + duration + " seconds");
               ok &= this.lastLandingSource >= duration - 0.051;
            }

            return lowCeiling
               ? ok && this.rise > 0.05 && this.rise < 0.35 && this.airTicks < 8 && this.lastTakeoffSource < 0.72
               : ok && this.rise > 1.1 && this.rise < 1.38 && this.airTicks >= 9 && this.airTicks <= 15 && Math.abs(mc.player.getY() - this.baseY) < 0.025;
         }
      );
   }

   private void platform(ClientAudit.Script s, boolean ceiling) {
      String label = ceiling ? "low_ceiling" : "high_ledge";
      s.action("place_" + label, GAME, 0.0F, (mc, script) -> {
         this.built = false;
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer p = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            BlockPos base = p.blockPosition().above(ceiling ? 2 : 4);

            for (int x = -2; x <= 2; x++) {
               for (int z = -2; z <= 2; z++) {
                  BlockPos b = base.offset(x, 0, z);
                  this.fixture.put(b, p.level().getBlockState(b));
                  p.level().setBlockAndUpdate(b, Blocks.GLASS.defaultBlockState());
               }
            }

            if (!ceiling) {
               p.teleportTo(p.level(), base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
            }

            this.built = true;
         });
      });
      s.waitFor(
         "replicated_" + label,
         GAME,
         0.2F,
         5.0F,
         mc -> this.built
            && mc.player.onGround()
            && mc.level.getBlockState(ceiling ? mc.player.blockPosition().above(2) : mc.player.blockPosition().below()).is(Blocks.GLASS)
      );
   }

   private void restoreBlocks(ClientAudit.Script s, String label) {
      s.action("restore_" + label, GAME, 0.0F, (mc, script) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         this.built = false;
         server.execute(() -> {
            this.fixture.forEach((pos, state) -> server.overworld().setBlockAndUpdate(pos, state));
            this.fixture.clear();
            this.built = true;
         });
      });
      s.waitFor(label + "_restored", GAME, 0.15F, 3.0F, mc -> this.built);
   }

   private void singleStep(ClientAudit.Script s, String name) {
      s.action(name + "_build_one_block_step", GAME, 0.0F, (mc, script) -> HageQa.onServer(mc, p -> {
         BlockPos start = p.blockPosition();

         for (int x = -2; x <= 2; x++) {
            for (int z = -1; z <= 8; z++) {
               BlockPos at = start.offset(x, 0, z);
               this.fixture.put(at, p.level().getBlockState(at));
               p.level().setBlockAndUpdate(at, Blocks.GLASS.defaultBlockState());
            }
         }

         p.teleportTo(p.level(), start.getX() + 0.5, start.getY() + 1, start.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      s.waitFor(
         name + "_standing_on_step", GAME, 0.2F, 5.0F, mc -> mc.player.onGround() && mc.level.getBlockState(mc.player.blockPosition().below()).is(Blocks.GLASS)
      );
   }

   private void throughLanding(ClientAudit.Script s, String stance, boolean fast, boolean drop) {
      String loop = fast ? "run_fast" + stance + "_loop" : "walk" + stance + "_loop_f_0";
      String name = loop + (drop ? "_down_one_block" : "_through_jump");
      if (drop) {
         this.singleStep(s, name);
      }

      s.action(name + "_move", GAME, 0.45F, (mc, script) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(-8.0F);
         keys(mc, "f_0", true);
         mc.options.keySprint.setDown(fast);
      });
      s.waitFor(name + "_established_gait", GAME, 0.0F, 5.0F, mc -> mc.player.onGround() && clip(mc).equals(loop));
      s.action(name + "_record", GAME, 0.0F, (mc, script) -> {
         this.begin(mc);
         this.moving = new UnrealSwordJumpScenario.MovingLanding(loop);
         if (!drop) {
            mc.options.keyJump.setDown(true);
         }
      });
      s.waitFor(name + "_real_air", GAME, 0.0F, 6.0F, mc -> this.hadAir);
      if (drop && fast && !stance.isEmpty()) {
         s.capture("combat_sprint_one_block_drop", GAME, 0.0F);
      }

      if (!drop) {
         s.action(name + "_release_jump_only", GAME, 0.0F, (mc, script) -> mc.options.keyJump.setDown(false));
      }

      s.waitFor(name + "_real_impact", GAME, 0.0F, 4.0F, mc -> this.leftAir);
      if (!drop && !fast && !stance.isEmpty()) {
         s.capture("combat_walk_after_jump", GAME, 0.05F);
      }

      s.waitFor(name + "_continuing_gait", GAME, 0.0F, 3.0F, mc -> this.moving.loopTicks >= 6 && this.moving.renderedLoop >= 3);
      s.action(
         name + "_verify_continuous_stride",
         GAME,
         0.0F,
         (mc, script) -> {
            long delay = this.moving.resumed - this.moving.contact;
            double distance = this.moving.contactPosition == null ? 0.0 : mc.player.position().subtract(this.moving.contactPosition).horizontalDistance();
            boolean height = drop ? Math.abs(this.low + 1.0) < 0.05 && this.rise < 0.05 : this.rise > 1.1 && this.rise < 1.4;
            boolean legs = drop
               ? this.moving.renderedInAir > 0 && this.rendered.isEmpty()
               : this.rendered.contains("jump" + stance + "_start_f_0") && this.rendered.contains("jump" + stance + "_end_f_0") && this.moving.edges > 0;
            HageQa.result(
               script,
               name + "_native_moving_touchdown",
               height
                  && legs
                  && this.moving.contact >= 0L
                  && this.moving.resumed >= 0L
                  && delay >= 0L
                  && delay <= (drop ? 0 : 2)
                  && this.moving.restarts == 0
                  && this.moving.bootExcess == 0.0
                  && this.moving.clockError < 1.0E-4
                  && distance > 0.7
                  && this.ordinary == 0,
               "air="
                  + this.airTicks
                  + ", rise/drop="
                  + this.rise
                  + "/"
                  + this.low
                  + ", rendered jump="
                  + this.rendered
                  + ", stride draws in air="
                  + this.moving.renderedInAir
                  + ", ticks from impact to stride="
                  + delay
                  + ", post-impact distance="
                  + distance
                  + ", loop ticks="
                  + this.moving.loopTicks
                  + ", first grounded takes="
                  + this.moving.firstGroundTicks
                  + ", gait restarts="
                  + this.moving.restarts
                  + ", source clock error="
                  + this.moving.clockError
                  + ", boot edge excess="
                  + this.moving.bootExcess
            );
            this.moving = null;
            this.recording = false;
            keys(mc, "f_0", false);
            mc.options.keySprint.setDown(false);
         }
      );
      s.waitFor(name + "_settled", GAME, 0.1F, 5.0F, mc -> clip(mc).equals("idle" + stance));
      if (drop) {
         this.restoreBlocks(s, name);
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(this::tick);
      CharacterRenderer.observeSwordDraws(
         (t, yaw, id, pose, partial) -> {
            if (this.recording) {
               if (id != null && pose != null) {
                  String take = id.replace("ue_great_sword_s2_", "");
                  if (this.moving != null) {
                     this.moving.draw(t, take, pose, Minecraft.getInstance().player.onGround());
                  }

                  if (take.startsWith("jump")) {
                     this.all.add(take);
                     this.rendered.add(take);
                     ClientSwordLocomotion.Frame actual = ClientSwordLocomotion.sample(Minecraft.getInstance().player, partial);
                     if (actual != null && id.equals(actual.clipId())) {
                        if (id.equals(this.lastJumpDrawClip)
                           && Math.floor(t) == Math.floor(this.lastJumpDraw)
                           && t > this.lastJumpDraw + 1.0E-5
                           && actual.seconds() < ComboOneMotion.locomotionDuration(id) - 1.0E-5) {
                           double dt = actual.seconds() - this.lastJumpDrawSeconds;
                           if (dt < 0.0 && take.contains("_loop_")) {
                              dt += ComboOneMotion.locomotionDuration(id);
                           }

                           this.clockError = Math.max(this.clockError, Math.abs(dt - (t - this.lastJumpDraw) / 20.0));
                           this.intervals++;
                        }

                        this.lastJumpDraw = t;
                        this.lastJumpDrawSeconds = actual.seconds();
                        this.lastJumpDrawClip = id;
                     }

                     if (take.contains("_end_")) {
                        this.lowestLandingSole = Math.min(this.lowestLandingSole, paintedSole(pose));
                     }
                  }
               } else {
                  this.ordinary++;
               }
            }
         }
      );
      s.action("equip_jump_sword", GAME, 0.25F, (mc, script) -> {
         this.view = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         UnrealSwordScenario.equipAtQaSite(mc, saved -> this.previous = saved);
      });
      s.waitFor("carry_on_solid_ground", GAME, 0.3F, 10.0F, mc -> !mc.player.isSpectator() && mc.player.onGround() && clip(mc).equals("idle"));

      for (String variant : new String[]{"", "_combat"}) {
         if (!variant.isEmpty()) {
            s.action("draw_for_combat_jumps", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyUse.getKey()));
            s.waitFor("grounded_combat_stance", GAME, 0.2F, 4.0F, mc -> CloverUnrealSword.combatStance(mc.player) && clip(mc).equals("idle_combat"));
         }

         for (String dir : new String[]{"0", "f_0", "b_180", "r_90", "l_90"}) {
            this.jump(s, variant, dir, false);
         }

         for (boolean fast : new boolean[]{false, true}) {
            this.throughLanding(s, variant, fast, false);
            this.throughLanding(s, variant, fast, true);
         }
      }

      s.check("all_22_actual_takes_seen_in_both_stances", GAME, 0.0F, mc -> {
         s.log("Rendered jump library " + this.all);
         return this.all.size() == 22;
      });
      s.action("hold_guard_before_jump", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.waitFor("both_feet_guarding", GAME, 0.1F, 4.0F, mc -> clip(mc).equals("block_loop") && CloverSwordGuard.blocksAttack(mc.player));
      s.action("jump_with_guard_still_held", GAME, 0.0F, (mc, script) -> {
         this.begin(mc);
         mc.options.keyJump.setDown(true);
      });
      s.waitFor(
         "air_overrides_the_raised_guard",
         GAME,
         0.0F,
         2.0F,
         mc -> this.hadAir && !mc.player.onGround() && this.rendered.contains("jump_combat_start_0") && !CloverSwordGuard.blocksAttack(mc.player)
      );
      s.action("release_airborne_inputs", GAME, 0.0F, (mc, script) -> {
         mc.options.keyJump.setDown(false);
         mc.options.keyUse.setDown(false);
      });
      s.waitFor(
         "ground_guard_does_not_replace_landing",
         GAME,
         0.0F,
         4.0F,
         mc -> this.leftAir && this.rendered.contains("jump_combat_end_0") && clip(mc).equals("idle_combat")
      );
      s.check("guard_jump_used_real_impact", GAME, 0.0F, mc -> this.result(s, "jump out of guard", "jump_combat_start_0", "jump_combat_end_0"));
      this.platform(s, true);
      this.jump(s, "_combat", "f_0", true);
      this.restoreBlocks(s, "low_ceiling");
      this.platform(s, false);
      s.action("walk_off_ledge_without_jump", GAME, 0.15F, (mc, script) -> {
         this.begin(mc);
         keys(mc, "f_0", true);
      });
      s.waitFor("fall_starts_in_air_loop_without_takeoff", GAME, 0.0F, 3.0F, mc -> this.hadAir && this.firstAir.equals("jump_combat_loop_0"));
      s.waitFor("ledge_lands_on_real_ground", GAME, 0.0F, 3.0F, mc -> this.leftAir && mc.player.onGround());
      s.action("release_after_drop", GAME, 0.0F, (mc, script) -> keys(mc, "f_0", false));
      s.waitFor("drop_recovered", GAME, 0.15F, 4.0F, mc -> clip(mc).equals("idle_combat"));
      s.check("drop_had_no_launch_and_landed_five_blocks_lower", GAME, 0.0F, mc -> {
         boolean ok = this.result(s, "ledge fall", "jump_combat_loop_0", "jump_combat_end_f_0");
         return ok && this.lastTakeoffSource < 0.0 && Math.abs(this.low + 5.0) < 0.05;
      });
      this.restoreBlocks(s, "high_ledge");
      s.action("release_jump_observer_and_camera", GAME, 0.0F, (mc, script) -> {
         CharacterRenderer.observeSwordDraws(null);
         mc.options.setCameraType(this.view);
      });
      UnrealSwordScenario.restoreHand(s, () -> this.previous);
      s.done(GAME, 0.0F);
   }

   private static final class MovingLanding {
      final String loop;
      long contact = -1L;
      long resumed = -1L;
      Vec3 contactPosition;
      String previousTake = "";
      final List<String> firstGroundTicks = new ArrayList<>();
      double previousDraw;
      double bootExcess;
      double clockError;
      double lastLoopSeconds;
      long lastLoopTick = -2L;
      int loopTicks;
      int renderedInAir;
      int renderedLoop;
      int edges;
      int restarts;
      Vector3f previousLeft;
      Vector3f previousRight;

      MovingLanding(String loop) {
         this.loop = loop;
      }

      void tick(Minecraft mc, ClientSwordLocomotion.Frame frame, String take, long tick, boolean impact) {
         if (impact && this.contact < 0L) {
            this.contact = tick;
            this.contactPosition = mc.player.position();
         }

         if (frame != null && this.contact >= 0L) {
            if (tick - this.contact < 5L) {
               this.firstGroundTicks.add(tick - this.contact + ":" + take);
            }

            if (take.startsWith("idle") || take.contains("_start") || take.contains("_stop")) {
               this.restarts++;
            }

            if (take.equals(this.loop)) {
               if (this.resumed < 0L) {
                  this.resumed = tick;
               }

               if (this.lastLoopTick + 1L == tick) {
                  double delta = frame.seconds() - this.lastLoopSeconds;
                  if (delta < 0.0) {
                     delta += ComboOneMotion.locomotionDuration(frame.clipId());
                  }

                  this.clockError = Math.max(this.clockError, Math.abs(delta - 0.05));
                  this.loopTicks++;
               }

               this.lastLoopSeconds = frame.seconds();
               this.lastLoopTick = tick;
            }
         }
      }

      void draw(double time, String take, ComboOneMotion.Pose pose, boolean grounded) {
         if (!grounded && take.equals(this.loop)) {
            this.renderedInAir++;
         }

         if (this.contact >= 0L && take.equals(this.loop)) {
            this.renderedLoop++;
         }

         Vector3f left = new Vector3f(-2.0F, 0.0F, 0.0F);
         Vector3f right = new Vector3f(2.0F, 0.0F, 0.0F);
         Vector3f normal = new Vector3f();
         pose.transform("bipedLeftShin", left, normal);
         pose.transform("bipedRightShin", right, normal);
         double dt = time - this.previousDraw;
         if (this.contact >= 0L && !this.previousTake.equals(take) && this.previousLeft != null && dt >= 0.0 && dt <= 1.1) {
            double d = Math.max(left.distance(this.previousLeft), right.distance(this.previousRight));
            this.bootExcess = Math.max(this.bootExcess, d - (0.4 + 6.5 * dt));
            this.edges++;
         }

         this.previousTake = take;
         this.previousDraw = time;
         this.previousLeft = left;
         this.previousRight = right;
      }
   }
}
