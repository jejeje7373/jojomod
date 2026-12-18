package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveCoreVfxSource;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveImpact;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverItems;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import org.joml.Vector3f;

public final class GrimoireScenario implements ClientQaScenario {
   private static final double POSE_MIN_DEGREES = 1.0;
   private static final float TURN_DEGREES = 60.0F;
   private static final float PITCH_DEGREES = 25.0F;
   private static final float MIN_FOLLOW_DEGREES = 5.0F;
   private static final double TARGET_TOLERANCE = 0.15;
   private final Map<String, Integer> payloads = new HashMap<>();
   private final Map<String, Long> impactsBefore = new HashMap<>();
   private final Map<String, Boolean> posed = new HashMap<>();
   private boolean walking;
   private boolean sprinting;
   private int castingBooks;
   private String drawnClip = "";
   private ComboOneMotion.Pose drawnBody;

   @Override
   public String description() {
      return "Grimoires: float, cast payload, cooldown, VFX layers and quads, caster pose, impact hook, no-move books, walk and run clips";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      Class<?> game = ClientAudit.InGame.class;
      ClientCasts.addListener(p -> this.payloads.merge(p.moveId(), 1, Integer::sum));
      NeoForge.EVENT_BUS.addListener(this::holdKeys);
      CharacterRenderer.observeSwordDraws((now, yaw, take, pose, partial) -> {
         this.drawnClip = take == null ? "" : take;
         this.drawnBody = pose;
      });
      script.command("noon", game, 1.0F, "time set noon");
      script.action("setup", game, 1.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         player.setGameMode(GameType.CREATIVE);
         player.getAbilities().flying = false;
         player.onUpdateAbilities();
         player.getInventory().clearContent();
         player.setXRot(0.0F);
         return null;
      }));
      float at = 2.0F;

      for (DeferredItem<CloverGrimoireItem> item : CloverItems.GRIMOIRES) {
         CloverGrimoires.Book book = ((CloverGrimoireItem)item.get()).book();
         if (book.move() != null) {
            this.castingBook(script, (CloverGrimoireItem)item.get(), book, at);
         } else {
            this.noMoveBook(script, (CloverGrimoireItem)item.get(), book, at);
         }

         at = 0.5F;
      }

      this.locomotion(script);
      script.action("cleanup", game, 0.5F, (mc, s) -> {
         CharacterRenderer.observeSwordDraws(null);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, player -> {
            player.getInventory().clearContent();
            return null;
         });
      });
      script.done(game, 1.0F);
   }

   private void castingBook(ClientAudit.Script script, CloverGrimoireItem item, CloverGrimoires.Book book, float at) {
      Class<?> game = ClientAudit.InGame.class;
      CloverGrimoires.Move move = book.move();
      String id = move.id();
      float pitch = this.castingBooks++ % 2 == 0 ? -25.0F : 25.0F;
      this.hold(script, item, book, at);
      boolean needsSword = CloverSwordAbility.of(id) != null;
      if (needsSword) {
         script.action(id + "_draw_sword", game, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
            if (!CloverUnrealSword.held(player)) {
               CloverModeService.keyToggle(player);
            }

            return null;
         }));
         script.waitFor(id + "_sword_ready", game, 0.0F, 15.0F, mc -> CloverUnrealSword.held(mc.player));
      }

      script.action(id + "_cast", game, 1.2F, (mc, s) -> {
         this.impactsBefore.put(id, HageQa.onServer(mc, player -> CloverMoveImpact.count()));
         mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
         HageQa.castPage(mc, id);
      });
      script.waitFor(id + "_payload", game, 0.0F, 3.0F, mc -> this.payloads.getOrDefault(id, 0) == 1);
      float[] look = new float[3];
      float[] rawYaw = new float[1];
      Vec3[] locked = new Vec3[3];
      script.action(id + "_cooldown", game, 0.2F, (mc, s) -> {
         HageQa.castPage(mc, id);
         boolean server = HageQa.onServer(mc, player -> CloverCastService.tryCast(player, player.level(), InteractionHand.MAIN_HAND, book));
         boolean client = mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem());
         HageQa.result(s, id + "_cooldown", !server && client, "server second cast " + server + ", client cooldown " + client);
      });
      script.waitFor(id + "_released", game, 0.0F, 3.0F, mc -> castTick(mc) >= move.releaseTick() + 1);
      script.action(
         id + "_turn_before_launch",
         game,
         0.0F,
         (mc, s) -> {
            double tickx = castTick(mc);
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            rawYaw[0] = mc.player.getYRot();
            look[0] = cast == null ? rawYaw[0] : cast.yaw();
            look[2] = cast == null ? mc.player.getXRot() : cast.pitch();
            locked[2] = cast == null ? null : cast.aim();
            turn(mc, rawYaw[0] + 60.0F, pitch);
            HageQa.result(
               s,
               id + "_turn_before_launch",
               tickx > move.releaseTick() && tickx <= move.launchTick() - 3,
               String.format(
                  Locale.ROOT,
                  "turned %.0f deg, pitch %.0f at cast tick %.0f (release %d, launch %d)",
                  60.0F,
                  pitch,
                  tickx,
                  move.releaseTick(),
                  move.launchTick()
               )
            );
         }
      );
      script.waitFor(id + "_launched", game, 0.0F, 3.0F, mc -> castTick(mc) >= move.launchTick() + 2);
      script.action(
         id + "_aim_follows_look",
         game,
         0.0F,
         (mc, s) -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (cast == null) {
               HageQa.result(s, id + "_aim_follows_look", false, "no running cast");
            } else {
               float turned = Mth.wrapDegrees(cast.yaw() - look[0]);
               float pitched = (cast.pitch() - look[2]) * Math.signum(pitch);
               double moved = locked[2] == null ? 0.0 : cast.aim().distanceTo(locked[2]);
               look[1] = cast.yaw();
               locked[0] = cast.aim();
               locked[1] = cast.origin();
               HageQa.result(
                  s,
                  id + "_aim_follows_look",
                  turned >= 5.0F && pitched >= 5.0F && moved > 2.0,
                  String.format(
                     Locale.ROOT,
                     "view turned %.0f and pitched to %.0f: cast yaw %.1f -> %.1f (%+.1f), pitch %.1f -> %.1f, aim moved %.2f blocks",
                     60.0F,
                     pitch,
                     look[0],
                     cast.yaw(),
                     turned,
                     look[2],
                     cast.pitch(),
                     moved
                  )
               );
               Vec3 crosshair = HageQa.onServer(mc, player -> CloverCastService.aim(player, player.level()));
               CloverCastRig rig = CloverCastRig.of(cast);
               CloverMoveSpace space = new CloverMoveSpace(cast.origin().x, cast.groundY(), cast.origin().z, cast.yaw());
               boolean raised = cast.aim().y - cast.groundY() > 1.2;
               double[] goal = rig == null
                  ? new double[]{Double.NaN, Double.NaN, Double.NaN}
                  : space.toWorld(rig.frame(raised ? "target_chest" : "target_feet", move.launchTick()).at());
               Vec3 onAim = raised ? cast.aim() : new Vec3(cast.aim().x, cast.groundY(), cast.aim().z);
               double miss = new Vec3(goal[0], goal[1], goal[2]).distanceTo(onAim);
               HageQa.result(
                  s,
                  id + "_target_on_crosshair",
                  miss <= 0.15 && cast.aim().distanceTo(crosshair) <= 0.75,
                  String.format(
                     Locale.ROOT,
                     "target %s %.2f %.2f %.2f, %.3f from the aim %s (%s); aim %.3f from the server's crosshair %s",
                     raised ? "chest" : "feet",
                     goal[0],
                     goal[1],
                     goal[2],
                     miss,
                     cast.aim(),
                     raised ? "in the air" : "on the ground",
                     cast.aim().distanceTo(crosshair),
                     crosshair
                  )
               );
               turn(mc, rawYaw[0], 0.0F);
            }
         }
      );
      script.check(id + "_one_payload", game, 0.2F, mc -> {
         int n = this.payloads.getOrDefault(id, 0);
         script.log(id + " payloads after second click: " + n);
         return n == 1;
      });
      int[] samples = new int[]{move.glowTick(), move.impactTick(), (move.impactTick() + move.dissipateTick()) / 2};
      String[] names = new String[]{"glow", "impact", "dissipate"};

      for (int i = 0; i < samples.length; i++) {
         int tick = samples[i];
         String name = id + "_" + names[i];
         script.waitFor(name + "_tick", game, 0.0F, 6.0F, mc -> castTick(mc) >= tick);
         script.action(name, game, 0.0F, (mc, s) -> this.sample(mc, s, name, id));
         if (i == 1) {
            script.capture(name, game, 0.05F);
         }
      }

      script.action(
         id + "_aim_stays_locked",
         game,
         0.0F,
         (mc, s) -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            boolean ok = cast != null && off(cast.yaw(), look[1]) < 0.001F && cast.aim().distanceTo(locked[0]) < 1.0E-6;
            HageQa.result(
               s,
               id + "_aim_stays_locked",
               ok,
               cast == null
                  ? "no running cast"
                  : String.format(
                     Locale.ROOT,
                     "look %.1f, cast yaw %.1f (locked %.1f), aim moved %.4f",
                     mc.player.getYRot(),
                     cast.yaw(),
                     look[1],
                     cast.aim().distanceTo(locked[0])
                  )
            );
         }
      );
      script.waitFor(
         id + "_over",
         game,
         0.0F,
         8.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null && CloverActiveCasts.get(mc.player.getId()) == null
      );
      script.action(
         id + "_impact_and_pose",
         game,
         0.2F,
         (mc, s) -> {
            long fired = HageQa.onServer(mc, player -> CloverMoveImpact.count()) - this.impactsBefore.get(id);
            HageQa.result(s, id + "_impact_hook", fired >= 1L, "impacts fired " + fired);
            Vec3 impact = HageQa.onServer(mc, player -> CloverMoveImpact.lastPos());
            float impactYaw = locked[1] == null ? Float.NaN : yawTo(locked[1], impact);
            boolean onLock = locked[0] != null && impact.distanceTo(locked[0]) < 0.5;
            double fromBefore = locked[2] == null ? 0.0 : impact.distanceTo(locked[2]);
            HageQa.result(
               s,
               id + "_impact_at_locked_aim",
               onLock && off(impactYaw, look[1]) <= 1.0F && fromBefore > 2.0,
               String.format(
                  Locale.ROOT,
                  "impact %s, direction %.1f (locked yaw %.1f), %.3f from the client's lock, %.2f from the aim before the turn",
                  impact,
                  impactYaw,
                  look[1],
                  locked[0] == null ? -1.0 : impact.distanceTo(locked[0]),
                  fromBefore
               )
            );
            HageQa.result(s, id + "_cast_pose", this.posed.getOrDefault(id, false), "cast pose applied at a sample tick");
         }
      );
      script.waitFor(id + "_cooldown_over", game, 0.0F, 6.0F, mc -> !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      if (needsSword) {
         script.action(id + "_return_sword", game, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
            if (CloverUnrealSword.held(player)) {
               CloverModeService.keyToggle(player);
            }

            return null;
         }));
         script.waitFor(id + "_sword_returned", game, 0.0F, 15.0F, mc -> !ClientModes.has(mc.player.getId()));
      }
   }

   private void noMoveBook(ClientAudit.Script script, CloverGrimoireItem item, CloverGrimoires.Book book, float at) {
      Class<?> game = ClientAudit.InGame.class;
      this.hold(script, item, book, at);
      script.action(book.id() + "_use", game, 0.2F, (mc, s) -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
      script.action(
         book.id() + "_nothing",
         game,
         1.2F,
         (mc, s) -> {
            int total = this.payloads.values().stream().mapToInt(Integer::intValue).sum();
            boolean cooldown = mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem());
            boolean active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) != null;
            HageQa.result(
               s,
               book.id() + "_does_nothing",
               total == this.expectedPayloads() && !cooldown && !active,
               "payloads " + total + " (expected " + this.expectedPayloads() + "), cooldown " + cooldown + ", cast " + active
            );
         }
      );
   }

   private void hold(ClientAudit.Script script, CloverGrimoireItem item, CloverGrimoires.Book book, float at) {
      Class<?> game = ClientAudit.InGame.class;
      script.action(book.id() + "_give", game, at, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, player -> {
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            return null;
         });
      });
      HageQa.drawBook(script, book.id(), book.id());
      script.waitFor(
         book.id() + "_float_first_person", game, 0.0F, 5.0F, mc -> mc.player.getMainHandItem().is(item) && CloverBookFloatRenderer.drawn(mc.player.getId())
      );
      script.action(book.id() + "_third_person", game, 0.0F, (mc, s) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      script.check(book.id() + "_float_third_person", game, 0.3F, mc -> CloverBookFloatRenderer.drawn(mc.player.getId()));
   }

   private int expectedPayloads() {
      return (int)CloverItems.GRIMOIRES
         .stream()
         .map(i -> ((CloverGrimoireItem)i.get()).book().move())
         .filter(m -> m != null && this.payloads.containsKey(m.id()))
         .count();
   }

   private static void turn(Minecraft mc, float yaw, float pitch) {
      mc.player.setYRot(yaw);
      mc.player.setYHeadRot(yaw);
      mc.player.setXRot(pitch);
   }

   private static float yawTo(Vec3 from, Vec3 to) {
      return CloverAimMath.rotation(new Vec3(to.x - from.x, 0.0, to.z - from.z))[0];
   }

   private static float off(float a, float b) {
      return Math.abs(Mth.wrapDegrees(a - b));
   }

   private static double castTick(Minecraft mc) {
      CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
      return cast == null ? Double.POSITIVE_INFINITY : mc.level.getGameTime() - cast.startTick();
   }

   private void sample(Minecraft mc, ClientAudit.Script s, String name, String moveId) {
      long now = mc.level.getGameTime();
      CastStartPayload active = ClientCasts.active(mc.player.getId(), now);
      CloverCastRigCore rig = active != null && active.moveId().equals(moveId) ? CloverPlayerAnimations.rig(active) : null;
      double poseTick = rig == null ? -1.0 : ClientCasts.poseTick(active, now - active.startTick());
      if (rig != null && poseTick >= rig.poseStart() + 2.0 && poseTick < rig.end()) {
         double angle = this.armAngleFromIdle(mc);
         boolean castPose = this.drawnClip.equals("move:" + moveId) || this.drawnClip.equals("player/keyed_cast");
         boolean ok = castPose && angle >= 1.0;
         this.posed.merge(moveId, ok, Boolean::logicalOr);
         HageQa.result(s, name + "_pose", ok, String.format(Locale.ROOT, "%s submitted, arm direction %.1f degrees from native idle", this.drawnClip, angle));
      }

      CloverActiveCasts.Cast cast = CloverActiveCasts.get(mc.player.getId());
      if (cast != null && cast.source() instanceof CloverMoveCoreVfxSource src) {
         double var21 = cast.tick(mc.level.getGameTime(), 0.0);
         long layers = CloverMoveCore.evaluate(src.move(), var21, src.env(), src.motion()).layers().stream().filter(CloverMoveCore.LayerState::visible).count();
         int quads = CloverMoveVfxRenderer.lastQuads();
         int live = CloverMoveVfxRenderer.lastLive();
         HageQa.result(
            s, name + "_vfx", layers > 0L && quads > 0, String.format(Locale.ROOT, "tick %.0f layers %d quads %d live %d", var21, layers, quads, live)
         );
      } else {
         HageQa.result(s, name + "_live_cast", false, "no running cast in CloverActiveCasts");
      }
   }

   private double armAngleFromIdle(Minecraft mc) {
      if (this.drawnBody == null) {
         return 0.0;
      } else {
         String id = ComboOneMotion.meleeTake("idle");
         double seconds = mc.player.tickCount / 20.0 % ComboOneMotion.locomotionDuration(id);
         ComboOneMotion.Pose neutral = ComboOneMotion.sampleLocomotion(id, seconds, true);
         double maximum = 0.0;

         for (String bone : new String[]{"bipedRightArm", "bipedLeftArm", "bipedRightForearm", "bipedLeftForearm"}) {
            Vector3f actual = new Vector3f(0.0F, -1.0F, 0.0F);
            Vector3f idle = new Vector3f(actual);
            this.drawnBody.transform(bone, new Vector3f(0.0F, 14.0F, 0.0F), actual);
            neutral.transform(bone, new Vector3f(0.0F, 14.0F, 0.0F), idle);
            maximum = Math.max(maximum, Math.toDegrees(actual.angle(idle)));
         }

         return maximum;
      }
   }

   private void locomotion(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("walk_start", game, 0.5F, (mc, s) -> {
         HageQa.onServer(mc, player -> {
            player.getInventory().clearContent();
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.player.setXRot(0.0F);
         this.walking = true;
      });
      script.waitFor("walk_gait", game, 0.5F, 5.0F, mc -> bodyGait("walk"));
      script.action("walk_pose", game, 0.5F, (mc, s) -> gaitResult(mc, s, "walk"));
      script.action("run_start", game, 0.1F, (mc, s) -> this.sprinting = true);
      script.waitFor("run_gait", game, 0.5F, 5.0F, mc -> bodyGait("run"));
      script.action("run_pose", game, 0.5F, (mc, s) -> gaitResult(mc, s, "run"));
      script.capture("run", game, 0.6F);
      this.firstPersonWalk(script);
      script.action("walk_stop", game, 0.7F, (mc, s) -> {
         this.walking = false;
         this.sprinting = false;
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.player.setSprinting(false);
      });
   }

   private void firstPersonWalk(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      Vector3f[] wrists = new Vector3f[2];
      Vector3f[] first = new Vector3f[2];
      long[] frames = new long[1];
      long[] before = new long[1];
      script.action("fp_walk_start", game, 0.1F, (mc, s) -> {
         this.sprinting = false;
         mc.options.keySprint.setDown(false);
         mc.player.setSprinting(false);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CharacterRenderer.observeSleeveDraws((clip, pose, hand) -> {
            if (clip.startsWith("ue_melee_") && clip.contains("_walk_")) {
               for (int i = 0; i < 2; i++) {
                  boolean right = i == 0;
                  if (hand == 0 || hand > 0 == right) {
                     wrists[i] = new Vector3f(right ? 6.0F : -6.0F, 12.0F, 0.0F);
                     pose.transform(right ? "bipedRightForearm" : "bipedLeftForearm", wrists[i], new Vector3f());
                  }
               }

               frames[0]++;
            }
         });
      });
      script.waitFor("fp_native_walk_drawn", game, 0.4F, 6.0F, mc -> frames[0] > 1L && wrists[0] != null && wrists[1] != null);
      script.action("fp_walk_sample", game, 0.0F, (mc, s) -> {
         first[0] = wrists[0];
         first[1] = wrists[1];
         before[0] = frames[0];
      });
      script.action(
         "fp_walk_arm",
         game,
         0.25F,
         (mc, s) -> {
            CharacterRenderer.observeSleeveDraws(null);
            float right = wrists[0].distance(first[0]);
            float left = wrists[1].distance(first[1]);
            HageQa.result(
               s,
               "fp_walk_arm",
               frames[0] > before[0] && right > 0.01 && left > 0.01,
               String.format(Locale.ROOT, "native wrist travel: right %.3f px, left %.3f px", right, left)
            );
         }
      );
   }

   private static boolean bodyGait(String gait) {
      String clip = CharacterRenderer.locomotionDraws().bodyClip();
      return clip.startsWith("ue_melee_") && clip.contains("_" + gait + "_");
   }

   private static void gaitResult(Minecraft mc, ClientAudit.Script s, String name) {
      double speed = Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo) * 20.0;
      String clip = CharacterRenderer.locomotionDraws().bodyClip();
      HageQa.result(s, name + "_clip", bodyGait(name) && speed > 0.1, String.format(Locale.ROOT, "submitted %s, speed %.2f blocks/second", clip, speed));
   }

   private void holdKeys(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && this.walking) {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(this.sprinting);
         if (this.sprinting) {
            mc.player.setSprinting(true);
         }
      }
   }
}
