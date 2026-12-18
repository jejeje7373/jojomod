package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.MoveHits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverLocomotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverPages;
import com.blockclover.network.CastStartPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class ManaBoltAimScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double MATCH = 0.3;
   private static final ManaBoltAimScenario.Case[] CASES = new ManaBoltAimScenario.Case[]{
      new ManaBoltAimScenario.Case("tp_ground4", false, new double[]{0.0, 0.0, 4.0}, 0, false, false),
      new ManaBoltAimScenario.Case("tp_near", false, new double[]{-0.4, 0.0, 1.3}, 0, false, false),
      new ManaBoltAimScenario.Case("tp_ledge", false, new double[]{-0.5, -6.0, 4.0}, 6, false, false),
      new ManaBoltAimScenario.Case("tp_level", false, new double[]{0.0, 1.4, 11.0}, 0, true, false),
      new ManaBoltAimScenario.Case("tp_wolf", false, new double[]{0.0, 0.4, 6.0}, 0, false, true),
      new ManaBoltAimScenario.Case("fp_feet", true, new double[]{0.0, 0.0, 0.05}, 0, false, false),
      new ManaBoltAimScenario.Case("fp_ground4", true, new double[]{0.0, 0.0, 4.0}, 0, false, false),
      new ManaBoltAimScenario.Case("fp_ledge", true, new double[]{0.0, -6.0, 3.0}, 6, false, false),
      new ManaBoltAimScenario.Case("fp_up", true, new double[]{0.0, 40.0, 0.01}, 0, false, false),
      new ManaBoltAimScenario.Case("fp_wolf", true, new double[]{0.0, 0.4, 5.0}, 0, false, true)
   };
   private BlockPos base = BlockPos.ZERO;
   private Vec3 expected = Vec3.ZERO;
   private long start;
   private float wolfHealth;
   private boolean side;
   private boolean forward;
   private boolean left;
   private boolean back;
   private boolean sprint;
   private boolean jump;
   private String moving = "";
   private final Map<String, CloverClipCore.BodyClip> clips = new HashMap<>();
   private String clip = "";
   private Vec3 lastFeet = Vec3.ZERO;
   private double space;
   private double legs;
   private double hand;
   private double startX;
   private double startZ;
   private int legFrames;
   private int handFrames;
   private int clipSince;
   private int upper;
   private long from;

   @Override
   public String description() {
      return "Mana Bolt lands under the crosshair at any pitch, and is cast on the move over the plain locomotion";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      int[] clear = new int[]{0};
      s.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      s.command("flat", GAME, 0.2F, "execute in minecraft:overworld run tp @a 0.5 -60 0.5");
      s.waitFor("in_flat", GAME, 0.6F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("noon", GAME, 1.0F, "time set noon");
      s.command("no_mobs", GAME, 1.1F, "kill @e[type=!minecraft:player]");
      s.action("teach", GAME, 1.3F, (mc, x) -> {
         this.base = HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(UiPortScenario.grimoire("hage_three_leaf")));
            p.setGameMode(GameType.CREATIVE);
            return p.blockPosition();
         });
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         for (String id : new String[]{"idle", "walk", "run", "jump", "fall", "land"}) {
            this.clips.put(id, CloverClipCore.loadBodyClip(id, CloverClipCore.CLASSPATH));
         }

         NeoForge.EVENT_BUS.addListener(this::input);
         NeoForge.EVENT_BUS.addListener(this::drawn);
         NeoForge.EVENT_BUS.addListener(e -> {
            if (this.side) {
               e.setYaw(e.getYaw() - 68.0F);
            }
         });
      });

      for (ManaBoltAimScenario.Case c : CASES) {
         this.aim(s, c);
      }

      this.move(s, "stand", 0, false);
      this.move(s, "stand", 0, true);
      this.move(s, "sprint", 1, true);
      this.move(s, "sprint", 1, false);
      this.move(s, "strafe", 2, true);
      this.move(s, "strafe", 2, false);
      this.move(s, "back", 4, true);
      this.move(s, "jump", 9, true);
      this.move(s, "stop", 1, true);
      s.action("cleanup", GAME, 0.3F, (mc, x) -> {
         this.side = this.forward = this.left = this.back = this.sprint = this.jump = false;
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            this.clearStage(p.level());
            p.getInventory().clearContent();
            return null;
         });
      });
      s.done(GAME, 1.0F);
   }

   private void aim(ClientAudit.Script s, ManaBoltAimScenario.Case c) {
      String n = c.name();
      s.action(
         n + "_setup",
         GAME,
         0.3F,
         (mc, x) -> {
            mc.options.setCameraType(c.first() ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(mc, p -> {
               ServerLevel level = p.level();
               this.clearStage(level);

               for (BlockPos pos : BlockPos.betweenClosed(this.base.offset(-1, 0, -4), this.base.offset(1, c.ledge() - 1, 0))) {
                  if (c.ledge() > 0) {
                     level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                  }
               }

               for (BlockPos posx : BlockPos.betweenClosed(this.base.offset(-3, 0, 11), this.base.offset(3, 4, 11))) {
                  if (c.wall()) {
                     level.setBlockAndUpdate(posx, Blocks.STONE.defaultBlockState());
                  }
               }

               return p.teleportTo(level, this.base.getX() + 0.5, this.base.getY() + c.ledge(), this.base.getZ() + 0.7, Set.of(), 0.0F, 0.0F, true);
            });
            if (c.wolf()) {
               ClientAudit.Script.runCommand(
                  mc,
                  String.format(
                     Locale.ROOT,
                     "summon minecraft:wolf %.2f %d %.2f {NoAI:1b,Silent:1b,Rotation:[90f,0f]}",
                     this.base.getX() + 0.5,
                     this.base.getY(),
                     this.base.getZ() + 0.7 + c.at()[2]
                  )
               );
            }
         }
      );
      int[] streak = new int[]{0};
      s.waitFor(n + "_aimed", GAME, 1.2F, 8.0F, mc -> {
         Vec3 at = mc.player.position().add(c.at()[0], c.at()[1], c.at()[2]);
         if (c.name().equals("tp_near")) {
            mc.player.setXRot(90.0F);
            return ++streak[0] >= 30;
         } else if (!c.first()) {
            return ShoulderAimScenario.aimAt(mc, at, streak);
         } else {
            float[] r = CloverAimMath.rotation(at.subtract(mc.player.getEyePosition()));
            mc.player.setYRot(r[0]);
            mc.player.setXRot(r[1]);
            return ++streak[0] >= 15;
         }
      });
      s.action(
         n + "_cast",
         GAME,
         0.6F,
         (mc, x) -> {
            Vec3 crosshair = c.first() ? null : CloverShoulderAim.castTarget(mc.player, 1.0F, 16.0);
            x.log(n + " shoulder point " + crosshair);
            this.start = HageQa.onServer(mc, p -> {
               this.expected = crosshair != null ? crosshair : CloverCastService.aim(p, p.level());
               Wolf w = wolf(p.level(), p.blockPosition());
               this.wolfHealth = w == null ? 0.0F : w.getHealth();
               if (!CloverPages.cast(p, 0)) {
                  throw new IllegalStateException("cast refused");
               } else {
                  return p.level().getGameTime();
               }
            });
            if (c.first()) {
               HageQa.result(
                  x,
                  n + "_under_look",
                  Math.toDegrees(Math.acos(Math.min(1.0, this.expected.subtract(mc.player.getEyePosition()).normalize().dot(mc.player.getViewVector(1.0F)))))
                     < 1.0,
                  "point " + this.expected
               );
            }
         }
      );
      s.waitFor(n + "_flying", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - this.start >= 8L);
      s.capture(n + "_flight", GAME, 0.0F);
      s.waitFor(n + "_popped", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - this.start >= 10L);
      s.capture(n + "_pop", GAME, 0.0F);
      s.waitFor(n + "_over", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() - this.start >= 38L);
      s.action(n + "_check", GAME, 0.0F, (mc, x) -> {
         Vec3 hit = MoveHits.qaLastPath();
         double off = hit == null ? Double.NaN : hit.distanceTo(this.expected);
         float now = HageQa.onServer(mc, p -> {
            Wolf w = wolf(p.level(), p.blockPosition());
            return w == null ? 0.0F : w.getHealth();
         });
         HageQa.result(x, n + "_impact", off < 0.3, String.format(Locale.ROOT, "impact %s, crosshair %s: %.3f apart", hit, this.expected, off));
         if (c.wolf()) {
            HageQa.result(x, n + "_hit", this.wolfHealth > 0.0F && now < this.wolfHealth, "wolf health " + this.wolfHealth + " -> " + now);
         }
      });
   }

   private static Wolf wolf(Level level, BlockPos at) {
      return (Wolf)level.getEntitiesOfClass(Wolf.class, new AABB(at).inflate(20.0)).stream().filter(LivingEntity::isAlive).findFirst().orElse(null);
   }

   private void clearStage(ServerLevel level) {
      level.getEntitiesOfClass(Wolf.class, new AABB(this.base).inflate(30.0)).forEach(w -> w.discard());

      for (BlockPos pos : BlockPos.betweenClosed(this.base.offset(-4, 0, -5), this.base.offset(4, 8, 14))) {
         if (!level.getBlockState(pos).isAir()) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
         }
      }
   }

   private void move(ClientAudit.Script s, String kind, int keys, boolean sideView) {
      String n = "move_" + kind + (sideView ? "_side" : "_rear");
      s.action(n + "_setup", GAME, 0.3F, (mc, x) -> {
         this.side = sideView;
         mc.options.setCameraType(sideView ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.clearStage(p.level());
            return p.teleportTo(p.level(), this.base.getX() + 0.5, this.base.getY(), this.base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.action(n + "_go", GAME, 1.0F, (mc, x) -> {
         this.forward = (keys & 1) != 0;
         this.sprint = this.forward;
         this.left = (keys & 2) != 0;
         this.back = (keys & 4) != 0;
         this.from = mc.level.getGameTime();
      });
      s.waitFor(n + "_running", GAME, 1.0F, 4.0F, mc -> mc.level.getGameTime() - this.from >= 18L);
      s.action(n + "_cast", GAME, 0.0F, (mc, x) -> {
         this.legs = this.hand = this.space = 0.0;
         this.legFrames = this.handFrames = this.upper = 0;
         this.moving = kind;
         this.startX = mc.player.getX();
         this.startZ = mc.player.getZ();
         this.start = HageQa.onServer(mc, p -> {
            if (!CloverPages.cast(p, 0)) {
               throw new IllegalStateException("cast refused");
            } else {
               return p.level().getGameTime();
            }
         });
         this.jump = (keys & 8) != 0;
      });

      for (int t : new int[]{3, 6, 8, 12}) {
         s.waitFor(n + "_t" + t, GAME, 0.0F, 4.0F, mc -> {
            if (kind.equals("stop") && mc.level.getGameTime() - this.start >= 4L) {
               this.forward = this.sprint = false;
            }

            return mc.level.getGameTime() - this.start >= t;
         });
         s.capture(n + "_t" + t, GAME, 0.0F);
      }

      s.waitFor(n + "_t20", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - this.start >= 20L);
      s.action(
         n + "_check",
         GAME,
         0.0F,
         (mc, x) -> {
            this.jump = false;
            double ticks = mc.level.getGameTime() - this.start;
            double speed = Math.hypot(mc.player.getX() - this.startX, mc.player.getZ() - this.startZ) / ticks * 20.0;
            x.log(
               String.format(
                  Locale.ROOT,
                  "%s: %.2f blocks/s, legs off by %.4f rad over %d frames, hand off the drawn one %.3f over %d frames, layered frames %d",
                  n,
                  speed,
                  this.legs,
                  this.legFrames,
                  this.hand,
                  this.handFrames,
                  this.upper
               )
            );
            if (kind.equals("sprint")) {
               HageQa.result(x, n + "_speed", speed > 5.2, String.format(Locale.ROOT, "%.2f blocks/s", speed));
            }

            if (kind.equals("strafe") || kind.equals("back")) {
               HageQa.result(x, n + "_speed", speed > 2.0, String.format(Locale.ROOT, "%.2f blocks/s", speed));
            }

            if (!kind.equals("stand") && !kind.equals("stop")) {
               HageQa.result(
                  x, n + "_legs", this.legFrames > 5 && this.legs < 1.0E-4, String.format(Locale.ROOT, "%.5f rad over %d frames", this.legs, this.legFrames)
               );
            }

            HageQa.result(
               x, n + "_hand", this.handFrames > 0 && this.hand < 0.12, String.format(Locale.ROOT, "%.3f blocks over %d frames", this.hand, this.handFrames)
            );
            HageQa.result(x, n + "_effects", this.space < 0.1, String.format(Locale.ROOT, "effects drawn %.3f from the caster at most", this.space));
            this.moving = "";
            this.forward = this.left = this.back = this.sprint = false;
         }
      );
      s.waitFor(n + "_over", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - this.start >= 40L);
   }

   private void input(net.neoforged.neoforge.client.event.ClientTickEvent.Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.options.keyUp.setDown(this.forward);
         mc.options.keyLeft.setDown(this.left);
         mc.options.keyDown.setDown(this.back);
         mc.options.keySprint.setDown(this.sprint);
         mc.options.keyJump.setDown(this.jump);
      }
   }

   private void drawn(Pre<?> event) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.moving.isEmpty() && mc.player != null && ((AvatarRenderState)event.getRenderState()).id == mc.player.getId()) {
         AvatarRenderState state = (AvatarRenderState)event.getRenderState();
         CloverPlayerAnimations.PoseFrame pose = (CloverPlayerAnimations.PoseFrame)state.getRenderData(CloverPlayerAnimations.POSE);
         CloverLocomotion.Frame motion = CloverPlayerAnimations.bodyMotion(mc.player.getId());
         CastStartPayload cast = ClientCasts.current(mc.player.getId(), this.start, "hage_three_leaf_mana_bolt");
         if (pose != null && pose.cast() && cast != null) {
            int tick = (int)(mc.level.getGameTime() - this.start);
            if (motion != null && pose.ground() >= 1.0) {
               this.upper++;
               if (!motion.clip().equals(this.clip)) {
                  this.clip = motion.clip();
                  this.clipSince = tick;
               }

               CloverClipCore.BodyClip plain = this.clips.get(this.clip);
               if (plain != null && tick - this.clipSince >= 3 && motion.landingBlend() <= 0.0) {
                  Map<String, CloverClipCore.BonePose> want = plain.sampleTick(motion.tick());

                  for (String leg : new String[]{"bipedRightLeg", "bipedLeftLeg"}) {
                     for (int i = 0; i < 3; i++) {
                        this.legs = Math.max(this.legs, Math.abs(pose.pose().get(leg).rot()[i] - want.get(leg).rot()[i]));
                     }
                  }

                  this.legFrames++;
               }
            }

            CloverActiveCasts.Cast shown = CloverActiveCasts.get(mc.player.getId());
            if (shown != null && shown.startTick() == this.start && tick >= 3 && tick < 6) {
               this.space = Math.max(
                  this.space,
                  Math.min(
                     Math.hypot(shown.x() - cast.origin().x, shown.z() - cast.origin().z), Math.hypot(shown.x() - this.lastFeet.x, shown.z() - this.lastFeet.z)
                  )
               );
            }

            this.lastFeet = cast.origin();
            CloverCastRig rig = tick >= 3 && tick < 6 ? CloverCastRig.of(cast) : null;
            if (rig != null) {
               PlayerModel model = (PlayerModel)mc.getEntityRenderDispatcher().getPlayerRenderer(mc.player).getModel();
               model.setupAnim(state);
               PoseStack ps = new PoseStack();
               ps.mulPose(Axis.YP.rotationDegrees(180.0F - state.bodyRot));
               ps.scale(-1.0F, -1.0F, 1.0F);
               ps.scale(0.9375F, 0.9375F, 0.9375F);
               ps.translate(0.0F, -1.501F, 0.0F);
               model.root().translateAndRotate(ps);
               model.rightArm.translateAndRotate(ps);
               Vector3f p = ps.last().pose().transformPosition(new Vector3f(-0.0625F, 0.625F, 0.0F));
               double[] lab = rig.frame("right_hand", (double)tick + state.partialTick).at();
               double[] w = new CloverMoveSpace(cast.origin().x, cast.groundY(), cast.origin().z, cast.yaw()).toWorld(lab);
               Vec3 feet = mc.player.getPosition(state.partialTick);
               Vec3 want = new Vec3(w[0], w[1], w[2]).subtract(feet).scale(0.9375);
               this.hand = Math.max(this.hand, want.distanceTo(new Vec3(p)));
               this.handFrames++;
            }
         }
      }
   }

   private record Case(String name, boolean first, double[] at, int ledge, boolean wall, boolean wolf) {
   }
}
