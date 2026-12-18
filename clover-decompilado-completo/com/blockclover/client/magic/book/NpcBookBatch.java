package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterOutline;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

final class NpcBookBatch {
   static final NpcBookBatch.Library DATA = (NpcBookBatch.Library)new Gson().fromJson(NpcBookMotion.resource("npc_closed_mesh"), NpcBookBatch.Library.class);
   static final Identifier ATLAS = BlockClover.id("textures/grimoire/npc_closed_atlas.png");
   private final NpcBookBatch.Group carried = new NpcBookBatch.Group();
   private final NpcBookBatch.Group solid = new NpcBookBatch.Group();
   private final NpcBookBatch.Group fading = new NpcBookBatch.Group();
   int books;
   int vertices;
   int batches;
   long encodeNanos;

   void reset() {
      this.carried.size = 0;
      this.solid.size = 0;
      this.fading.size = 0;
      this.books = this.vertices = this.batches = 0;
      this.encodeNanos = 0L;
   }

   void add(NpcBookBatch.Mesh mesh, double x, double y, double z, Quaternionf rotation, double scale, int light, double alpha, boolean held) {
      NpcBookBatch.Group group = alpha < 1.0 ? this.fading : (held ? this.carried : this.solid);
      if (group == this.carried) {
         CharacterOutline.closedBookBounds(x, y, z, scale);
      }

      NpcBookBatch.Draw d = group.next();
      d.mesh = mesh;
      d.x = x;
      d.y = y;
      d.z = z;
      d.rotation.set(rotation);
      d.scale = (float)scale;
      d.light = light;
      d.color = (int)Math.round(255.0 * alpha) << 24 | 16777215;
      this.books++;
      this.vertices = this.vertices + mesh.quads().length * 4;
   }

   void submit(PoseStack base, SubmitNodeCollector collector) {
      this.submit(base, collector, this.carried);
      this.submit(base, collector, this.solid);
      this.submit(base, collector, this.fading);
   }

   private void submit(PoseStack base, SubmitNodeCollector collector, NpcBookBatch.Group group) {
      if (group.size != 0) {
         this.batches++;
         RenderType material = group == this.fading
            ? RenderTypes.entityTranslucent(ATLAS)
            : (group == this.carried ? CharacterOutline.closedBookType(ATLAS) : RenderTypes.entityCutoutCull(ATLAS));
         collector.submitCustomGeometry(base, material, (pose, out) -> {
            long start = NpcBooks.auditing() ? System.nanoTime() : 0L;
            write(pose, out, group);
            if (start != 0L) {
               this.encodeNanos = this.encodeNanos + (System.nanoTime() - start);
            }
         });
      }
   }

   private static void write(Pose pose, VertexConsumer out, NpcBookBatch.Group group) {
      PoseStack stack = new PoseStack();
      stack.mulPose(pose.pose());

      for (int i = 0; i < group.size; i++) {
         NpcBookBatch.Draw d = group.draws.get(i);
         stack.pushPose();
         stack.translate(d.x, d.y, d.z);
         stack.mulPose(d.rotation);
         stack.scale(d.scale, d.scale, d.scale);
         NpcBookBatch.Mesh mesh = d.mesh;
         if (mesh.boardLightFloor() <= 0) {
            for (float[] q : mesh.quads()) {
               quad(stack.last(), out, q, d.light, d.color, 0.0F);
            }
         } else {
            int boardLight = LitBookBoard.packedLight(d.light, mesh.boardLightFloor());

            for (int face = 0; face < mesh.quads().length; face++) {
               boolean litBinding = face == mesh.front() || face == mesh.back() || face == mesh.spine();
               quad(stack.last(), out, mesh.quads()[face], litBinding ? boardLight : d.light, d.color, 0.0F, litBinding);
            }
         }

         stack.popPose();
      }
   }

   static void quad(Pose pose, VertexConsumer out, float[] q, int light, int color, float lift) {
      quad(pose, out, q, light, color, lift, false);
   }

   private static void quad(Pose pose, VertexConsumer out, float[] q, int light, int color, float lift, boolean flatBoard) {
      for (int k = 3; k < q.length; k += 5) {
         VertexConsumer vertex = out.addVertex(pose, q[k] + lift * q[0], q[k + 1] + lift * q[1], q[k + 2] + lift * q[2])
            .setColor(color)
            .setUv(q[k + 3], q[k + 4])
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light);
         if (flatBoard) {
            vertex.setNormal(0.0F, 1.0F, 0.0F);
         } else {
            vertex.setNormal(pose, q[0], q[1], q[2]);
         }
      }
   }

   record Curves(float[] board, float[][] turns) {
      float cover(double open) {
         double index = Math.clamp(open, 0.0, 1.0) * (this.board.length - 1);
         int a = (int)index;
         return Mth.lerp((float)(index - a), this.board[a], this.board[Math.min(a + 1, this.board.length - 1)]);
      }

      float leaf(int i, double flip) {
         if (flip < 0.0) {
            return 0.0F;
         } else {
            double index = Math.clamp(flip / NpcBookMotion.DATA.cast().flipTicks(), 0.0, 1.0) * (this.turns.length - 1);
            int a = (int)index;
            return Mth.lerp((float)(index - a), this.turns[a][i], this.turns[Math.min(a + 1, this.turns.length - 1)][i]);
         }
      }
   }

   private static final class Draw {
      NpcBookBatch.Mesh mesh;
      double x;
      double y;
      double z;
      final Quaternionf rotation = new Quaternionf();
      float scale;
      int light;
      int color;
   }

   private static final class Group {
      final List<NpcBookBatch.Draw> draws = new ArrayList<>();
      int size;

      NpcBookBatch.Draw next() {
         if (this.draws.size() == this.size) {
            this.draws.add(new NpcBookBatch.Draw());
         }

         return this.draws.get(this.size++);
      }
   }

   record Library(Map<String, NpcBookBatch.Mesh> meshes, NpcBookBatch.Curves curves, Map<String, WitchBook.Curve> witch) {
   }

   record Mesh(int front, float[][] quads, float[] sigil, int boardLightFloor, int back, int spine) {
   }
}
