package com.blockclover.client.relic;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverGeoMesh;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.magic.vfx.CloverVfxModels;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.place.DungeonPropLayout;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class DungeonPropRenderer {
   static final double RANGE = 96.0;
   private static final double TOME_SCALE = 0.09375;
   private static final Map<String, DungeonPropRenderer.Mesh[]> MESHES = new HashMap<>();
   private static final Map<String, DungeonPropRenderer.Mesh> TOMES = new HashMap<>();
   private static boolean failed;
   private static Set<String> lastDrawn = Set.of();
   public static volatile boolean qaHidden;

   private DungeonPropRenderer() {
   }

   public static Set<String> lastDrawn() {
      return lastDrawn;
   }

   @SubscribeEvent
   static void reloadListener(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("dungeon_props"), DungeonPropRenderer::reload);
   }

   private static void reload(ResourceManager resources) {
      MESHES.clear();
      TOMES.clear();
      failed = false;

      try {
         DungeonPropLayout layout = TomeLecterns.layout();

         for (DungeonPropLayout.Prop prop : layout.props().values()) {
            DungeonPropRenderer.Mesh near = mesh(resources, prop.id());
            DungeonPropRenderer.Mesh far = Double.isInfinite(prop.lod1From()) ? near : mesh(resources, prop.id() + "_lod1");
            MESHES.put(prop.id(), new DungeonPropRenderer.Mesh[]{near, far});
         }

         for (DungeonPropLayout.Placement p : layout.placements()) {
            if (p.tome() != null) {
               TOMES.put(p.tome(), tome(resources, p.tome()));
            }
         }
      } catch (RuntimeException | IOException var6) {
         failed = true;
         BlockClover.LOGGER.error("Could not load the tome dungeon props", var6);
      }
   }

   private static JsonObject json(ResourceManager resources, Identifier id) throws IOException {
      JsonObject var3;
      try (BufferedReader reader = resources.openAsReader(id)) {
         var3 = JsonParser.parseReader(reader).getAsJsonObject();
      }

      return var3;
   }

   private static DungeonPropRenderer.Mesh mesh(ResourceManager resources, String name) throws IOException {
      CloverGeoMesh.Mesh geo = CloverGeoMesh.build(json(resources, BlockClover.id("geckolib/models/dungeon_props/" + name + ".geo.json")));
      List<float[]> corners = new ArrayList<>();

      for (CloverGeoMesh.Cube cube : geo.cubes()) {
         for (CloverGeoMesh.Quad q : cube.quads()) {
            for (int c = 0; c < 4; c++) {
               corners.add(
                  new float[]{
                     (float)(-q.pos()[c * 3] / 16.0),
                     (float)((24.0 - q.pos()[c * 3 + 1]) / 16.0),
                     (float)(q.pos()[c * 3 + 2] / 16.0),
                     (float)q.uv()[c * 2],
                     (float)q.uv()[c * 2 + 1],
                     (float)(-q.normal(c, 0)),
                     (float)(-q.normal(c, 1)),
                     (float)q.normal(c, 2)
                  }
               );
            }
         }
      }

      return pack(BlockClover.id("textures/dungeon_props/" + name + ".png"), corners);
   }

   private static DungeonPropRenderer.Mesh tome(ResourceManager resources, String id) throws IOException {
      CloverVfxModels.Model model = CloverVfxModels.Model.build(
         json(resources, BlockClover.id("geckolib/models/moves/_cast_source/" + id + ".geo.json")),
         json(resources, BlockClover.id("geckolib/animations/moves/_cast_source/" + id + ".animation.json"))
      );
      List<float[]> corners = new ArrayList<>();
      model.draw(
         "pedestal",
         0.0,
         new Matrix4d(),
         (xyz, st) -> {
            Vector3f a = new Vector3f((float)(xyz[3] - xyz[0]), (float)(xyz[4] - xyz[1]), (float)(xyz[5] - xyz[2]));
            Vector3f n = a.cross((float)(xyz[6] - xyz[0]), (float)(xyz[7] - xyz[1]), (float)(xyz[8] - xyz[2]));
            if (n.lengthSquared() > 1.0E-12F) {
               n.normalize();
            } else {
               n.set(0.0F, 1.0F, 0.0F);
            }

            for (int cx = 0; cx < 4; cx++) {
               corners.add(
                  new float[]{
                     (float)(xyz[cx * 3] * 0.09375),
                     (float)(xyz[cx * 3 + 1] * 0.09375),
                     (float)(xyz[cx * 3 + 2] * 0.09375),
                     (float)(st[cx * 2] / 4.0),
                     (float)st[cx * 2 + 1],
                     n.x,
                     n.y,
                     n.z
                  }
               );
            }
         }
      );
      float[] lo = new float[]{1.0E9F, 1.0E9F, 1.0E9F};
      float[] hi = new float[]{-1.0E9F, -1.0E9F, -1.0E9F};

      for (float[] c : corners) {
         for (int i = 0; i < 3; i++) {
            lo[i] = Math.min(lo[i], c[i]);
            hi[i] = Math.max(hi[i], c[i]);
         }
      }

      for (float[] c : corners) {
         for (int i = 0; i < 3; i++) {
            c[i] -= (lo[i] + hi[i]) / 2.0F;
         }
      }

      return pack(BlockClover.id("textures/moves/_cast_source/" + id + "_lit.png"), corners);
   }

   private static DungeonPropRenderer.Mesh pack(Identifier texture, List<float[]> corners) {
      float[] data = new float[corners.size() * 8];
      float[] box = new float[]{Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

      for (int i = 0; i < corners.size(); i++) {
         float[] c = corners.get(i);
         System.arraycopy(c, 0, data, i * 8, 8);

         for (int k = 0; k < 3; k++) {
            box[k] = Math.min(box[k], c[k]);
            box[k + 3] = Math.max(box[k + 3], c[k]);
         }
      }

      return new DungeonPropRenderer.Mesh(texture, data, box);
   }

   @SubscribeEvent
   static void submit(SubmitCustomGeometryEvent e) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (!failed && !qaHidden && !MESHES.isEmpty() && level != null && level.dimension() == HageWorld.LEVEL && RelicSwitch.onHere()) {
         try {
            CameraRenderState cam = e.getLevelRenderState().cameraRenderState;
            Vec3 eye = cam.pos;
            boolean cull = !CharacterOutline.shaderPackInUse();
            Frustum frustum = cull ? cam.cullFrustum : null;
            Map<Identifier, List<DungeonPropRenderer.Draw>> batches = new LinkedHashMap<>();
            Set<String> drawn = new HashSet<>();

            for (DungeonPropLayout.Placement p : TomeLecterns.layout().placements()) {
               DungeonPropRenderer.Mesh[] tiers = MESHES.get(p.prop());
               if (tiers != null) {
                  double dist = Math.sqrt(eye.distanceToSqr(p.x(), p.y(), p.z()));
                  int tier = DungeonPropLayout.tier(TomeLecterns.layout().props().get(p.prop()), dist);
                  Matrix4f local = new Matrix4f()
                     .translate((float)(p.x() - eye.x), (float)(p.y() - eye.y), (float)(p.z() - eye.z))
                     .rotateY((float)Math.toRadians(p.ry()))
                     .rotateX((float)Math.toRadians(p.rx()))
                     .rotateZ((float)Math.toRadians(p.rz()));
                  if (visible(tiers[tier], local, eye, frustum)) {
                     Matrix3f spin = new Matrix3f()
                        .rotateY((float)Math.toRadians(p.ry()))
                        .rotateX((float)Math.toRadians(p.rx()))
                        .rotateZ((float)Math.toRadians(p.rz()));
                     int light = light(level, p);
                     batches.computeIfAbsent(tiers[tier].texture, t -> new ArrayList<>())
                        .add(new DungeonPropRenderer.Draw(tiers[tier], local, spin, light, p.id() + "#" + tier));
                     if (p.tome() != null && !TomeLecterns.taken(p.tome()) && TOMES.containsKey(p.tome())) {
                        double[] a = TomeLecterns.layout().props().get(p.prop()).tomeAnchor();
                        if (a != null) {
                           DungeonPropRenderer.Mesh tome = TOMES.get(p.tome());
                           Matrix4f at = new Matrix4f(local).translate((float)a[0], (float)a[1], (float)a[2]);
                           batches.computeIfAbsent(tome.texture, t -> new ArrayList<>())
                              .add(new DungeonPropRenderer.Draw(tome, at, spin, light, "tome:" + p.tome()));
                        }
                     }
                  }
               }
            }

            for (Entry<Identifier, List<DungeonPropRenderer.Draw>> batch : batches.entrySet()) {
               List<DungeonPropRenderer.Draw> draws = batch.getValue();
               draws.forEach(d -> drawn.add(d.key));
               CustomGeometryRenderer renderer = (atx, buffer) -> {
                  Matrix4f m = new Matrix4f();
                  Matrix3f turn = new Matrix3f();
                  Vector3f n = new Vector3f();
                  Vector3f v = new Vector3f();

                  for (DungeonPropRenderer.Draw d : draws) {
                     m.set(atx.pose()).mul(d.local);
                     turn.set(atx.normal()).mul(d.turn);
                     float[] data = d.mesh.data;

                     for (int i = 0; i < data.length; i += 8) {
                        m.transformPosition(data[i], data[i + 1], data[i + 2], v);
                        turn.transform(n.set(data[i + 5], data[i + 6], data[i + 7])).normalize();
                        buffer.addVertex(v.x, v.y, v.z)
                           .setColor(-1)
                           .setUv(data[i + 3], data[i + 4])
                           .setOverlay(OverlayTexture.NO_OVERLAY)
                           .setLight(d.light)
                           .setNormal(n.x, n.y, n.z);
                     }
                  }
               };
               e.getSubmitNodeCollector().submitCustomGeometry(e.getPoseStack(), RenderTypes.entityCutout(batch.getKey()), renderer);
            }

            if (!CharacterOutline.renderingShadowPass()) {
               lastDrawn = drawn;
            }
         } catch (RuntimeException var21) {
            failed = true;
            BlockClover.LOGGER.error("Could not draw the tome dungeon props", var21);
         }
      } else {
         lastDrawn = Set.of();
      }
   }

   private static boolean visible(DungeonPropRenderer.Mesh mesh, Matrix4f local, Vec3 eye, @Nullable Frustum frustum) {
      float[] b = mesh.box;
      float x0 = Float.MAX_VALUE;
      float y0 = Float.MAX_VALUE;
      float z0 = Float.MAX_VALUE;
      float x1 = -Float.MAX_VALUE;
      float y1 = -Float.MAX_VALUE;
      float z1 = -Float.MAX_VALUE;
      Vector3f c = new Vector3f();

      for (int i = 0; i < 8; i++) {
         local.transformPosition((i & 1) == 0 ? b[0] : b[3], (i & 2) == 0 ? b[1] : b[4], (i & 4) == 0 ? b[2] : b[5], c);
         x0 = Math.min(x0, c.x);
         y0 = Math.min(y0, c.y);
         z0 = Math.min(z0, c.z);
         x1 = Math.max(x1, c.x);
         y1 = Math.max(y1, c.y);
         z1 = Math.max(z1, c.z);
      }

      double dx = Math.max(0.0F, Math.max(x0, -x1));
      double dy = Math.max(0.0F, Math.max(y0, -y1));
      double dz = Math.max(0.0F, Math.max(z0, -z1));
      return dx * dx + dy * dy + dz * dz > 9216.0
         ? false
         : frustum == null || frustum.isVisible(new AABB(x0 + eye.x, y0 + eye.y, z0 + eye.z, x1 + eye.x, y1 + eye.y, z1 + eye.z));
   }

   private static int light(Level level, DungeonPropLayout.Placement p) {
      int block = 0;
      int sky = 0;
      BlockPos base = BlockPos.containing(p.x(), p.y(), p.z());

      for (int up = 0; up < 3; up++) {
         BlockPos at = base.above(up);
         block = Math.max(block, level.getBrightness(LightLayer.BLOCK, at));
         sky = Math.max(sky, level.getBrightness(LightLayer.SKY, at));
      }

      return LightCoordsUtil.pack(block, sky);
   }

   private record Draw(DungeonPropRenderer.Mesh mesh, Matrix4f local, Matrix3f turn, int light, String key) {
   }

   private record Mesh(Identifier texture, float[] data, float[] box) {
   }
}
