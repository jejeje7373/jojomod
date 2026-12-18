package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FieldArtwork;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmSites;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.registry.CloverAttachments;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

public final class FarmAuraMotionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final FarmSites.Row row = FarmSites.row("f_s1", "tato");
   private final Map<String, FarmAuraMotionScenario.Shot> captures = new LinkedHashMap<>();
   private final Map<String, FarmAuraPixels.Measurement> pixels = new LinkedHashMap<>();
   private final Map<String, FarmAuraPixels.Pose> poses = new LinkedHashMap<>();
   private ResourceKey<Level> originalDimension;
   private GameType originalMode;
   private Vec3 originalPosition;
   private Vec3 strideStart;
   private float originalYaw;
   private float originalPitch;
   private FarmBasket originalBasket;
   private CameraType originalView;
   private boolean originalBob;
   private int direction;
   private int written;

   @Override
   public String description() {
      return "Hoe and spade aura silhouettes on moving first-person and third-person Minecraft cameras";
   }

   @Override
   public long timeoutSeconds() {
      return 160L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Vec3 work = this.row.work().get(0);
      Vec3 ripe = this.row.ripe().get(0);
      Vec3 start = work.add(0.3, 0.08, -2.05);
      NeoForge.EVENT_BUS.addListener(this::walk);
      script.action("visit_tato_row", GAME, 0.0F, (mc, s) -> {
         this.originalView = mc.options.getCameraType();
         this.originalBob = (Boolean)mc.options.bobView().get();
         mc.options.bobView().set(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.originalDimension = p.level().dimension();
            this.originalMode = p.gameMode();
            this.originalPosition = p.position();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            this.originalBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
            return null;
         });
         HageQa.teleport(mc, start.x, start.y, start.z, 0.0F, 32.0F, GameType.ADVENTURE);
      });
      script.waitFor("field_drawn", GAME, 0.1F, 60.0F, HageQa.settled(start.x, start.z, 2));
      script.action("release_hoe", GAME, 0.0F, (mc, s) -> HageFarmingScenario.use(mc, work.add(0.0, 0.13, 0.0), "work"));
      this.waitForTool(script, "hoe");
      this.probe(script, "hoe_close", "hoe", 0.0F);
      this.stride(script, "hoe", 1);
      this.probe(script, "hoe_strafe", "hoe", 0.0F);
      script.action("third_person_hoe", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.faceTool(mc);
      });
      this.probe(script, "hoe_third", "hoe", 0.16F);
      script.waitFor("real_water_step", GAME, 0.0F, 16.0F, mc -> HageFarmingScenario.waiting(mc, "water"));
      script.action("water_furrow", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageFarmingScenario.use(mc, work.add(0.0, 0.13, 0.0), "work");
      });
      script.waitFor("real_harvest_step", GAME, 0.0F, 16.0F, mc -> HageFarmingScenario.waiting(mc, "harvest"));
      Vec3 side = ripe.add(-1.7, 0.09, -1.1);
      script.action("approach_ripe_row_from_the_side", GAME, 0.0F, (mc, s) -> HageQa.teleport(mc, side.x, side.y, side.z, -55.0F, 30.0F, GameType.ADVENTURE));
      script.waitFor("near_spade", GAME, 0.1F, 5.0F, mc -> mc.player.position().distanceToSqr(side) < 0.5);
      script.action("release_spade", GAME, 0.0F, (mc, s) -> HageFarmingScenario.use(mc, ripe.add(0.0, 0.35, 0.0), "ripe"));
      this.waitForTool(script, "harvest");
      this.probe(script, "spade_side", "spade", 0.0F);
      this.stride(script, "spade", -1);
      this.probe(script, "spade_strafe", "spade", 0.0F);
      script.waitFor("harvest_completes", GAME, 0.0F, 14.0F, mc -> ClientFarming.state() != null && ClientFarming.state().visits() == 1);
      script.action(
         "restore_farmer",
         GAME,
         0.0F,
         (mc, s) -> {
            this.stop(mc);
            mc.options.bobView().set(this.originalBob);
            mc.options.setCameraType(this.originalView);
            HageQa.onServer(
               mc,
               p -> {
                  p.setData(CloverAttachments.FARM_BASKET, this.originalBasket);
                  p.setGameMode(this.originalMode);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.originalDimension),
                     this.originalPosition.x,
                     this.originalPosition.y,
                     this.originalPosition.z,
                     Set.of(),
                     this.originalYaw,
                     this.originalPitch,
                     true
                  );
               }
            );
         }
      );
      script.action(
         "measure_rendered_pixels",
         GAME,
         0.0F,
         (mc, s) -> {
            for (String name : this.captures.keySet()) {
               FarmAuraPixels.Measurement m = FarmAuraPixels.measure(s.output().resolve("screenshots"), name, this.poses.get(name));
               this.pixels.put(name, m);
               HageQa.result(
                  s,
                  name + "_visible",
                  m.meshPixels() >= 60 && m.auraPixels() >= 90 && m.crossSections() >= 5,
                  m.meshPixels() + " solid, " + m.auraPixels() + " illuminated pixels"
               );
               HageQa.result(
                  s,
                  name + "_attached",
                  m.litEdgeFraction() >= 0.68 && m.medianCenterOffsetInWidths() <= 0.36,
                  "lit edge fraction " + m.litEdgeFraction() + ", median shell offset in tool widths " + m.medianCenterOffsetInWidths()
               );
               HageQa.result(
                  s,
                  name + "_aligned_to_terrain",
                  m.terrainPrecision() >= 0.975 && m.terrainIoU() + 0.015 >= m.beforeBobIoU(),
                  "inside terrain silhouette "
                     + m.terrainPrecision()
                     + ", terrain IoU "
                     + m.terrainIoU()
                     + ", pre-bob IoU "
                     + m.beforeBobIoU()
                     + ", bob displacement "
                     + m.viewBobPixels()
                     + " px"
               );
               if (!name.equals("hoe_third")) {
                  HageQa.result(
                     s,
                     name + "_painted_surface",
                     m.flatFaceSamples() >= 50 && m.alternatingFaceFraction() < 0.023,
                     m.flatFaceSamples() + " flat-face samples, alternating green fraction " + m.alternatingFaceFraction()
                  );
               }
            }

            double bob = Math.max(this.pixels.get("hoe_strafe").viewBobPixels(), this.pixels.get("spade_strafe").viewBobPixels());
            HageQa.result(s, "walk_bob_rendered", bob >= 1.5, "maximum observed shaft displacement from walk bob " + bob + " px");

            for (String tool : new String[]{"hoe", "spade"}) {
               FarmAuraMotionScenario.Shot a = this.captures.get(tool.equals("hoe") ? "hoe_close" : "spade_side");
               FarmAuraMotionScenario.Shot b = this.captures.get(tool + "_strafe");
               double travel = Math.hypot(a.x - b.x, a.z - b.z);
               HageQa.result(
                  s,
                  tool + "_camera_moved",
                  travel >= 0.3 && b.speed > 0.03 && Math.abs(a.yaw - b.yaw) > 2.0F,
                  "feet travelled " + travel + ", speed " + b.speed + ", yaw " + a.yaw + " to " + b.yaw
               );
            }

            Files.writeString(
               s.output().resolve("field-aura-metrics.json"),
               new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("camera", this.captures, "pixels", this.pixels))
            );
         }
      );
      script.done(GAME, 0.1F);
   }

   private void waitForTool(ClientAudit.Script script, String task) {
      script.waitFor(task + "_began", GAME, 0.0F, 8.0F, mc -> {
         FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
         return motion != null && motion.task().equals(task) && motion.startTick() >= 0L && mc.level.getGameTime() - motion.startTick() >= 6L;
      });
   }

   private void stride(ClientAudit.Script script, String tool, int key) {
      script.action(tool + "_start_walking", GAME, 0.0F, (mc, s) -> {
         this.strideStart = mc.player.position();
         this.direction = key;
      });
      script.waitFor(
         tool + "_walking_and_turning",
         GAME,
         0.0F,
         3.0F,
         mc -> mc.player.position().distanceToSqr(this.strideStart) > 0.16 && mc.player.getDeltaMovement().horizontalDistance() > 0.03
      );
   }

   private void walk(Pre tick) {
      Minecraft mc = Minecraft.getInstance();
      if (this.direction != 0 && mc.player != null) {
         mc.options.keyRight.setDown(this.direction > 0);
         mc.options.keyLeft.setDown(this.direction < 0);
         this.faceTool(mc);
      }
   }

   private void faceTool(Minecraft mc) {
      FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
      if (motion != null && motion.startTick() >= 0L) {
         int cell = Math.clamp((long)((int)((mc.level.getGameTime() - motion.startTick()) / motion.ticks())), 0, 2);
         List<Vec3> strip = motion.task().equals("harvest") ? this.row.ripe() : this.row.work();
         HageFarmingScenario.face(mc, strip.get(cell).add(0.12, 0.76, 0.0));
      }
   }

   private void stop(Minecraft mc) {
      this.direction = 0;
      mc.options.keyRight.setDown(false);
      mc.options.keyLeft.setDown(false);
   }

   private void probe(ClientAudit.Script script, String name, String tool, float delay) {
      script.action(
         name + "_request",
         GAME,
         delay,
         (mc, s) -> {
            if (this.direction == 0) {
               this.faceTool(mc);
            }

            this.written = 0;
            FieldArtwork.probeTool(
               tool,
               (view, plainCameraClip) -> {
                  LocalPlayer player = mc.player;
                  this.poses.put(name, new FarmAuraPixels.Pose(tool, new Matrix4f(CloverBookViewProjection.worldProjection()).mul(view), plainCameraClip));
                  this.captures
                     .put(
                        name,
                        new FarmAuraMotionScenario.Shot(
                           player.getX(),
                           player.getY(),
                           player.getZ(),
                           player.getYRot(),
                           player.getXRot(),
                           player.getDeltaMovement().horizontalDistance(),
                           mc.options.getCameraType().name()
                        )
                     );
                  this.image(mc, s, name + "_scene");
               },
               () -> this.image(mc, s, name + "_tool"),
               () -> {
                  this.image(mc, s, name + "_aura");
                  this.stop(mc);
               }
            );
         }
      );
      script.waitFor(name + "_written", GAME, 0.0F, 7.0F, mc -> this.written == 3);
   }

   private void image(Minecraft mc, ClientAudit.Script script, String name) {
      Screenshot.grab(script.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> this.written++));
   }

   private record Shot(double x, double y, double z, float yaw, float pitch, double speed, String camera) {
   }
}
