package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class HageWorldRepairScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 FLOOR = new Vec3(216.5, 110.0, -194.5);
   private static final Vec3 INLAY = new Vec3(226.5, 200.9375, -199.5);
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;
   private CameraType camera;
   private int fov;
   private long startTick;

   @Override
   public String description() {
      return "Tower light in unpaused first-person play and the existing Copperroot floor";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action(
         "enter_tower",
         GAME,
         1.0F,
         (mc, s) -> {
            HageQa.onServer(mc, player -> {
               this.origin = player.level().dimension();
               this.position = player.position();
               this.mode = player.gameMode();
               this.yaw = player.getYRot();
               this.pitch = player.getXRot();
               return null;
            });
            this.fov = (Integer)mc.options.fov().get();
            this.camera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            Vec3 direction = INLAY.subtract(FLOOR.add(0.0, 1.62, 0.0));
            HageQa.teleport(
               mc,
               FLOOR.x,
               FLOOR.y,
               FLOOR.z,
               (float)Math.toDegrees(Math.atan2(-direction.x, direction.z)),
               (float)(-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance()))),
               GameType.ADVENTURE
            );
         }
      );
      script.waitFor("tower_loaded", GAME, 1.0F, 100.0F, HageQa.settled(FLOOR.x, FLOOR.z, 4));
      script.action(
         "standing_on_hall_floor",
         GAME,
         0.25F,
         (mc, s) -> {
            HageQa.result(
               s,
               "grounded_player",
               mc.player.onGround() && !mc.player.isSpectator(),
               "grounded at " + mc.player.blockPosition() + ", FOV " + mc.options.fov().get()
            );
            this.startTick = mc.level.getGameTime();
         }
      );
      script.capture("repair_clover_from_floor", GAME, 1.0F);
      new HageOculusScenario().probePass(script, script.output().resolve("screenshots"), "repair_clover_", 0.01);
      script.action(
         "live_clock",
         GAME,
         1.0F,
         (mc, s) -> HageQa.result(
            s, "normal_time", mc.level.getGameTime() > this.startTick + 8L, "game tick advanced by " + (mc.level.getGameTime() - this.startTick)
         )
      );
      new HagePodiumOculusScenario().addSteps(script);
      HageCopperFloorScenario.addSteps(script);
      script.action(
         "restore",
         GAME,
         1.0F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               player -> {
                  player.setGameMode(this.mode);
                  return player.teleportTo(
                     player.level().getServer().getLevel(this.origin), this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
            mc.options.setCameraType(this.camera);
            mc.options.fov().set(this.fov);
         }
      );
      script.done(GAME, 1.0F);
   }
}
