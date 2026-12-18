package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.WitchPresentation;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.worldevent.WitchFlight;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.OptionInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class EventWitchArtScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private volatile EventWitchArtScenario.Fixture fixture;
   private volatile int expectedId;
   private int savedFov;
   private CameraType savedCamera;
   private boolean savedHud;
   private long renders;
   private Vec3 baseLens;
   private final Consumer<Post> hold = this::hold;

   @Override
   public String description() {
      return "Broom rider contact, dismount and the ash and thread cast poses on the native portrait renderer";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("close_calendar", ClientAudit.AnyScreen.class, 0.2F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen calendar) {
            calendar.onClose();
         }

         return mc.player != null && mc.gui.screen() == null;
      });
      s.command("creative", GAME, 0.0F, "gamemode creative @p");
      s.command(
         "stage_overworld", GAME, 0.2F, "execute in minecraft:overworld positioned 32.5 0 32.5 positioned over motion_blocking_no_leaves run tp @p ~ ~ ~"
      );
      s.command("daylight", GAME, 0.4F, "time set noon");
      s.command("weather", GAME, 0.4F, "weather clear");
      s.waitFor("fixture_clock_ready", GAME, 0.0F, 90.0F, mc -> mc.level != null && mc.level.getGameTime() >= 360L);
      s.action("register_fixture", GAME, 0.6F, (mc, script) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedHud = mc.gui.hud.isHidden();
         this.savedCamera = mc.options.getCameraType();
         CloverTaskCamera.setQaAllowFirstPerson(true);
         if (!this.savedHud) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            ServerLevel lvl = p.level();
            lvl.getGameRules().set(GameRules.SPAWN_MOBS, false, lvl.getServer());

            for (Mob mob : lvl.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(96.0))) {
               mob.discard();
            }

            return null;
         });
         NeoForge.EVENT_BUS.addListener(Post.class, this.hold);
      });

      for (EventWitchArtScenario.Shot shot : List.of(
         new EventWitchArtScenario.Shot("rider", 0, 31, -1, "rider"),
         new EventWitchArtScenario.Shot("ash_side", 0, 48, 12, "side"),
         new EventWitchArtScenario.Shot("ash_target", 0, 54, 18, "target"),
         new EventWitchArtScenario.Shot("ash_shoulder", 0, 47, 11, "shoulder"),
         new EventWitchArtScenario.Shot("ash_launch", 0, 42, 6, "side"),
         new EventWitchArtScenario.Shot("ash_travel", 0, 49, 13, "side"),
         new EventWitchArtScenario.Shot("thread_side", 1, 110, 16, "side"),
         new EventWitchArtScenario.Shot("thread_target", 1, 110, 16, "target"),
         new EventWitchArtScenario.Shot("thread_launch", 1, 100, 6, "side"),
         new EventWitchArtScenario.Shot("thread_impact", 1, 122, 28, "target"),
         new EventWitchArtScenario.Shot("thread_shoulder", 1, 111, 17, "shoulder"),
         new EventWitchArtScenario.Shot("landing", 1, 256, -1, "rider"),
         new EventWitchArtScenario.Shot("dismount_244", 1, 244, -1, "rider"),
         new EventWitchArtScenario.Shot("dismount_252", 1, 252, -1, "rider"),
         new EventWitchArtScenario.Shot("dismount_260", 1, 260, -1, "rider"),
         new EventWitchArtScenario.Shot("dismount_268", 1, 268, -1, "rider"),
         new EventWitchArtScenario.Shot("dismount_274", 1, 274, -1, "rider"),
         new EventWitchArtScenario.Shot("dismount_280", 1, 280, -1, "rider"),
         new EventWitchArtScenario.Shot("ground", 1, 345, -1, "rider")
      )) {
         for (boolean base : new boolean[]{true, false}) {
            String id = shot.id + (base ? "_base" : "_raid");
            s.action("place_" + id, GAME, 0.3F, (mc, script) -> {
               mc.options.setCameraType(shot.camera.equals("shoulder") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
               if (shot.camera.equals("shoulder")) {
                  CloverClientConfig.previewFraming(new CloverClientConfig.Framing(2.3, 0.9, 1.5));
               } else {
                  CloverClientConfig.clearFramingPreview();
               }

               OptionInstance var10000 = mc.options.fov();
               String s0$ = shot.camera;

               var10000.set(switch (s0$) {
                  case "target" -> 65;
                  case "shoulder" -> 55;
                  default -> 43;
               });
               this.renders = WitchPresentation.propFrames();
               HageQa.onServer(mc, p -> {
                  this.setup(p, shot, base);
                  return null;
               });
            });
            s.waitFor(
               "native_render_" + id,
               GAME,
               0.0F,
               18.0F,
               mc -> mc.level.getEntity(this.expectedId) instanceof CloverPerson
                  && CharacterRenderer.drawnTier(this.expectedId) >= 0
                  && (base || WitchPresentation.propFrames() > this.renders)
            );
            s.action(
               "lens_" + id,
               GAME,
               0.35F,
               (mc, script) -> {
                  Vec3 lens = mc.gameRenderer.mainCamera().position();
                  if (!base && shot.id.equals("rider") && mc.level.getEntity(this.expectedId) instanceof CloverPerson rider) {
                     float left = WitchPresentation.gripError(rider, false);
                     float right = WitchPresentation.gripError(rider, true);
                     HageQa.result(script, "both_palms_on_shaft", left < 0.35F && right < 0.35F, "left " + left + ", right " + right + " model pixels");
                  }

                  if (shot.camera.equals("shoulder")) {
                     Vec3 facing = mc.player.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
                     Vec3 right = new Vec3(-facing.z, 0.0, facing.x);
                     double across = lens.subtract(mc.player.getEyePosition()).dot(right);
                     HageQa.result(script, id + "_right_shoulder", across > 0.1, "lens shift in blocks " + across);
                  }

                  if (base) {
                     this.baseLens = lens;
                  } else {
                     HageQa.result(
                        script, id + "_matched_camera", lens.distanceTo(this.baseLens) < 0.17, "lens delta in blocks " + lens.distanceTo(this.baseLens)
                     );
                  }
               }
            );
            s.capture(id, GAME, 0.3F);
         }
      }

      s.action("restore", GAME, 0.3F, (mc, script) -> {
         script.log("Witch frames with native props " + WitchPresentation.propFrames());
         HageQa.onServer(mc, p -> {
            if (this.fixture != null) {
               this.fixture.actor.discard();
            }

            this.fixture = null;
            return null;
         });
         NeoForge.EVENT_BUS.unregister(this.hold);
         CloverClientConfig.clearFramingPreview();
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.fov().set(this.savedFov);
         mc.options.setCameraType(this.savedCamera);
         if (mc.gui.hud.isHidden() != this.savedHud) {
            mc.gui.hud.toggle();
         }
      });
      s.done(GAME, 0.4F);
   }

   private void setup(ServerPlayer player, EventWitchArtScenario.Shot shot, boolean base) {
      ServerLevel level = player.level();
      int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 32, 32);
      Vec3 center = new Vec3(32.5, y, 32.5);
      WitchFlight.Sample pose = WitchFlight.sample(shot.lane, shot.age);
      Vec3 at = center.add(pose.x(), pose.altitude(), pose.z());
      if (this.fixture != null) {
         this.fixture.actor.discard();
      }

      CloverPerson person = CloverNpcs.spawnPerson(level, "event_witch", at, pose.yaw(), true);
      person.setLook(shot.lane % 2 == 0 ? "event_witch" : "event_witch_thread");
      person.setNoAi(true);
      person.setNoGravity(true);
      BlockPos mark = BlockPos.containing(center);
      this.fixture = new EventWitchArtScenario.Fixture(person, shot, base, center, mark);
      this.expectedId = person.getId();
      refresh(this.fixture);
      Vec3 focus = at.add(0.0, 1.23, 0.0);
      Vec3 dir = focus.subtract(center).multiply(1.0, 0.0, 1.0).normalize();
      Vec3 side = new Vec3(dir.z, 0.0, -dir.x);
      Vec3 eye;
      if (shot.camera.equals("rider")) {
         eye = focus.add(new Vec3(2.7, 1.25, -3.35).yRot((float)Math.toRadians(180.0F - pose.yaw())));
      } else if (shot.camera.equals("side")) {
         double length = focus.distanceTo(center);
         focus = focus.lerp(center, 0.5);
         eye = focus.add(side.scale(length * 1.08 + 2.0)).add(0.0, 2.3, 0.0);
      } else {
         eye = center.add(dir.scale(-4.9)).add(side.scale(1.8)).add(0.0, 1.62, 0.0);
         focus = focus.lerp(center.add(0.0, 0.12, 0.0), shot.camera.equals("target") ? 0.83 : 0.7);
      }

      Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
      Vec3 lens = shot.camera.equals("shoulder") ? eye.add(dir.scale(-2.3)).add(right.scale(0.9)).add(0.0, 1.7, 0.0) : eye;
      Vec3 aim = focus.subtract(lens);
      float yaw = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(aim.y, Math.hypot(aim.x, aim.z))));
      if (shot.camera.equals("shoulder")) {
         pitch = shoulderPlayerPitch(pitch);
      }

      player.getAbilities().flying = true;
      player.onUpdateAbilities();
      player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, Set.of(), yaw, pitch, true);
   }

   static float shoulderPlayerPitch(float targetPitch) {
      float low = -90.0F;
      float high = 90.0F;

      for (int i = 0; i < 16; i++) {
         float player = (low + high) * 0.5F;
         float boom = CloverCameraMath.cameraPitch(player, CloverClientConfig.cameraTilt());
         if (CloverCameraMath.lensPitch(boom, 1.5) < targetPitch) {
            low = player;
         } else {
            high = player;
         }
      }

      return (low + high) * 0.5F;
   }

   private void hold(Post event) {
      EventWitchArtScenario.Fixture f = this.fixture;
      if (f != null && !f.actor.isRemoved() && f.actor.level().getServer() == event.getServer()) {
         refresh(f);
      }
   }

   private static void refresh(EventWitchArtScenario.Fixture f) {
      if (!f.base) {
         long now = f.actor.level().getGameTime();
         long birth = now - f.shot.age;
         f.actor.setWitchFlight(f.shot.lane, birth);
         if (f.shot.castAge >= 0) {
            f.actor.setWitchCast(now - f.shot.castAge, f.target, f.shot.lane % 2 != 0);
            if (f.shot.lane % 2 == 0 && f.shot.castAge >= 7) {
               WitchFlight.Sample released = WitchFlight.sample(f.shot.lane, f.shot.age - f.shot.castAge + 7);
               Vec3 current = f.actor.position();
               f.actor.setPos(f.origin.add(released.x(), released.altitude(), released.z()));
               f.actor.markWitchLaunch();
               f.actor.setPos(current);
            }
         }
      }
   }

   private record Fixture(CloverPerson actor, EventWitchArtScenario.Shot shot, boolean base, Vec3 origin, BlockPos target) {
   }

   private record Shot(String id, int lane, int age, int castAge, String camera) {
   }
}
