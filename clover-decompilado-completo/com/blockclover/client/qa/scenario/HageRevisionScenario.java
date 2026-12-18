package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;

public final class HageRevisionScenario implements ClientQaScenario {
   private static final List<HageRevisionScenario.View> VIEWS = List.of(
      new HageRevisionScenario.View(
         "meadow_oak",
         new Vec3(30.5, 74.62, 60.5),
         new Vec3(40.5, 77.4, 49.5),
         54,
         new HageRevisionScenario.Probe(41, 77, 50, "hage_oak_wood", "west", 26),
         new HageRevisionScenario.Probe(41, 78, 49, "hage_oak_crown", "west", 80),
         new HageRevisionScenario.Probe(30, 72, 60, "hage_sunlit_grass"),
         new HageRevisionScenario.Probe(30, 73, 60, "hage_meadow_grass_low")
      ),
      new HageRevisionScenario.View(
         "village_birch",
         new Vec3(7.5, 74.62, 96.5),
         new Vec3(20.5, 78.4, 88.5),
         50,
         new HageRevisionScenario.Probe(18, 82, 88, "hage_birch_crown", "east", 13)
      ),
      new HageRevisionScenario.View(
         "church_laundry_tree",
         new Vec3(100.5, 74.62, 66.5),
         new Vec3(106.5, 77.2, 59.5),
         60,
         new HageRevisionScenario.Probe(61, 79, 25, "hage_oak_wood", "west", 31)
      ),
      new HageRevisionScenario.View(
         "church_tree_west",
         new Vec3(98.3, 75.3, 59.7),
         new Vec3(106.5, 77.25, 60.4),
         63,
         new HageRevisionScenario.Probe(106, 73, 59, "hage_oak_wood", "north", 9),
         new HageRevisionScenario.Probe(106, 81, 56, "hage_oak_wood", "east", 29)
      ),
      new HageRevisionScenario.View(
         "church_washing",
         new Vec3(98.7, 76.0, 63.6),
         new Vec3(106.5, 75.55, 62.1),
         58,
         new HageRevisionScenario.Probe(106, 73, 65, "orphanage_washing_line", "east", 0),
         new HageRevisionScenario.Probe(106, 75, 60, "orphanage_washing_line", "east", 1),
         new HageRevisionScenario.Probe(106, 74, 63, "orphanage_washing_line", "east", 10),
         new HageRevisionScenario.Probe(104, 72, 51, "hage_village_earth"),
         new HageRevisionScenario.Probe(103, 72, 57, "hage_village_earth")
      ),
      new HageRevisionScenario.View(
         "golden_meadow",
         new Vec3(-39.5, 73.62, 125.5),
         new Vec3(-9.5, 67.42, 130.9),
         65,
         new HageRevisionScenario.Probe(-40, 71, 125, "hage_soft_sun_grass"),
         new HageRevisionScenario.Probe(-40, 72, 125, "hage_meadow_grass_tall")
      ),
      new HageRevisionScenario.View(
         "overgrown_meadow",
         new Vec3(-29.5, 73.62, 134.5),
         new Vec3(-27.5, 71.42, 118.5),
         62,
         new HageRevisionScenario.Probe(-30, 72, 126, "hage_meadow_grass_tall")
      ),
      new HageRevisionScenario.View(
         "pasture_edge",
         new Vec3(-32.0, 72.86, 133.5),
         new Vec3(-14.8, 72.68, 131.7),
         60,
         new HageRevisionScenario.Probe(-29, 72, 132, "hage_meadow_grass_lush"),
         new HageRevisionScenario.Probe(-30, 72, 133, "hage_meadow_grass")
      ),
      new HageRevisionScenario.View(
         "village_dirt",
         new Vec3(-17.5, 78.5, 8.5),
         new Vec3(7.5, 72.8, -0.5),
         66,
         new HageRevisionScenario.Probe(0, 72, 5, "hage_village_earth"),
         new HageRevisionScenario.Probe(61, 72, 37, "hage_village_earth")
      ),
      new HageRevisionScenario.View("tower_ascent", new Vec3(55.5, 87.8, -126.5), new Vec3(63.0, 91.5, -151.0), 65),
      new HageRevisionScenario.View(
         "ridge_spruce",
         new Vec3(167.5, 100.62, -39.5),
         new Vec3(178.5, 107.7, -55.5),
         50,
         new HageRevisionScenario.Probe(178, 101, -56, "hage_spruce_wood", "north", 9),
         new HageRevisionScenario.Probe(178, 104, -57, "hage_spruce_crown", "south", 11)
      ),
      new HageRevisionScenario.View(
         "lane_gate",
         new Vec3(77.5, 123.0, -181.5),
         new Vec3(119.5, 116.0, -199.5),
         65,
         new HageRevisionScenario.Probe(117, 137, -207, "minecraft:lightning_rod"),
         new HageRevisionScenario.Probe(117, 137, -193, "minecraft:lightning_rod")
      ),
      new HageRevisionScenario.View(
         "lane_join",
         new Vec3(172.5, 111.5, -199.5),
         new Vec3(190.5, 108.0, -199.5),
         68,
         new HageRevisionScenario.Probe(179, 106, -201, "tower_brick"),
         new HageRevisionScenario.Probe(180, 106, -201, "tower_brick"),
         new HageRevisionScenario.Probe(179, 107, -201, "minecraft:air"),
         new HageRevisionScenario.Probe(180, 107, -201, "minecraft:air")
      ),
      new HageRevisionScenario.View(
         "hall_dais",
         new Vec3(223.5, 114.0, -192.5),
         new Vec3(236.5, 114.8, -199.5),
         54,
         new HageRevisionScenario.Probe(236, 113, -201, "ceremony_desk_right_drape", "west", -1),
         new HageRevisionScenario.Probe(226, 109, -200, "hall_flagstone"),
         new HageRevisionScenario.Probe(230, 116, -220, "archive_folios"),
         new HageRevisionScenario.Probe(228, 116, -220, "archive_collections"),
         new HageRevisionScenario.Probe(225, 116, -220, "archive_bindings")
      ),
      new HageRevisionScenario.View(
         "hall_skylight",
         new Vec3(227.0, 111.62, -199.5),
         new Vec3(226.5, 200.0, -199.5),
         32,
         new HageRevisionScenario.Probe(226, 200, -206, "oculus_inlay", "east", 18),
         new HageRevisionScenario.Probe(226, 201, -206, "oculus_ashlar")
      ),
      new HageRevisionScenario.View(
         "skull_reserve",
         new Vec3(-276.6, 135.0, 76.0),
         new Vec3(-390.0, 81.0, 10.0),
         62,
         32,
         new HageRevisionScenario.Probe(-390, 54, 10, "hage_village_earth"),
         new HageRevisionScenario.Probe(-390, 69, 10, "minecraft:air")
      )
   );
   private CameraType camera;
   private int fov;
   private int distance;
   private double fovEffect;
   private boolean hudHidden;
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;
   private final Map<String, BufferedImage> treeMasks = new LinkedHashMap<>();
   private final Map<String, Long> captureTimes = new LinkedHashMap<>();

