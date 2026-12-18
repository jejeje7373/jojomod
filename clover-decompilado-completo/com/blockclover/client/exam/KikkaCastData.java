package com.blockclover.client.exam;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.server.packs.resources.ResourceManager;

final class KikkaCastData {
   static final int TRACK_STRIDE = 41;

   private KikkaCastData() {
   }

   private static ByteBuffer data(ResourceManager manager, String id) throws IOException {
      ByteBuffer var3;
      try (GZIPInputStream stream = new GZIPInputStream(manager.open(BlockClover.id("exam/cast/" + id + ".bin.gz")), 65536)) {
         var3 = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
      }

      return var3;
   }

   static KikkaCastData.Extras extras(ResourceManager manager) throws IOException {
      KikkaCastData.Catalog catalog;
      try (BufferedReader reader = manager.openAsReader(BlockClover.id("exam/cast/cast.json"))) {
         catalog = (KikkaCastData.Catalog)new Gson().fromJson(reader, KikkaCastData.Catalog.class);
      }

      FloatBuffer input = data(manager, "people").asFloatBuffer();
      ArrayList<KikkaCastData.Extra> tracks = new ArrayList<>();

      for (KikkaCastData.Track track : catalog.tracks) {
         float[] poses = new float[track.frames * 41];
         input.get(poses);
         tracks.add(new KikkaCastData.Extra(track, track.look == null ? null : CloverAppearance.of(1, track.look), poses));
      }

      float[] crowdPalette = new float[catalog.crowdFrames * 16 * 16];
      input.get(crowdPalette);
      if (input.hasRemaining()) {
         throw new IOException("Unexpected exam cast track length");
      } else {
         return new KikkaCastData.Extras(
            catalog, tracks, catalog.looks.stream().map(m -> CloverAppearance.of(1, (Map<String, String>)m)).toList(), crowdPalette
         );
      }
   }

   private static ByteBuffer take(ByteBuffer src, int bytes) {
      ByteBuffer r = src.slice(src.position(), bytes).order(ByteOrder.LITTLE_ENDIAN);
      src.position(src.position() + bytes);
      return r;
   }

   static KikkaCastData.Rig rig(ResourceManager manager, KikkaCastData.Captain c) throws IOException {
      ByteBuffer input = data(manager, c.id);
      int shapeBytes = (c.rigid + c.clothTicks.length * (c.vertices - c.rigid)) * 8;
      int rigBytes = c.vertices * 12 + c.indices * 2 + (c.finalTick + 1) * c.joints * 48 + shapeBytes;
      if (input.remaining() == rigBytes + 4) {
         if (input.getInt() != 827343691) {
            throw new IOException("Unknown captain rig format " + c.id);
         }

         unpackCloth(input.array(), input.limit() - shapeBytes + c.vertices * 8);
      }

      ByteBuffer uv = take(input, c.vertices * 12);
      ByteBuffer indices = take(input, c.indices * 2);
      float[] joints = new float[(c.finalTick + 1) * c.joints * 12];
      take(input, joints.length * 4).asFloatBuffer().get(joints);
      int stride = (c.vertices - c.rigid) * 4;
      ByteBuffer shapes = take(input, shapeBytes);
      ShortBuffer words = shapes.asShortBuffer();

      for (int i = c.rigid * 4 + stride; i < words.limit(); i++) {
         words.put(i, (short)(words.get(i) + words.get(i - stride)));
      }

      if (!input.hasRemaining() && c.joints <= 15) {
         return new KikkaCastData.Rig(c, uv, indices, joints, shapes);
      } else {
         throw new IOException("Invalid captain rig " + c.id);
      }
   }

   static void unpackCloth(byte[] data, int start) {
      byte[] block = new byte[Math.min(2097152, data.length - start)];

      for (int offset = start; offset < data.length; offset += block.length) {
         int length = Math.min(block.length, data.length - offset);
         System.arraycopy(data, offset, block, 0, length);
         int count = length / 8;

         for (int lane = 0; lane < 8; lane++) {
            for (int i = 0; i < count; i++) {
               data[offset + i * 8 + lane] = block[lane * count + i];
            }
         }
      }
   }

   record Applicant(double x, double z, int variant, double phase, float scale, double turn) {
   }

   record Captain(
      String id,
      String performer,
      String clip,
      double start,
      double end,
      double[] origin,
      int vertices,
      int indices,
      int rigidIndices,
      int joints,
      int rigid,
      int rate,
      int finalTick,
      int[] clothTicks,
      boolean overhead
   ) {
   }

   record Catalog(
      KikkaCastData.Captain[] captains,
      KikkaCastData.Captain[] cueRigs,
      KikkaCastData.Track[] tracks,
      KikkaCastData.Applicant[] crowd,
      List<Map<String, String>> looks,
      List<String> clips,
      int crowdFrames,
      double crowdDuration
   ) {
   }

   record Extra(KikkaCastData.Track track, CloverAppearance appearance, float[] values) {
   }

   record Extras(KikkaCastData.Catalog catalog, List<KikkaCastData.Extra> tracks, List<CloverAppearance> crowdLooks, float[] crowdPalette) {
   }

   record Rig(KikkaCastData.Captain captain, ByteBuffer uv, ByteBuffer indices, float[] joints, ByteBuffer shapes) {
   }

   record Track(String stage, Map<String, String> look, double[] origin, int frames) {
   }
}
