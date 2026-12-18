package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SquadHeadquartersScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private CameraType camera;
   private int distance;
   private int fov;
   private double fovEffect;
   private boolean hidden;
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Nine generated squad estates, entrance-to-room routes, native ground and matched recruit, interior and approach views";
   }

   @Override
   public long timeoutSeconds() {
      return 2400L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      SquadHeadquartersScenario.Site[] sites;
      try (
         GZIPInputStream input = new GZIPInputStream(
            Objects.requireNonNull(this.getClass().getResourceAsStream("/data/blockclover/qa/squad_headquarters.json.gz"))
         );
         InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
      ) {
         sites = (SquadHeadquartersScenario.Site[])new Gson().fromJson(reader, SquadHeadquartersScenario.Site[].class);
      } catch (IOException var23) {
         throw new UncheckedIOException(var23);
      }

      script.action(
         "headquarters_setup",
         GAME,
         0.0F,
         (mc, s) -> {
            this.camera = mc.options.getCameraType();
            this.distance = (Integer)mc.options.renderDistance().get();
            this.fov = (Integer)mc.options.fov().get();
            this.fovEffect = (Double)mc.options.fovEffectScale().get();
            this.hidden = mc.gui.hud.isHidden();
            HageQa.onServer(mc, p -> {
               this.origin = p.level().dimension();
               this.position = p.position();
               this.mode = p.gameMode();
               this.yaw = p.getYRot();
               this.pitch = p.getXRot();
               return null;
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fovEffectScale().set(0.0);
            mc.options.renderDistance().set(10);
            mc.options.broadcastOptions();
            if (!this.hidden) {
               mc.gui.hud.toggle();
            }

            HageQa.result(
               s,
               "nine_sites_and_all_room_markers",
               sites.length == 9 && Arrays.stream(sites).mapToInt(sitex -> sitex.marks.size()).sum() == 96,
               "9 estates, 96 rooms"
            );
         }
      );
      script.command("headquarters_weather", GAME, 0.0F, "weather clear");

      for (SquadHeadquartersScenario.Site site : sites) {
         String siteKey = site.id.replace('-', '_');
         List<SquadHeadquartersScenario.Expected> palette = site.palette.stream().map(SquadHeadquartersScenario.Expected::parse).toList();
         BlockPos middle = site.local(site.size[0] / 2, 6, site.size[2] / 2);
         Vec3 eye = Vec3.atCenterOf(middle);
         KikkaCityScenario.visit(script, siteKey + "_survey", eye, eye.add(0.0, 0.0, -1.0), 57, 7);
         script.action(siteKey + "_check_native_weighted_models", GAME, 0.0F, (mc, s) -> HeadquartersModelsQa.variants(mc, s, site.id));
         script.action(siteKey + "_check_occupied_chunks", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            ServerLevel level = HageQa.hage(p);
            SquadHeadquartersScenario.Checks walk = new SquadHeadquartersScenario.Checks();

            for (int[] row : site.walk) {
               BlockPos pos = site.local(row[0], row[1], row[2]);

               for (int dy = -1; dy <= 1; dy++) {
                  check(level, walk, pos.offset(0, dy, 0), palette.get(row[dy + 4]));
               }
            }

            walk.report(s, siteKey + "_continuous_entrance_routes");
            SquadHeadquartersScenario.Checks details = new SquadHeadquartersScenario.Checks();

            for (int[] row : site.details) {
               check(level, details, site.local(row[0], row[1], row[2]), palette.get(row[3]));
            }

            details.report(s, siteKey + "_architecture_and_standards");
            SquadHeadquartersScenario.Checks rooms = new SquadHeadquartersScenario.Checks();

            for (SquadHeadquartersScenario.Mark mark : site.marks) {
               BlockPos m = site.local(mark.x, mark.y, mark.z);
               BlockState feet = level.getBlockState(m);
               double lift = BuiltInRegistries.BLOCK.getKey(feet.getBlock()).getPath().endsWith("_carpet") ? 0.0625 : 0.0;
               AABB standing = new AABB(m.getX() + 0.2, m.getY() + lift + 0.001, m.getZ() + 0.2, m.getX() + 0.8, m.getY() + lift + 1.8, m.getZ() + 0.8);
               boolean support = !level.getBlockState(m.below()).getCollisionShape(level, m.below()).isEmpty();
               rooms.expect(support && level.noCollision(null, standing), mark.name + " at " + m.toShortString());
            }

            rooms.report(s, siteKey + "_native_standing_room_markers");
            if (site.legacy.length > 0) {
               int[] old = site.legacy;
               HeadquartersSaveQa.check(level, s, site.local(old[0], old[1], old[2]), palette.get(old[3])::matches);
            }

            return null;
         }));

         for (SquadHeadquartersScenario.View v : site.visits) {
            String shot = siteKey + "_" + v.key;
            Vec3 from = new Vec3(v.eye[0], v.eye[1], v.eye[2]);
            Vec3 target = from.add(Vec3.directionFromRotation(v.pitch, v.yaw));
            byte var10000;
            if (v.key.equals("interior")) {
               String ridge = site.id;
               switch (ridge) {
                  case "black-bulls":
                     var10000 = 26;
                     break;
                  case "blue-rose":
                     var10000 = 30;
                     break;
                  default:
                     var10000 = 10;
               }
            } else {
               var10000 = 10;
            }

            int horizon = var10000;
            script.action("view_distance_" + shot, GAME, 0.0F, (mc, s) -> {
               if ((Integer)mc.options.renderDistance().get() != horizon) {
                  mc.options.renderDistance().set(horizon);
                  mc.options.broadcastOptions();
               }
            });
            KikkaCityScenario.visit(script, shot, from, target, 57, 6);
            if (horizon > 10) {
               int[] ridge = site.id.equals("black-bulls") ? new int[]{2546, 1548, 2506, 1536} : new int[]{4538, 535, 4514, 555};
               script.waitFor(
                  "render_visible_hills_" + shot,
                  GAME,
                  0.0F,
                  200.0F,
                  mc -> mc.level != null
                     && mc.level.getChunkSource().hasChunk(ridge[0] >> 4, ridge[1] >> 4)
                     && mc.level.getChunkSource().hasChunk(ridge[2] >> 4, ridge[3] >> 4)
                     && mc.levelRenderer.hasRenderedAllSections()
               );
            }

            script.command("daylight_" + shot, GAME, 0.0F, "time set noon");
            if (v.key.equals("arrival")) {
               if (site.id.equals("black-bulls")) {
                  script.action("black_bulls_positioned_ground_models", GAME, 0.0F, (mc, s) -> HeadquartersModelsQa.grounds(mc, s, site.origin));
               }

               script.action(siteKey + "_check_approach_surface", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
                  SquadHeadquartersScenario.Checks checks = new SquadHeadquartersScenario.Checks();

                  for (List<String> row : site.surface) {
                     BlockPos pos = new BlockPos(Integer.parseInt(row.get(0)), Integer.parseInt(row.get(1)), Integer.parseInt(row.get(2)));
                     check(HageQa.hage(p), checks, pos, SquadHeadquartersScenario.Expected.parse(row.get(3)));
                  }

                  checks.report(s, siteKey + "_approach_columns");
                  return null;
               }));
            }

            script.capture("hq_" + shot, GAME, 1.0F);
         }
      }

      script.action(
         "headquarters_restore",
         GAME,
         0.0F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               p -> {
                  p.setGameMode(this.mode);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.origin), this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
            mc.options.setCameraType(this.camera);
            mc.options.fov().set(this.fov);
            mc.options.fovEffectScale().set(this.fovEffect);
            mc.options.renderDistance().set(this.distance);
            mc.options.broadcastOptions();
            if (mc.gui.hud.isHidden() != this.hidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(GAME, 2.0F);
   }

   private static void check(ServerLevel level, SquadHeadquartersScenario.Checks checks, BlockPos pos, SquadHeadquartersScenario.Expected expected) {
      LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
      if (chunk == null) {
         checks.expect(false, "Unloaded " + pos.toShortString());
      } else {
         BlockState actual = chunk.getBlockState(pos);
         boolean exact = expected.matches(actual);
         checks.expect(exact, exact ? "" : pos.toShortString() + ": expected " + expected + ", got " + actual);
      }
   }

   private static final class Checks {
      int total;
      int failures;
      final List<String> examples = new ArrayList<>();

      void expect(boolean ok, String description) {
         this.total++;
         if (!ok) {
            this.failures++;
            if (this.examples.size() < 5) {
               this.examples.add(description);
            }
         }
      }

      void report(ClientAudit.Script script, String label) {
         HageQa.result(script, label, this.total > 0 && this.failures == 0, this.total - this.failures + "/" + this.total + " " + this.examples);
      }
   }

   private record Expected(String id, Map<String, String> properties) {
      static SquadHeadquartersScenario.Expected parse(String spec) {
         int start = spec.indexOf(91);
         if (start < 0) {
            return new SquadHeadquartersScenario.Expected(spec, Map.of());
         } else {
            Map<String, String> properties = new HashMap<>();

            for (String pair : spec.substring(start + 1, spec.length() - 1).split(",")) {
               int equal = pair.indexOf(61);
               properties.put(pair.substring(0, equal), pair.substring(equal + 1));
            }

            return new SquadHeadquartersScenario.Expected(spec.substring(0, start), properties);
         }
      }

      boolean matches(BlockState state) {
         if (!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(this.id)) {
            return false;
         } else {
            for (Entry<String, String> entry : this.properties.entrySet()) {
               Property<? extends Comparable<?>> property = state.getBlock().getStateDefinition().getProperty(entry.getKey());
               if (property == null || !Objects.equals(property.getValue(entry.getValue()).orElse(null), state.getValue(property))) {
                  return false;
               }
            }

            return true;
         }
      }
   }

   private record Mark(String name, int x, int y, int z) {
   }

   private record Site(
      String id,
      String name,
      String interior,
      int[] origin,
      int[] size,
      List<SquadHeadquartersScenario.View> visits,
      List<SquadHeadquartersScenario.Mark> marks,
      int[][] walk,
      int[][] details,
      int[] legacy,
      List<String> palette,
      List<List<String>> surface
   ) {
      BlockPos local(int x, int y, int z) {
         return new BlockPos(this.origin[0] + x, this.origin[1] + y, this.origin[2] + z);
      }
   }

   private record View(String key, double[] eye, float yaw, float pitch) {
   }
}
