package com.blockclover.client.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.magic.book.CloverBookAuraRules;
import com.blockclover.client.magic.book.CloverBookTextures;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.UnlockMomentMotion;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class CeremonyVisualData {
   static final int ACTOR_STRIDE = 25;
   static final int ACTORS = 25;
   static final int BOOK_STRIDE = 8;
   static final int BOOKS = 24;
   static final int BOOK_START = 625;
   static final int PALM_WEIGHTS = 817;
   static final int VERTEX_FLOATS = 21;
   final List<CloverAppearance> cast = new ArrayList<>();
   final Map<String, CeremonyVisualData.Clip> clips = new HashMap<>();
   final List<CeremonyVisualData.Mesh> meshes = new ArrayList<>();
   final Map<String, CeremonyVisualData.Mesh> props = new HashMap<>();
   final List<CeremonyVisualData.Binding> bindings = new ArrayList<>();
   private final Map<String, Integer> awardSurfaces = new HashMap<>();
   private CeremonyVisualData.Binding lastAward;
   private int lastAwardLeaf;
   final List<CeremonyCastMotion.Role> recipients = new ArrayList<>();
   final List<CeremonyVisualData.Personal> personal = new ArrayList<>();
   final double[] starts;
   final Vec3 mark;
   final byte[] vertices;
   final FloatBuffer bookVertices;
   final CeremonyCastMotion actors;

   private static byte[] inflate(CeremonyVisualData.Files files, String id) throws IOException {
      byte[] var3;
      try (GZIPInputStream stream = new GZIPInputStream(files.open(id + ".bin.gz"))) {
         var3 = stream.readAllBytes();
      }

      return var3;
   }

   CeremonyVisualData(ResourceManager manager) throws IOException {
      this((CeremonyVisualData.Files)(name -> manager.open(BlockClover.id("ceremony/" + name))));
   }

   CeremonyVisualData(CeremonyVisualData.Files files) throws IOException {
      this.actors = new CeremonyCastMotion(files);

      JsonObject data;
      try (InputStreamReader reader = new InputStreamReader(files.open("visuals.json"), StandardCharsets.UTF_8)) {
         data = (JsonObject)new Gson().fromJson(reader, JsonObject.class);
      }

      FloatBuffer var16 = ByteBuffer.wrap(inflate(files, "visual_motion")).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();

      for (JsonElement item : data.getAsJsonArray("clips")) {
         JsonObject obj = item.getAsJsonObject();
         int count = obj.get("count").getAsInt();
         int stride = obj.get("stride").getAsInt();
         float[] poses = new float[Math.multiplyExact(count, stride)];
         var16.get(poses);
         this.clips
            .put(
               obj.get("id").getAsString(),
               new CeremonyVisualData.Clip(data.get("frequency").getAsInt(), stride, count, obj.get("seconds").getAsDouble(), poses)
            );
      }

      if (var16.hasRemaining()) {
         throw new IOException("Unexpected ceremony motion data");
      } else {
         this.vertices = inflate(files, "visual_meshes");
         this.bookVertices = ByteBuffer.wrap(this.vertices).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().asReadOnlyBuffer();
         int first = 0;

         for (JsonElement item : data.getAsJsonArray("shapes")) {
            JsonObject obj = item.getAsJsonObject();
            CeremonyVisualData.Mesh mesh = new CeremonyVisualData.Mesh(obj.get("name").getAsString(), first, obj.get("count").getAsInt());
            this.meshes.add(mesh);
            this.props.put(mesh.name, mesh);
            first += mesh.count;
         }

         if (this.vertices.length != first * 21 * 4) {
            throw new IOException("Invalid ceremony mesh size");
         } else {
            for (JsonElement entry : data.getAsJsonArray("awards")) {
               JsonObject award = entry.getAsJsonObject();
               if (award.has("surface")) {
                  this.awardSurfaces.put(award.get("id").getAsString(), award.get("surface").getAsInt());
               }
            }

            for (JsonElement entryx : data.getAsJsonArray("cast")) {
               JsonElement look = entryx.getAsJsonObject().get("look");
               Map<String, String> choices = new LinkedHashMap<>();
               if (!look.isJsonNull()) {
                  look.getAsJsonObject().entrySet().forEach(e -> choices.put((String)e.getKey(), ((JsonElement)e.getValue()).getAsString()));
               }

               this.cast.add(look.isJsonNull() ? null : CloverAppearance.of(1, choices));
            }

            for (JsonElement entryx : data.getAsJsonArray("bindings")) {
               JsonObject o = entryx.getAsJsonObject();
               String id = o.get("id").getAsString();
               int i = this.bindings.size();
               boolean personal = i >= 23;
               String recipient = o.get("recipient").getAsString();
               CeremonyCastMotion.Role role = Arrays.stream(this.actors.sheet.roles())
                  .filter(r -> r.role().equals(recipient))
                  .findFirst()
                  .orElseThrow(() -> new IOException("Unknown ceremony book recipient " + recipient));
               this.recipients.add(role);
               String element = personal ? awardElement(id) : CloverBookAuraRules.element(o.get("element").getAsInt());
               this.bindings
                  .add(
                     new CeremonyVisualData.Binding(
                        id,
                        personal ? CloverBookTextures.color(id) : texture(id),
                        personal ? CloverBookTextures.foil(id) : texture(id),
                        color(o.get("color").getAsString()),
                        i < 23 ? luminance(color(o.get("dye").getAsString())) : 0.0F,
                        i < 23 ? luminance(color(o.get("foil").getAsString())) : 1.0F,
                        element,
                        o.get("start").getAsInt(),
                        o.get("count").getAsInt(),
                        (float[][])new Gson().fromJson(o.get("boards"), float[][].class),
                        (float[][])new Gson().fromJson(o.get("spineBounds"), float[][].class)
                     )
                  );
            }

            for (JsonElement entryx : data.getAsJsonArray("personal")) {
               JsonObject o = entryx.getAsJsonObject();
               this.personal
                  .add(new CeremonyVisualData.Personal(o.get("begin").getAsDouble(), o.get("receipt").getAsDouble(), o.get("flightYaw").getAsDouble()));
            }

            this.starts = (double[])new Gson().fromJson(data.get("starts"), double[].class);
            double[] xyz = (double[])new Gson().fromJson(data.getAsJsonObject("marks").get("player"), double[].class);
            this.mark = new Vec3(xyz[0], xyz[1], xyz[2]);
         }
      }
   }

   CeremonyVisualData.Binding handoff(int leaf, String book) {
      int index = leaf + 20;
      CeremonyVisualData.Binding take = this.bindings.get(index);
      if (book.isEmpty() || book.equals(take.id())) {
         return take;
      } else if (this.lastAward != null && this.lastAwardLeaf == leaf && book.equals(this.lastAward.id())) {
         return this.lastAward;
      } else {
         CloverCastTable.Book edition = CloverCastTable.get().books().stream().filter(b -> b.id().equals(book)).findFirst().orElse(null);
         if (edition == null) {
            return take;
         } else {
            int rgb = edition.glowTint();
            this.lastAward = new CeremonyVisualData.Binding(
               book,
               CloverBookTextures.color(book),
               CloverBookTextures.foil(book),
               new Vector3f((rgb >> 16) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F),
               take.leatherLuma(),
               take.foilLuma(),
               awardElement(book),
               this.awardSurfaces.getOrDefault(book, take.start()),
               take.count(),
               take.boards(),
               take.spineBounds()
            );
            this.lastAwardLeaf = leaf;
            return this.lastAward;
         }
      }
   }

   private static String awardElement(String book) {
      return UnlockMomentMotion.data().elements().getOrDefault(book, "chain");
   }

   static Identifier texture(String id) {
      return BlockClover.id("textures/ceremony/" + id + ".png");
   }

   private static Vector3f color(String hex) {
      int rgb = Integer.parseInt(hex.substring(1), 16);
      return new Vector3f((rgb >> 16) / 255.0F, (rgb >> 8 & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
   }

   private static float luminance(Vector3f rgb) {
      return 0.2126F * rgb.x + 0.7152F * rgb.y + 0.0722F * rgb.z;
   }

   Vec3 bookPosition(CeremonyVisualData.Sample frame, int index, Vec3 feet, double yaw) {
      Vec3 p = frame.point(625 + index * 8);
      if (index != 23) {
         return p;
      } else {
         double c = Math.cos(yaw);
         double s = Math.sin(yaw);
         return p.add(
            (feet.x - this.mark.x + 0.15 * c - 0.58 * s - 0.15) * frame.get(817),
            (feet.y - this.mark.y) * frame.get(818),
            (feet.z - this.mark.z - 0.15 * s - 0.58 * c + 0.58) * frame.get(819)
         );
      }
   }

   record Binding(
      String id,
      Identifier art,
      Identifier foil,
      Vector3f color,
      float leatherLuma,
      float foilLuma,
      String element,
      int start,
      int count,
      float[][] boards,
      float[][] spineBounds
   ) {
      boolean foilOnly() {
         return "chain".equals(this.element);
      }
   }

   record Clip(int hz, int stride, int count, double seconds, float[] values) {
      CeremonyVisualData.Sample at(double t) {
         double p = Math.clamp(t, 0.0, this.seconds) * this.hz;
         int first = Math.min(this.count - 1, (int)p);
         return new CeremonyVisualData.Sample(this.values, first * this.stride, Math.min(this.count - 1, first + 1) * this.stride, (float)(p - first));
      }
   }

   @FunctionalInterface
   interface Files {
      InputStream open(String var1) throws IOException;
   }

   record Mesh(String name, int first, int count) {
   }

   record Personal(double begin, double receipt, double flightYaw) {
   }

   record Sample(float[] values, int a, int b, float fraction) {
      float get(int idx) {
         return this.values[this.a + idx] + (this.values[this.b + idx] - this.values[this.a + idx]) * this.fraction;
      }

      Vec3 point(int idx) {
         return new Vec3(this.get(idx), this.get(idx + 1), this.get(idx + 2));
      }
   }
}
