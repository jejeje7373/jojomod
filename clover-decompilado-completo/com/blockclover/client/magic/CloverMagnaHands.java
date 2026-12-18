package com.blockclover.client.magic;

import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveSpace;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

final class CloverMagnaHands {
   private final NavigableMap<Double, CloverMagnaHands.Hands> history = new TreeMap<>();
   @Nullable
   private CloverMagnaHands.Hands current;
   private final Map<Double, CloverMoveCore.Frame> leftFrames = new HashMap<>();
   private final Map<Double, CloverMoveCore.Frame> rightFrames = new HashMap<>();
   @Nullable
   private CloverMoveSpace renderedSpace;

   void record(int playerId, long startTick) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.level.getEntity(playerId) instanceof AbstractClientPlayer player) {
         float var12 = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         double age = (double)(mc.level.getGameTime() - startTick) + var12;
         if (this.current == null || !(Math.abs(age - this.current.age) < 1.0E-6)) {
            ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sampleForRender(player, var12);
            if (frame != null) {
               Vec3 feet = player.getPosition(var12);
               Matrix4d world = new Matrix4d()
                  .translation(feet.x, feet.y, feet.z)
                  .rotateY(Math.toRadians(180.0F - frame.bodyYaw()))
                  .scale(player.getScale() / 16.0);
               if (this.current != null && Math.floor(age) > Math.floor(this.current.age)) {
                  this.history.put(this.current.age, this.current);
                  if (this.history.size() > 128) {
                     this.history.pollFirstEntry();
                  }
               }

               this.current = new CloverMagnaHands.Hands(age, palm(world, frame.pose(), true), palm(world, frame.pose(), false));
               this.leftFrames.clear();
               this.rightFrames.clear();
            }
         }
      }
   }

   private static Matrix4d palm(Matrix4d world, ComboOneMotion.Pose pose, boolean left) {
      String name = left ? "bipedLeftForearm" : "bipedRightForearm";
      Matrix4f skin = pose.boneMatrix(name, 12.0F, new Matrix4f());
      return new Matrix4d(world).mul(new Matrix4d(skin)).translate(left ? -6.0 : 6.0, 12.0, 0.0);
   }

   @Nullable
   CloverMoveCore.Frame at(boolean left, double tick, CloverMoveSpace space) {
      CloverMagnaHands.Hands now = this.current;
      if (now != null && !(tick > now.age + 1.0E-5)) {
         if (!space.equals(this.renderedSpace)) {
            this.leftFrames.clear();
            this.rightFrames.clear();
            this.renderedSpace = space;
         }

         Map<Double, CloverMoveCore.Frame> frames = left ? this.leftFrames : this.rightFrames;
         CloverMoveCore.Frame cached = frames.get(tick);
         if (cached != null) {
            return cached;
         } else {
            Matrix4d hand;
            if (Math.abs(tick - now.age) < 1.0E-5) {
               hand = now.hand(left);
            } else {
               Entry<Double, CloverMagnaHands.Hands> from = this.history.floorEntry(tick);
               if (from == null) {
                  return null;
               }

               Entry<Double, CloverMagnaHands.Hands> to = this.history.higherEntry(from.getKey());
               CloverMagnaHands.Hands end = to == null ? now : to.getValue();
               double span = end.age - from.getKey();
               double t = span <= 0.0 ? 1.0 : Math.clamp((tick - from.getKey()) / span, 0.0, 1.0);
               hand = from.getValue().hand(left).lerp(end.hand(left), t, new Matrix4d());
            }

            CloverMoveCore.Frame frame = new CloverMoveCore.Frame(
               space.toLab(new double[]{hand.m30(), hand.m31(), hand.m32()}),
               dir(hand, space, 1.0, 0.0, 0.0),
               dir(hand, space, 0.0, 1.0, 0.0),
               dir(hand, space, 0.0, 0.0, -1.0)
            );
            frames.put(tick, frame);
            return frame;
         }
      } else {
         return null;
      }
   }

   private static double[] dir(Matrix4d hand, CloverMoveSpace space, double x, double y, double z) {
      Vector3d v = hand.transformDirection(new Vector3d(x, y, z)).normalize();
      return space.dirToLab(new double[]{v.x, v.y, v.z});
   }

   static CloverMoveCore.Frame carry(CloverMoveCore.Frame bat, CloverMoveCore.Frame authored, CloverMoveCore.Frame hand) {
      return new CloverMoveCore.Frame(
         carryPoint(bat.at(), authored, hand),
         changeBasis(bat.right(), authored, hand),
         changeBasis(bat.up(), authored, hand),
         changeBasis(bat.forward(), authored, hand)
      );
   }

   static double[] carryPoint(double[] point, CloverMoveCore.Frame authored, CloverMoveCore.Frame hand) {
      double[] offset = new double[]{point[0] - authored.at()[0], point[1] - authored.at()[1], point[2] - authored.at()[2]};
      double[] p = changeBasis(offset, authored, hand);

      for (int n = 0; n < 3; n++) {
         p[n] += hand.at()[n];
      }

      return p;
   }

   private static double[] changeBasis(double[] p, CloverMoveCore.Frame old, CloverMoveCore.Frame next) {
      double x = dot(p, old.right());
      double y = dot(p, old.up());
      double z = dot(p, old.forward());
      double[] out = new double[3];

      for (int n = 0; n < 3; n++) {
         out[n] = x * next.right()[n] + y * next.up()[n] + z * next.forward()[n];
      }

      return out;
   }

   private static double dot(double[] a, double[] b) {
      return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
   }

   private record Hands(double age, Matrix4d left, Matrix4d right) {
      Matrix4d hand(boolean offhand) {
         return offhand ? this.left : this.right;
      }
   }
}
