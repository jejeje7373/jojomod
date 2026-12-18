package com.blockclover.client.ceremony;

import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookInk;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class CeremonyBookLight {
   private static final float[] NO_VERTICES = new float[0];
   private static final float MIN_GLOW = 0.055F;

   private CeremonyBookLight() {
   }

   static void submit(
      CeremonyVisualData data, CeremonyVisualData.Binding binding, int frame, float mix, Matrix4f model, int id, float strength, float tick, boolean personal
   ) {
      if (!(strength <= 0.055F)) {
         float[] start = binding.boards()[frame];
         float[] end = binding.boards()[Math.min(frame + 1, binding.count())];
         List<List<Vector3f>> surfaces = List.of(board(start, end, 0, mix, model), board(start, end, 12, mix, model));
         CloverBookInk.Mesh ink = personal
            ? foil(data.bookVertices, data.meshes.get(binding.start() + frame), model, mix, binding.foil(), strength * (binding.foilOnly() ? 1.0F : 0.97F))
            : new CloverBookInk.Mesh(binding.foil(), NO_VERTICES, 0);
         CloverBookAura.submit(new CloverBookAuraPose(id, binding.element(), strength, tick, tick, false, binding.foilOnly(), surfaces, 0, ink));
      }
   }

   private static List<Vector3f> board(float[] start, float[] end, int from, float mix, Matrix4f model) {
      ArrayList<Vector3f> corners = new ArrayList<>(4);

      for (int i = from; i < from + 12; i += 3) {
         Vector3f point = new Vector3f(Mth.lerp(mix, start[i], end[i]), Mth.lerp(mix, start[i + 1], end[i + 1]), Mth.lerp(mix, start[i + 2], end[i + 2]));
         corners.add(model.transformPosition(point));
      }

      return corners;
   }

   private static CloverBookInk.Mesh foil(FloatBuffer vertices, CeremonyVisualData.Mesh mesh, Matrix4f model, float mix, Identifier map, float strength) {
      int count = mesh.count() / 3 * 4;
      float[] result = new float[count * 6];
      Vector3f point = new Vector3f();
      int at = 0;

      for (int i = 0; i < mesh.count(); i++) {
         int p = (mesh.first() + i) * 21;
         point.set(
            Mth.lerp(mix, vertices.get(p), vertices.get(p + 15)),
            Mth.lerp(mix, vertices.get(p + 1), vertices.get(p + 16)),
            Mth.lerp(mix, vertices.get(p + 2), vertices.get(p + 17))
         );
         model.transformPosition(point);
         result[at++] = point.x;
         result[at++] = point.y;
         result[at++] = point.z;
         result[at++] = vertices.get(p + 6);
         result[at++] = vertices.get(p + 7);
         result[at++] = strength;
         if (i % 3 == 2) {
            System.arraycopy(result, at - 6, result, at, 6);
            at += 6;
         }
      }

      return new CloverBookInk.Mesh(map, result, count);
   }
}
