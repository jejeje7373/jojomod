package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.client.qa.scenario.AstaSkillQaDriver;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;

public final class CloverDemonSlayerModel {
   private static final Identifier GEOMETRY = BlockClover.id("vfx_models/moves/asta_demon_slayer_sword/sword.geo.json");
   private static final Identifier TEXTURE = BlockClover.id("textures/moves/asta_demon_slayer_sword/sword.png");
   private static float[] vertices = new float[0];

   private CloverDemonSlayerModel() {
   }

   public static void register(IEventBus bus) {
      RoadFighterPresentation.register(bus);
      AstaSkillQaDriver.register();
      bus.addListener(event -> event.addListener(BlockClover.id("demon_slayer_mesh"), (ResourceManagerReloadListener)resources -> {
         try {
            try (BufferedReader reader = resources.openAsReader(GEOMETRY)) {
               vertices = localVertices(CloverGeoMesh.build(JsonParser.parseReader(reader).getAsJsonObject()), true);
            }
         } catch (IOException var6) {
            throw new UncheckedIOException("Reading Demon-Slayer sword geometry", var6);
         }
      }));
   }

   static float[] localVertices(CloverGeoMesh.Mesh mesh, boolean extruded) {
      int quads = mesh.cubes().stream().mapToInt(cubex -> cubex.quads().size()).sum();
      float[] data = new float[quads * 4 * 8];
      int n = 0;

      for (CloverGeoMesh.Cube cube : mesh.cubes()) {
         for (CloverGeoMesh.Quad quad : cube.quads()) {
            for (int i = 0; i < 4; i++) {
               data[n++] = (float)(-quad.pos()[3 * i]);
               data[n++] = (float)(24.0 - quad.pos()[3 * i + 1]);
               data[n++] = (float)quad.pos()[3 * i + 2];
               data[n++] = (float)(extruded ? (1.0 + quad.uv()[2 * i] * mesh.textureWidth()) / (mesh.textureWidth() + 2) : quad.uv()[2 * i]);
               data[n++] = (float)(extruded ? (1.0 + quad.uv()[2 * i + 1] * mesh.textureHeight()) / (mesh.textureHeight() + 2) : quad.uv()[2 * i + 1]);
               data[n++] = (float)(-quad.normal(i, 0));
               data[n++] = (float)(-quad.normal(i, 1));
               data[n++] = (float)quad.normal(i, 2);
            }
         }
      }

      return data;
   }

   public static void submit(PoseStack stack, SubmitNodeCollector collector, int light, int overlay) {
      collector.submitCustomGeometry(stack, RenderTypes.entityCutout(TEXTURE), (pose, buffer) -> draw(pose, buffer, light, overlay));
   }

   public static Identifier texture() {
      return TEXTURE;
   }

   public static void draw(Pose pose, VertexConsumer buffer, int light, int overlay) {
      draw(vertices, pose, buffer, light, overlay);
   }

   static void draw(float[] data, Pose pose, VertexConsumer buffer, int light, int overlay) {
      for (int n = 0; n < data.length; n += 8) {
         buffer.addVertex(pose, data[n], data[n + 1], data[n + 2])
            .setColor(-1)
            .setUv(data[n + 3], data[n + 4])
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(pose, data[n + 5], data[n + 6], data[n + 7]);
      }
   }
}