   @Override
   public String description() {
      return "Hage at the World Lab cameras, with native mesh and terrain checks for the trees, washing, meadow, paths, hall and skull reserve";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("setup", game, 1.0F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.fovEffect = (Double)mc.options.fovEffectScale().get();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.hudHidden = mc.gui.hud.isHidden();
         HageQa.onServer(mc, player -> {
            this.origin = player.level().dimension();
            this.position = player.position();
            this.mode = player.gameMode();
            this.yaw = player.getYRot();
            this.pitch = player.getXRot();
            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fovEffectScale().set(0.0);
         if (!this.hudHidden) {
            mc.gui.hud.toggle();
         }
      });
      script.command("clear_weather", game, 1.1F, "weather clear");
      String singleView = System.getProperty("blockclover.hageQaView", "");
      if (!singleView.isEmpty() && VIEWS.stream().noneMatch(v -> v.name.equals(singleView))) {
         throw new IllegalArgumentException("Unknown Hage QA camera " + singleView);
      } else {
         for (HageRevisionScenario.View view : VIEWS) {
            if (singleView.isEmpty() || view.name.equals(singleView)) {
               script.action("go_" + view.name, game, 1.0F, (mc, s) -> {
                  if (isLaundryView(view.name)) {
                     this.captureTimes.put(view.name, System.currentTimeMillis());
                  }

                  ClientAudit.Script.runCommand(mc, "time set noon");
                  mc.options.fov().set(view.fov);
                  if ((Integer)mc.options.renderDistance().get() != view.distance) {
                     mc.options.renderDistance().set(view.distance);
                     mc.options.broadcastOptions();
                  }

                  Vec3 delta = view.look.subtract(view.eye);
                  float lookYaw = (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
                  float lookPitch = (float)(-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
                  HageQa.teleport(mc, view.eye.x, view.eye.y - 1.62, view.eye.z, lookYaw, lookPitch, GameType.SPECTATOR);
               });
               script.waitFor("loaded_" + view.name, game, 1.0F, 120.0F, HageQa.settled(view.eye.x, view.eye.z, view.distance - 3));
               script.capture(view.name, game, 1.1F);
               script.action("blocks_" + view.name, game, 1.2F, (mc, s) -> {
                  for (HageRevisionScenario.Probe probe : view.probes) {
                     probe.check(mc, s);
                  }

                  HageSurfaceQa.check(view.name, mc, s);
                  if (isLaundryView(view.name)) {
                     this.treeMasks.put(view.name, HageTreeMeshQa.laundrySilhouette(mc));
                  }
               });
            }
         }

         if (singleView.isEmpty() || isLaundryView(singleView)) {
            Path shots = script.output().resolve("screenshots");
            script.waitFor(
               "tree_framebuffers_written",
               game,
               1.0F,
               15.0F,
               mc -> this.captureTimes
                  .entrySet()
                  .stream()
                  .allMatch(entry -> shots.resolve(entry.getKey() + ".png").toFile().lastModified() >= entry.getValue())
            );
         }

         script.action(
            "restore",
            game,
            1.0F,
            (mc, s) -> {
               for (Entry<String, BufferedImage> entry : this.treeMasks.entrySet()) {
                  HageTreeMeshQa.checkFramebuffer(s, entry.getKey(), entry.getValue());
               }

               HageBaked baked = HageWorldgen.baked().getNow(null);
               HageQa.result(
                  s, "all_hage_block_states_resolved", baked != null && baked.misses.isEmpty(), baked == null ? "no baked world" : baked.misses.toString()
               );
               HageQa.onServer(mc, player -> {
                  player.setGameMode(this.mode);
                  ServerLevel level = player.level().getServer().getLevel(this.origin);
                  return player.teleportTo(level, this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true);
               });
               mc.options.setCameraType(this.camera);
               mc.options.fov().set(this.fov);
               mc.options.fovEffectScale().set(this.fovEffect);
               mc.options.renderDistance().set(this.distance);
               mc.options.broadcastOptions();
               if (mc.gui.hud.isHidden() != this.hudHidden) {
                  mc.gui.hud.toggle();
               }
            }
         );
         script.done(game, 2.0F);
      }
   }

   private static boolean isLaundryView(String name) {
      return name.equals("church_tree_west") || name.equals("church_laundry_tree");
   }

   private record Probe(int x, int y, int z, String id, String facing, int section) {
      Probe(int x, int y, int z, String id) {
         this(x, y, z, id, "", -1);
      }

      void check(Minecraft mc, ClientAudit.Script script) {
         BlockPos pos = new BlockPos(this.x, this.y, this.z);
         BlockState state = mc.level.getBlockState(pos);
         String expected = this.id.contains(":") ? this.id : "blockclover:" + this.id;
         boolean matches = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(expected);
         if (!this.facing.isEmpty()) {
            matches &= state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
               && this.facing.equals(((Direction)state.getValue(BlockStateProperties.HORIZONTAL_FACING)).getSerializedName());
         }

         if (this.section >= 0) {
            Property<? extends Comparable<?>> property = state.getBlock().getStateDefinition().getProperty("section");
            matches &= property != null && state.getValue(property).equals(this.section);
         }

         HageQa.result(script, this.id + " at " + pos.toShortString(), matches, state.toString());
      }
   }

   private record View(String name, Vec3 eye, Vec3 look, int fov, int distance, HageRevisionScenario.Probe... probes) {
      View(String name, Vec3 eye, Vec3 look, int fov, HageRevisionScenario.Probe... probes) {
         this(name, eye, look, fov, 14, probes);
      }
   }
}
