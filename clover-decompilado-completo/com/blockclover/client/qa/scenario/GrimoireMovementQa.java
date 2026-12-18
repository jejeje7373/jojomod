package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;

final class GrimoireMovementQa {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private ResourceKey<Level> homeLevel;
   private Vec3 home;
   private GameType mode;
   private float yaw;
   private float pitch;
   private boolean flying;
   private boolean walking;
   private boolean sprinting;
   private boolean measuring;
   private CloverBookFloatRenderer.MotionSample last;
   private int frames;
   private int stalls;
   private int backsteps;
   private int speedSpikes;
   private double distance;
   private double maxError;

   void addSteps(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(this::holdKeys);
      script.action("stage_flat_walk", GAME, 0.0F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            this.homeLevel = p.level().dimension();
            this.home = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            this.flying = p.getAbilities().flying;
            ServerLevel flat = p.level().getServer().overworld();
            int y = flat.getHeight(Types.MOTION_BLOCKING, 20, 20);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            return p.teleportTo(flat, 20.5, y, 20.5, Set.of(), 0.0F, 0.0F, true);
         });
         CloverBookFloatRenderer.observeMotion(this::sample);
      });
      script.waitFor(
         "flat_ground", GAME, 0.0F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.onGround() && Math.abs(mc.player.getX() - 20.5) < 0.2
      );
      this.movement(script, "walk_first_person", CameraType.FIRST_PERSON, false);
      this.movement(script, "sprint_first_person", CameraType.FIRST_PERSON, true);
      this.movement(script, "sprint_third_person", CameraType.THIRD_PERSON_BACK, true);
      script.action("restore_walk", GAME, 0.0F, (mc, audit) -> {
         this.measuring = this.walking = this.sprinting = false;
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.player.setSprinting(false);
         CloverBookFloatRenderer.observeMotion(null);
         HageQa.onServer(mc, p -> {
            p.setGameMode(this.mode);
            p.getAbilities().flying = this.flying;
            p.onUpdateAbilities();
            return p.teleportTo(p.level().getServer().getLevel(this.homeLevel), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
   }

   private void movement(ClientAudit.Script script, String label, CameraType view, boolean sprint) {
      script.action(label + "_start", GAME, 0.0F, (mc, audit) -> {
         this.walking = true;
         this.sprinting = sprint;
         mc.options.setCameraType(view);
      });
      script.waitFor(label + "_stride", GAME, 1.0F, 8.0F, mc -> mc.player.getDeltaMovement().horizontalDistance() > 0.05 && mc.player.isSprinting() == sprint);
      script.action(label + "_measure", GAME, 0.0F, (mc, audit) -> {
         this.last = null;
         this.frames = this.stalls = this.backsteps = this.speedSpikes = 0;
         this.distance = this.maxError = 0.0;
         this.measuring = true;
      });
      script.waitFor(label + "_travel", GAME, 0.0F, 8.0F, mc -> this.distance >= 5.0 && this.frames >= 10);
      script.capture(label, GAME, 0.0F);
      script.action(
         label + "_continuity",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.measuring = false;
            HageQa.result(
               audit,
               label + "_smooth",
               this.frames >= 10 && this.distance >= 5.0 && this.stalls == 0 && this.backsteps == 0 && this.speedSpikes <= this.frames / 20,
               String.format(
                  Locale.ROOT,
                  "%d moving frames, %.2f blocks, %d held frames, %d reversals, %d speed spikes, %.4f blocks maximum frame displacement error",
                  this.frames,
                  this.distance,
                  this.stalls,
                  this.backsteps,
                  this.speedSpikes,
                  this.maxError
               )
            );
         }
      );
   }

   private void holdKeys(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.walking && mc.player != null) {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(this.sprinting);
         if (this.sprinting) {
            mc.player.setSprinting(true);
         }
      }
   }

   private void sample(CloverBookFloatRenderer.MotionSample next) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (this.measuring && player != null && next.entityId() == player.getId()) {
         CloverBookFloatRenderer.MotionSample prev = this.last;
         this.last = next;
         if (prev != null && prev.firstPerson() == next.firstPerson()) {
            double dt = next.holderTicks() - prev.holderTicks();
            double feetStep = next.feet().z - prev.feet().z;
            if (!(dt < 1.0E-4) && !(dt > 4.0) && !(feetStep < 0.001)) {
               double bookStep = next.book().z - prev.book().z;
               this.frames++;
               this.distance += feetStep;
               if (Math.abs(bookStep) < 1.0E-5) {
                  this.stalls++;
               }

               if (bookStep < -1.0E-4) {
                  this.backsteps++;
               }

               double error = Math.abs(bookStep - feetStep);
               if (error > Math.max(0.006, feetStep * 0.3)) {
                  this.speedSpikes++;
               }

               this.maxError = Math.max(this.maxError, error);
            }
         }
      }
   }
}
