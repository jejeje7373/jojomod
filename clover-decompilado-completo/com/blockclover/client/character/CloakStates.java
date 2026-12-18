package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.network.CastStartPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

final class CloakStates {
   static final ContextKey<double[]> POSE = new ContextKey(BlockClover.id("cloak_pose"));
   private static final int MAX_TICKS = 5;
   private static final double MAX_MOVE = 4.0;
   private static final int UNSEEN_TICKS = 100;
   private static final double FADE = 0.75;
   private static final Int2ObjectOpenHashMap<CloakStates.State> STATES = new Int2ObjectOpenHashMap();
   private static int frame;

   private CloakStates() {
   }

   static void beginFrame() {
      frame++;
   }

   static void extract(int entityId, CloakMotion.Fit fit, AvatarRenderState state) {
      double reach = CloverClientConfig.cloakMotionDistance();
      Minecraft mc = Minecraft.getInstance();
      if (!(reach <= 0.0) && mc.level != null && mc.level.getEntity(entityId) instanceof LivingEntity entity) {
         Vec3 var18 = mc.gameRenderer.mainCamera().position();
         double dx = state.x - var18.x;
         double dy = state.y - var18.y;
         double dz = state.z - var18.z;
         double fade = Math.min(1.0, (1.0 - Math.sqrt(dx * dx + dy * dy + dz * dz) / reach) / 0.25);
         if (!(fade <= 0.0)) {
            CloakStates.State cloak = (CloakStates.State)STATES.get(entityId);
            if (cloak == null || cloak.entity != entity || cloak.fit != fit) {
               cloak = new CloakStates.State(entity, fit);
               STATES.put(entityId, cloak);
            }

            cloak.unseen = 0;
            if (cloak.frame != frame) {
               cloak.frame = frame;
               CloakMotion.blend(cloak.pose, cloak.previous, cloak.state, Mth.clamp(state.partialTick, 0.0F, 1.0F));

               for (int i = 0; i < 10; i++) {
                  if (i != 6 && i != 8) {
                     cloak.pose[i] = cloak.pose[i] * fade;
                  }
               }
            }

            state.setRenderData(POSE, cloak.pose);
         }
      }
   }

   static void tick() {
      if (!STATES.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         ObjectIterator<CloakStates.State> states = STATES.values().iterator();

         while (states.hasNext()) {
            CloakStates.State cloak = (CloakStates.State)states.next();
            if (cloak.entity.level() == level && !cloak.entity.isRemoved() && ++cloak.unseen <= 100) {
               cloak.step();
            } else {
               states.remove();
            }
         }
      }
   }

   static void leave(int entityId) {
      STATES.remove(entityId);
   }

   static void clear() {
      STATES.clear();
   }

   static double tip(int entityId) {
      CloakStates.State cloak = (CloakStates.State)STATES.get(entityId);
      return cloak == null ? Double.NaN : cloak.state[2];
   }

   private static final class State {
      final LivingEntity entity;
      final CloakMotion.Fit fit;
      final double[] previous = new double[10];
      final double[] state = new double[10];
      final double[] pose = new double[10];
      final double[] input = new double[10];
      int tick;
      int unseen;
      int frame = -1;
      double x;
      double y;
      double z;
      float yaw;
      long cast = Long.MIN_VALUE;

      State(LivingEntity entity, CloakMotion.Fit fit) {
         this.entity = entity;
         this.fit = fit;
         this.rest();
      }

      private void rest() {
         Arrays.fill(this.state, 0.0);
         Arrays.fill(this.previous, 0.0);
         CastStartPayload running = ClientCasts.active(this.entity.getId(), this.entity.level().getGameTime());
         if (running != null) {
            this.cast = running.startTick();
         }

         this.remember();
      }

      private void remember() {
         this.tick = this.entity.tickCount;
         this.x = this.entity.getX();
         this.y = this.entity.getY();
         this.z = this.entity.getZ();
         this.yaw = this.entity.yBodyRot;
      }

      void step() {
         int ticks = this.entity.tickCount - this.tick;
         if (ticks != 0) {
            double dx = this.entity.getX() - this.x;
            double dy = this.entity.getY() - this.y;
            double dz = this.entity.getZ() - this.z;
            if (ticks >= 0 && ticks <= 5 && !(dx * dx + dy * dy + dz * dz > 16.0 * ticks * ticks)) {
               Pose body = this.entity.getPose();
               double rate = body != Pose.STANDING && body != Pose.CROUCHING ? 0.0 : 1.0 / (ticks * 0.05);
               double sin = Mth.sin(this.entity.yBodyRot * (float) (Math.PI / 180.0));
               double cos = Mth.cos(this.entity.yBodyRot * (float) (Math.PI / 180.0));
               this.input[0] = (dz * cos - dx * sin) * rate;
               this.input[1] = -(dx * cos + dz * sin) * rate;
               this.input[2] = this.entity.onGround() ? 0.0 : dy * rate;
               this.input[3] = -Mth.wrapDegrees(this.entity.yBodyRot - this.yaw) * (float) (Math.PI / 180.0) * rate;
               this.input[4] = this.entity.walkAnimation.position() * 0.6662;
               this.input[5] = Math.min(1.0F, this.entity.walkAnimation.speed());
               CastStartPayload running = ClientCasts.active(this.entity.getId(), this.entity.level().getGameTime());
               boolean kick = running != null && running.startTick() != this.cast;
               if (kick) {
                  this.cast = running.startTick();
               }

               this.input[6] = kick ? 1.0 : 0.0;
               this.input[7] = this.entity.getMainArm() == HumanoidArm.RIGHT ? 1.0 : -1.0;
               this.input[8] = this.entity.tickCount;
               this.input[9] = this.entity.getId() % 97 * 0.65;
               System.arraycopy(this.state, 0, this.previous, 0, this.state.length);
               CloakMotion.step(this.state, this.input, this.fit.cloth());
               this.remember();
            } else {
               this.rest();
            }
         }
      }
   }
}
