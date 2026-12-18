package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class WitchBook {
   private static final Map<CloverPerson, WitchBook.Cast> CASTS = new WeakHashMap<>();
   private static final CloverBookInk.Mesh NO_FOIL = new CloverBookInk.Mesh(BlockClover.id("world_event/white.png"), new float[0], 0);
   private static float[] source;
   private static float[][] boards;

   private WitchBook() {
   }

   public static void receive(@Nullable Entity caster, CastStartPayload start) {
      if (caster instanceof CloverPerson witch
         && witch.witchFlightStart() >= 0L
         && start.moveId().startsWith("witch_")
         && !ClientFightGroups.hasGhost(witch.getId())) {
         WitchBook.Curve curve = NpcBookBatch.DATA.witch().get(start.moveId());
         if (curve != null) {
            long age = witch.level().getGameTime() - start.startTick();
            if (age >= -8L && age * 4L < curve.samples().length) {
               WitchBook.Cast old = CASTS.get(witch);
               if (old == null || start.startTick() > old.start()) {
                  CASTS.put(witch, new WitchBook.Cast(start.moveId(), start.startTick()));
               }
            }
         }
      }
   }

   @Nullable
   public static WitchBook.Light sample(CloverPerson witch, double now) {
      WitchBook.Cast cast = CASTS.get(witch);
      if (cast != null) {
         WitchBook.Curve curve = NpcBookBatch.DATA.witch().get(cast.move());
         double age = now - cast.start();
         if (age >= 0.0 && age * 4.0 < curve.samples().length) {
            return light(curve, age);
         }

         if (age * 4.0 >= curve.samples().length) {
            CASTS.remove(witch);
         }
      }

      long start = witch.witchCastStart();
      if (start >= 0L) {
         WitchBook.Curve curvex = NpcBookBatch.DATA.witch().get(witch.witchThread() ? "witch_thread_snare" : "witch_ash_volley");
         double tick = now - start + 4.0;
         if (curvex != null && tick >= 0.0 && tick * 4.0 < curvex.samples().length) {
            return light(curvex, tick);
         }
      }

      CastStartPayload foot = ClientCasts.active(witch.getId(), witch.level().getGameTime());
      if (foot == null) {
         return null;
      } else {
         double t = now - foot.startTick();
         CloverBookAuraLayer.Cast aura = CloverBookAuraLayer.sample(witch.getId(), foot.moveId(), t, t, false);
         return aura == null ? null : new WitchBook.Light(aura.element(), aura.strength(), (float)t);
      }
   }

   @Nullable
   private static WitchBook.Light light(WitchBook.Curve curve, double tick) {
      double index = tick * 4.0;
      int a = (int)index;
      float s = Mth.lerp((float)(index - a), curve.samples()[a], curve.samples()[Math.min(a + 1, curve.samples().length - 1)]);
      return s <= 0.0F ? null : new WitchBook.Light(curve.element(), s, (float)tick);
   }

   public static void submit(int entityId, PoseStack stack, float[] vertices, WitchBook.Light light) {
      if (vertices != source) {
         source = vertices;
         boards = findBoards(vertices);
      }

      if (boards != null) {
         Matrix4f m = stack.last().pose();
         List<List<Vector3f>> surfaces = List.of(surface(m, boards[0]), surface(m, boards[1]));
         CloverBookAura.submit(
            new CloverBookAuraPose(entityId, light.element(), light.strength(), light.tick(), light.tick(), false, false, surfaces, 0, NO_FOIL)
         );
      }
   }

   @Nullable
   private static float[][] findBoards(float[] vertices) {
      float[][] found = new float[2][];

      for (int i = 0; i + 32 <= vertices.length; i += 32) {
         float z = vertices[i + 2];
         float x0 = Float.POSITIVE_INFINITY;
         float x1 = Float.NEGATIVE_INFINITY;
         float y0 = x0;
         float y1 = x1;
         boolean face = true;

         for (int v = i; v < i + 32; v += 8) {
            if (Math.abs(vertices[v + 2] - z) > 0.001F) {
               face = false;
               break;
            }

            x0 = Math.min(x0, vertices[v]);
            x1 = Math.max(x1, vertices[v]);
            y0 = Math.min(y0, vertices[v + 1]);
            y1 = Math.max(y1, vertices[v + 1]);
         }

         if (face && !((x1 - x0) * (y1 - y0) < 16.0F)) {
            int side = z < 0.0F ? 0 : 1;
            if (found[side] == null || Math.abs(z) > Math.abs(found[side][4])) {
               found[side] = new float[]{x0, x1, y0, y1, z};
            }
         }
      }

      return found[0] != null && found[1] != null ? found : null;
   }

   private static List<Vector3f> surface(Matrix4f m, float[] b) {
      return List.of(
         m.transformPosition(new Vector3f(b[0], b[3], b[4])),
         m.transformPosition(new Vector3f(b[1], b[3], b[4])),
         m.transformPosition(new Vector3f(b[1], b[2], b[4])),
         m.transformPosition(new Vector3f(b[0], b[2], b[4]))
      );
   }

   private record Cast(String move, long start) {
   }

   record Curve(String element, float[] samples) {
   }

   public record Light(String element, float strength, float tick) {
   }
}
