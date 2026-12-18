package com.blockclover.client.magic.vfx;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.character.AstaStrainSurface;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.CloverDemonSlayerModel;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverFlankTrail;
import com.blockclover.magic.CloverSwordAbility;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.lwjgl.system.MemoryUtil;

record FlankEchoMesh(int stamp, Identifier texture, GpuBuffer vertices, int indices) implements AutoCloseable {
   @Override
   public void close() {
      this.vertices.close();
   }

   static List<FlankEchoMesh> bake(
      CloverCastRigCore core, CloverCastRigCore.Situation situation, CloverAppearance look, CloverFlankTrail trail, boolean strained
   ) {
      CloverSwordAbility sword = core.sword();
      List<FlankEchoMesh> mesh = new ArrayList<>();

      try {
         for (int stamp = 0; stamp < trail.births().size(); stamp++) {
            double birth = trail.births().get(stamp);
            int side = situation.side();
            double[] route = sword.travel(birth, situation.targetDistance(), side);
            ComboOneMotion.Pose pose = ComboOneMotion.take(core.takePose(birth, situation), true);
            Map<Identifier, FlankEchoMesh.Vertices> sheets = new LinkedHashMap<>();
            PoseStack stack = new PoseStack();
            stack.translate(route[0], situation.feetY() + route[1], route[2]);
            stack.mulPose(Axis.YP.rotation((float)sword.bodyYaw(birth, side)));
            float tension = strained ? AstaStrainSurface.pulse(birth) : 0.0F;
            boolean ready = CharacterRenderer.drawEcho(look, pose, stack, tension, atlas -> sheets.computeIfAbsent(atlas, k -> new FlankEchoMesh.Vertices()));
            if (!ready) {
               mesh.forEach(FlankEchoMesh::close);
               return List.of();
            }

            stack.scale(0.0625F, 0.0625F, 0.0625F);
            stack.mulPose(pose.swordMatrix(new Matrix4f()));
            CloverDemonSlayerModel.draw(stack.last(), sheets.computeIfAbsent(CloverDemonSlayerModel.texture(), k -> new FlankEchoMesh.Vertices()), 0, 0);

            for (Entry<Identifier, FlankEchoMesh.Vertices> entry : sheets.entrySet()) {
               FlankEchoMesh.Vertices vertices = entry.getValue();
               if (vertices.count > 0) {
                  mesh.add(vertices.upload(stamp, entry.getKey()));
               }
            }
         }

         return mesh;
      } catch (RuntimeException var20) {
         mesh.forEach(FlankEchoMesh::close);
         throw var20;
      }
   }

   private static final class Vertices implements VertexConsumer {
      private static final int STRIDE = 6;
      private static final Vector3d LIGHT = new Vector3d(-0.35, 0.8, 0.48).normalize();
      private float[] rows = new float[1536];
      private int count;

      public VertexConsumer addVertex(float x, float y, float z) {
         int i = this.count++ * 6;
         if (i == this.rows.length) {
            this.rows = Arrays.copyOf(this.rows, 2 * this.rows.length);
         }

         this.rows[i] = x;
         this.rows[i + 1] = y;
         this.rows[i + 2] = z;
         return this;
      }

      public VertexConsumer setUv(float u, float v) {
         int i = (this.count - 1) * 6;
         this.rows[i + 3] = u;
         this.rows[i + 4] = v;
         return this;
      }

      public VertexConsumer setNormal(float x, float y, float z) {
         this.rows[this.count * 6 - 1] = (float)(0.78 + 0.22 * Math.max(0.0, LIGHT.dot(x, y, z)));
         return this;
      }

      public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
         this.addVertex(x, y, z).setUv(u, v).setNormal(nx, ny, nz);
      }

      FlankEchoMesh upload(int stamp, Identifier texture) {
         ByteBuffer bytes = MemoryUtil.memAlloc(this.count * 6 * 4).order(ByteOrder.nativeOrder());

         FlankEchoMesh var4;
         try {
            bytes.asFloatBuffer().put(this.rows, 0, this.count * 6);
            var4 = new FlankEchoMesh(stamp, texture, RenderSystem.getDevice().createBuffer(() -> "Flank Lunge posed echo", 32, bytes), this.count / 4 * 6);
         } finally {
            MemoryUtil.memFree(bytes);
         }

         return var4;
      }

      public VertexConsumer setColor(int color) {
         return this;
      }

      public VertexConsumer setColor(int r, int g, int b, int a) {
         return this;
      }

      public VertexConsumer setUv1(int u, int v) {
         return this;
      }

      public VertexConsumer setUv2(int u, int v) {
         return this;
      }

      public VertexConsumer setLineWidth(float w) {
         return this;
      }
   }
}
