package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverBlocks;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

final class HageTreeMeshQa {
   private static final Vec3 RAY = new Vec3(0.91431, 0.28481, 0.58199);

   private HageTreeMeshQa() {
   }

   static void checkLaundryTree(Minecraft mc, ClientAudit.Script script) {
      checkTree(mc, script, new BlockPos(106, 73, 59), new BlockPos(105, 73, 56), new BlockPos(107, 81, 62), 18, 0);
   }

   static void checkCrown(Minecraft mc, ClientAudit.Script script) {
      checkTree(mc, script, new BlockPos(40, 73, 49), new BlockPos(36, 73, 45), new BlockPos(44, 82, 53), 11, 105);
   }

   static BufferedImage laundrySilhouette(Minecraft mc) {
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      BufferedImage mask = new BufferedImage(target.width, target.height, 10);
      Graphics2D ink = mask.createGraphics();

      try {
         ink.setColor(Color.WHITE);
         int[] xs = new int[4];
         int[] ys = new int[4];

         for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(105, 73, 56), new BlockPos(107, 81, 62))) {
            if (mc.level.getBlockState(pos).is((Block)CloverBlocks.BY_ID.get("hage_oak_wood").get())) {
               for (BakedQuad q : HageSurfaceQa.quads(mc, pos, null, true)) {
                  List<Vector3fc> vertices = List.of(q.position0(), q.position1(), q.position2(), q.position3());

                  for (int k = 0; k < vertices.size(); k++) {
                     Vector3fc v = vertices.get(k);
                     Vec3 ndc = mc.gameRenderer.projectPointToScreen(new Vec3(pos.getX() + v.x(), pos.getY() + v.y(), pos.getZ() + v.z()));
                     xs[k] = (int)Math.round((1.0 + ndc.x) * 0.5 * mask.getWidth());
                     ys[k] = (int)Math.round((1.0 - ndc.y) * 0.5 * mask.getHeight());
                  }

                  ink.fillPolygon(xs, ys, 4);
               }
            }
         }
      } finally {
         ink.dispose();
      }

      return mask;
   }

   static void checkFramebuffer(ClientAudit.Script script, String view, BufferedImage mask) throws IOException {
      Path dir = script.output().resolve("screenshots");
      BufferedImage screenshot = ImageIO.read(dir.resolve(view + ".png").toFile());
      if (screenshot != null && mask != null && screenshot.getWidth() == mask.getWidth() && screenshot.getHeight() == mask.getHeight()) {
         int timber = 0;
         int missing = 0;
         WritableRaster raster = mask.getRaster();

         for (int y = 2; y < mask.getHeight() * 0.54; y++) {
            for (int x = 2; x < mask.getWidth() - 2; x++) {
               if (raster.getSample(x, y, 0) != 0
                  && raster.getSample(x - 2, y - 2, 0) != 0
                  && raster.getSample(x + 2, y - 2, 0) != 0
                  && raster.getSample(x - 2, y + 2, 0) != 0
                  && raster.getSample(x + 2, y + 2, 0) != 0) {
                  timber++;
                  int rgb = screenshot.getRGB(x, y);
                  int r = rgb >> 16 & 0xFF;
                  int g = rgb >> 8 & 0xFF;
                  int b = rgb & 0xFF;
                  if (b > r + 18 && g > r + 8 && b > 108) {
                     missing++;
                     screenshot.setRGB(x, y, -64201);
                  }
               }
            }
         }

         boolean ok = timber > mask.getWidth() * mask.getHeight() / 100 && missing <= timber * 0.005;
         if (!ok) {
            ImageIO.write(screenshot, "PNG", dir.resolve(view + "_missing_bark.png").toFile());
         }

         HageQa.result(script, view + "_gpu_silhouette", ok, missing + " sky pixels inside " + timber + " projected bark pixels");
      } else {
         script.fail("Missing or mismatched churchyard framebuffer for " + view);
      }
   }

   private static void checkTree(Minecraft mc, ClientAudit.Script script, BlockPos root, BlockPos min, BlockPos max, int expectedTimbers, int expectedCrowns) {
      Block wood = (Block)CloverBlocks.BY_ID.get("hage_oak_wood").get();
      Block crown = (Block)CloverBlocks.BY_ID.get("hage_oak_crown").get();
      HashMap<BlockPos, List<HageTreeMeshQa.Face>> bark = new HashMap<>();
      HashSet<BlockPos> crowns = new HashSet<>();
      boolean textured = true;

      for (BlockPos cursor : BlockPos.betweenClosed(min, max)) {
         BlockPos pos = cursor.immutable();
         BlockState state = mc.level.getBlockState(pos);
         if (state.is(wood) || state.is(crown)) {
            ArrayList<HageTreeMeshQa.Face> faces = new ArrayList<>();
            int sides = 0;
            int caps = 0;
            int leaves = 0;

            for (BakedQuad q : HageSurfaceQa.quads(mc, pos, null, true)) {
               String name = q.materialInfo().sprite().contents().name().getPath();
               if (!name.equals("block/hage_oak_bark") && !name.equals("block/hage_oak_twig")) {
                  if (!name.equals("block/hage_oak_endgrain")) {
                     if (name.startsWith("block/hage_oak_")) {
                        leaves++;
                     }
                     continue;
                  }

                  caps++;
               } else {
                  sides++;
               }

               faces.add(HageTreeMeshQa.Face.from(q));
            }

            if (state.is(crown)) {
               crowns.add(pos);
               textured &= leaves >= 2 && sides >= 4;
            } else {
               textured &= caps >= 2 && sides == 2 * caps;
            }

            bark.put(pos, faces);
         }
      }

      ArrayDeque<BlockPos> queue = new ArrayDeque<>();
      HashSet<BlockPos> connected = new HashSet<>();
      if (bark.containsKey(root)) {
         queue.add(root);
         connected.add(root);
      }

      while (!queue.isEmpty()) {
         BlockPos pos = queue.remove();

         for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
               for (int dz = -1; dz <= 1; dz++) {
                  if (Math.abs(dx) + Math.abs(dz) <= 1 && (dx != 0 || dy != 0 || dz != 0)) {
                     BlockPos next = pos.offset(dx, dy, dz);
                     if (bark.containsKey(next) && !connected.contains(next)) {
                        Vec3 socket = new Vec3(0.5 + dx * 0.5, dy > 0 ? 1.0 : (dy < 0 ? 0.0 : 0.4), 0.5 + dz * 0.5);
                        if (inside(bark.get(pos), socket) && inside(bark.get(next), socket.subtract(dx, dy, dz))) {
                           connected.add(next);
                           queue.add(next);
                        }
                     }
                  }
               }
            }
         }
      }

      int rootedCrowns = 0;

      for (BlockPos pos : connected) {
         if (crowns.contains(pos)) {
            rootedCrowns++;
         }
      }

      int rootedWood = connected.size() - rootedCrowns;
      String label = expectedCrowns == 0 ? "laundry_oak" : "meadow_oak";
      HageQa.result(
         script,
         label + "_native_mesh",
         textured && rootedWood == expectedTimbers && rootedCrowns == expectedCrowns,
         rootedWood + " rooted timber cells, " + rootedCrowns + " attached crown cells, textured faces=" + textured
      );
   }

   private static boolean inside(List<HageTreeMeshQa.Face> faces, Vec3 point) {
      int crossings = 0;

      for (HageTreeMeshQa.Face face : faces) {
         double towards = face.normal.dot(RAY);
         if (!(Math.abs(towards) < 1.0E-10)) {
            Vec3 origin = point.subtract(face.corner);
            double t = -origin.dot(face.normal) / towards;
            if (!(t <= 0.0)) {
               Vec3 hit = origin.add(RAY.scale(t));
               double u = hit.dot(face.u) / face.u.lengthSqr();
               double v = hit.dot(face.v) / face.v.lengthSqr();
               if (u >= 0.0 && u <= 1.0 && v >= 0.0 && v <= 1.0) {
                  crossings += towards > 0.0 ? 1 : -1;
               }
            }
         }
      }

      return crossings != 0;
   }

   private record Face(Vec3 corner, Vec3 u, Vec3 v, Vec3 normal) {
      static HageTreeMeshQa.Face from(BakedQuad quad) {
         Vec3 corner = vertex(quad.position0());
         Vec3 u = vertex(quad.position1()).subtract(corner);
         Vec3 v = vertex(quad.position3()).subtract(corner);
         return new HageTreeMeshQa.Face(corner, u, v, u.cross(v));
      }

      private static Vec3 vertex(Vector3fc v) {
         return new Vec3(v.x(), v.y(), v.z());
      }
   }
}
