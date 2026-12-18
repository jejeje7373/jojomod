package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverCameraSetupScreen;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.light.AdaptiveSight;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.NpcLooks;
import com.blockclover.worldgen.CloverFirstDungeon;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class AdaptiveSightScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> CAMERA_UI = CloverCameraSetupScreen.class;
   private static final int CAVE_X = 200;
   private static final int CAVE_Y = 22;
   private static final int CAVE_Z = 200;
   private ResourceKey<Level> origin;
   private Vec3 savedPos;
   private GameType savedMode;
   private float savedYaw;
   private float savedPitch;
   private CameraType savedCamera;
   private int savedFov;
   private int savedDistance;
   private boolean savedHudHidden;
   private int savedAdaptivePercent;
   private final List<Entity> spawnedFighters = new ArrayList<>();
   private final boolean edges;
   @Nullable
   private Map<String, NpcLooks.Look> fixtureLooks;
   private boolean caveBuilt;
   private final BlockState[] savedLampBlocks = new BlockState[2];
   private final BlockPos[] lampPos = new BlockPos[2];
   private float walkMinWeight;
   private float walkMaxWeight;
   private static final double WALK_X0 = -33.5;
   private static final int WALK_STEPS = 12;
   private static final double WALK_Z = 10.5;
   private static final int LAMP_X = -28;
   private static final int LAMP_Z = 12;

   public AdaptiveSightScenario() {
      this(false);
   }

   public AdaptiveSightScenario(boolean edges) {
      this.edges = edges;
   }

   @Override
   public String description() {
      return this.edges
         ? "Adaptive Sight silhouettes in the First Dungeon, Hage at night and the Vault, plain and Solas"
         : "Adaptive Sight across Demon Skull, First Dungeon, Cave, Hage Midnight and Noon (Plain + Solas V3.7b)";
   }

   @Override
   public long timeoutSeconds() {
      return 1200L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("player_ready", ClientAudit.AnyScreen.class, 0.0F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         return mc.gui.screen() == null && mc.player != null && mc.player.isAlive() && mc.player.tickCount >= 20;
      });
      script.action("save_state", ClientAudit.InLevel.class, 0.3F, (mc, s) -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         this.savedCamera = mc.options.getCameraType();
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedDistance = (Integer)mc.options.renderDistance().get();
         this.savedHudHidden = mc.gui.hud.isHidden();
         this.savedAdaptivePercent = CloverClientConfig.savedAdaptiveSight();
         if (this.edges) {
            this.fixtureLooks = OutlineRaceChecks.installNpcLooks();
         }

         HageQa.onServer(mc, p -> {
            this.origin = p.level().dimension();
            this.savedPos = p.position();
            this.savedMode = p.gameMode();
            this.savedYaw = p.getYRot();
            this.savedPitch = p.getXRot();
            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(72);
         mc.options.renderDistance().set(12);
         mc.options.broadcastOptions();
         if (!this.savedHudHidden) {
            mc.gui.hud.toggle();
         }

         if (CharacterOutline.shaderPackInUse()) {
            shaders(false);
         }
      });
      script.waitFor("plain_active", GAME, 0.4F, 60.0F, mc -> !CharacterOutline.shaderPackInUse());
      this.runSuite(script, "plain", false);
      script.action("enable_solas", GAME, 0.3F, (mc, s) -> shaders(true));
      script.waitFor("solas_active", GAME, 1.0F, 120.0F, mc -> CharacterOutline.shaderPackInUse());
      this.runSuite(script, "solas", true);
      script.action(
         "restore_state",
         GAME,
         0.3F,
         (mc, s) -> {
            AdaptiveSight.setGpuTimingEnabled(false);
            AdaptiveSight.setQaOverride(null, false);
            if (CharacterOutline.shaderPackInUse()) {
               shaders(false);
            }

            HageQa.onServer(
               mc,
               p -> {
                  this.clearFighters();
                  p.setGameMode(this.savedMode);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.origin),
                     this.savedPos.x,
                     this.savedPos.y,
                     this.savedPos.z,
                     Set.of(),
                     this.savedYaw,
                     this.savedPitch,
                     true
                  );
               }
            );
            CloverClientConfig.saveAdaptiveSight(this.savedAdaptivePercent);
            mc.options.setCameraType(this.savedCamera);
            mc.options.fov().set(this.savedFov);
            mc.options.renderDistance().set(this.savedDistance);
            mc.options.broadcastOptions();
            if (mc.gui.hud.isHidden() != this.savedHudHidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(ClientAudit.InLevel.class, 0.6F);
   }

   private void runSuite(ClientAudit.Script script, String prefix, boolean solas) {
      if (this.edges) {
         this.edgeViews(script, prefix, solas);
      } else {
         this.visitPlace(script, prefix + "_demon_skull", -432.5, 55.0, 10.5, -421.5, 55.0, 10.5, 62, 46, "midnight", false);
         this.capturePair(script, prefix, "demon_skull", solas, true);
         if (solas) {
            script.action("solas_gpu_timer_start", GAME, 0.1F, (mc, s) -> {
               AdaptiveSight.setQaOverride(70, true);
               AdaptiveSight.setGpuTimingEnabled(true);
            });
            script.waitFor("solas_gpu_timer_samples", GAME, 1.5F, 15.0F, mc -> {
               AdaptiveSight.Stats st = AdaptiveSight.stats();
               return !st.gpuTimingAvailable() || st.gpuSamples() >= 20L;
            });
            script.action(
               "solas_gpu_timer_report",
               GAME,
               0.1F,
               (mc, s) -> {
                  AdaptiveSight.Stats st = AdaptiveSight.stats();
                  AdaptiveSight.setGpuTimingEnabled(false);
                  RenderTarget main = mc.gameRenderer.mainRenderTarget();
                  int w = main.width;
                  int h = main.height;
                  double scale1440 = 3686400.0 / Math.max(1.0, (double)w * h);
                  double est1440 = st.gpuMeanMs() * scale1440;
                  s.log(
                     String.format(
                        Locale.ROOT,
                        "GPU timing (%dx%d): avail=%s samples=%d mean=%.4f ms max=%.4f ms est2560x1440=%.4f ms dhDepth=%s",
                        w,
                        h,
                        st.gpuTimingAvailable(),
                        st.gpuSamples(),
                        st.gpuMeanMs(),
                        st.gpuMaxMs(),
                        est1440,
                        st.dhDepthUsed()
                     )
                  );
                  HageQa.result(
                     s, "solas_post_pass_healthy", !st.postDisabled() && st.postPasses() > 0L, "passes=" + st.postPasses() + " disabled=" + st.postDisabled()
                  );
               }
            );
         }

         Vec3 dungCam = CloverFirstDungeon.point(45.5, -19.0, 133.5);
         Vec3 dungFighter = CloverFirstDungeon.point(45.5, -19.0, 121.5);
         this.visitPlace(
            script,
            prefix + "_first_dungeon",
            dungCam.x,
            dungCam.y,
            dungCam.z,
            dungFighter.x,
            dungFighter.y,
            dungFighter.z,
            (int)dungCam.y + 3,
            (int)dungCam.y - 3,
            "midnight",
            false
         );
         this.capturePair(script, prefix, "first_dungeon", solas, true);
         this.visitPlace(script, prefix + "_cave", 200.5, 22.0, 200.5, 200.5, 22.0, 211.5, 24, 20, "midnight", true);
         this.capturePair(script, prefix, "cave", solas, true);
         this.visitPlace(script, prefix + "_torch", 200.5, 22.0, 200.5, 200.5, 22.0, 212.5, 24, 20, "midnight", true);
         script.action(prefix + "_torch_place", GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            hage.setBlock(new BlockPos(201, 22, 202), Blocks.STONE.defaultBlockState(), 3);
            hage.setBlock(new BlockPos(201, 23, 202), Blocks.TORCH.defaultBlockState(), 3);
            return null;
         }));
         this.captureEased(script, prefix, "torch", solas);
         script.action(prefix + "_torch_remove", GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            hage.setBlock(new BlockPos(201, 23, 202), Blocks.AIR.defaultBlockState(), 3);
            hage.setBlock(new BlockPos(201, 22, 202), Blocks.AIR.defaultBlockState(), 3);
            return null;
         }));
         this.visitPlace(script, prefix + "_hage_midnight", -32.5, 72.0, 10.5, -21.5, 72.0, 10.5, 82, 62, "midnight", false);
         this.capturePair(script, prefix, "hage_midnight", solas, true);
         this.walkPastLamp(script, prefix, solas);
         this.verifyCameraSetupScreen(script, prefix);
         this.visitPlace(script, prefix + "_noon", -32.5, 72.0, 10.5, -21.5, 72.0, 10.5, 82, 62, "noon", false);
         this.capturePair(script, prefix, "noon", solas, false);
      }
   }

   private void edgeViews(ClientAudit.Script s, String prefix, boolean solas) {
      Vec3 room = CloverFirstDungeon.point(45.5, -19.0, 133.5);

      for (String place : List.of("dungeon", "street")) {
         boolean night = place.equals("street");
         String id = prefix + "_" + place;
         Vec3 pos = night ? new Vec3(-32.5, 72.0, 10.5) : room;
         double dx = night ? 2.7 : -2.7;
         s.action(id + "_profile", GAME, 0.0F, (mc, audit) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(52);
         });
         this.visitPlace(s, id, pos.x, pos.y, pos.z, pos.x + dx, pos.y, pos.z, (int)pos.y + (night ? 10 : 3), (int)pos.y - 5, "midnight", false);
         s.waitFor(
            id + "_subjects",
            GAME,
            0.8F,
            15.0F,
            mc -> mc.level
                     .getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(7.0), n -> n.look().equals("resident:outline_qa_race_elf"))
                     .size()
                  == 1
               && !mc.level.getEntitiesOfClass(Entity.class, mc.player.getBoundingBox().inflate(7.0), n -> n.getType() == EntityTypes.SHEEP).isEmpty()
         );
         this.capturePair(s, prefix, place, solas, true);
         s.action(id + "_shoulder", GAME, 0.0F, (mc, audit) -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.fov().set(66);
         });
         this.capturePair(s, prefix, place + "_player", solas, true);
      }

      s.action(prefix + "_vault_move", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.clearFighters();
         return p.teleportTo(HageQa.hage(p), -15.5, 91.1, -333.5, Set.of(), 99.0F, 3.0F, true);
      }));
      s.waitFor(prefix + "_vault_ready", GAME, 1.0F, 90.0F, HageQa.settled(-15.5, -333.5, 2));
      this.capturePair(s, prefix, "vault", solas, true);

      for (double west : new double[]{-356.5, -177.5}) {
         String stop = prefix + "_horizon_" + (int)(-west);
         s.action(stop, GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            double y = findFloor(hage, (int)Math.floor(west), 39, 100, 60, 72.0);
            return p.teleportTo(hage, west, y, 39.5, Set.of(), 104.0F, -10.0F, true);
         }));
         s.waitFor(stop + "_ready", GAME, 2.0F, 90.0F, HageQa.settled(west, 39.5, 3));
      }

      for (int i = 0; i < 2; i++) {
         String place = i == 0 ? "skull" : "fields";
         double x = i == 0 ? -289.5 : -32.5;
         double z = i == 0 ? 38.5 : 93.5;
         s.action(prefix + "_" + place + "_move", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            double y = findFloor(hage, (int)Math.floor(x), (int)Math.floor(z), 99, 60, 72.0);
            return p.teleportTo(hage, x, y, z, Set.of(), 97.0F, -13.0F, true);
         }));
         s.waitFor(prefix + "_" + place + "_ready", GAME, i == 0 ? 3.0F : 6.0F, 90.0F, HageQa.settled(x, z, 3));
         this.capturePair(s, prefix, place, solas, true);
      }

      s.command(prefix + "_daylight", GAME, 0.0F, "time set noon");
      s.waitFor(prefix + "_sun", GAME, 1.0F, 15.0F, mc -> AdaptiveSight.stats().targetDark() == 0.0);
      this.capturePair(s, prefix, "noon", solas, false);
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.fixtureLooks != null) {
         OutlineRaceChecks.removeNpcLooks(this.fixtureLooks);
         this.fixtureLooks = null;
      }

      AdaptiveSight.setQaOverride(null, false);
      AdaptiveSight.setGpuTimingEnabled(false);
      if (!this.spawnedFighters.isEmpty() && mc.player != null && mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(this::clearFighters);
      }
   }

   private void visitPlace(
      ClientAudit.Script script,
      String id,
      double camX,
      double camYGuess,
      double camZ,
      double fighterX,
      double fighterYGuess,
      double fighterZ,
      int scanHi,
      int scanLo,
      String timeWord,
      boolean buildCave
   ) {
      script.action(
         "go_" + id,
         GAME,
         0.2F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               player -> {
                  ServerLevel hage = HageQa.hage(player);
                  this.clearFighters();
                  player.setGameMode(GameType.CREATIVE);
                  if (!this.edges) {
                     player.getInventory().setSelectedSlot(8);
                  }

                  player.teleportTo(hage, camX, camYGuess, camZ, Set.of(), 0.0F, 0.0F, true);
                  if (buildCave && !this.caveBuilt) {
                     carveUndergroundCave(hage);
                     this.caveBuilt = true;
                  }

                  double floorCam = findFloor(hage, (int)Math.floor(camX), (int)Math.floor(camZ), scanHi, scanLo, camYGuess);
                  double floorFight = findFloor(hage, (int)Math.floor(fighterX), (int)Math.floor(fighterZ), scanHi, scanLo, fighterYGuess);
                  Vec3 eye = new Vec3(camX, floorCam + 1.62, camZ);
                  Vec3 aim = new Vec3(fighterX, floorFight + (this.edges ? 0.95 : 1.32), fighterZ);
                  Vec3 d = aim.subtract(eye);
                  float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
                  float pitch = (float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
                  if (id.endsWith("hage_midnight") || id.endsWith("noon")) {
                     pitch = -6.0F;
                  }

                  player.teleportTo(hage, camX, floorCam, camZ, Set.of(), yaw, pitch, true);
                  float fighterYaw = this.edges ? 0.0F : (float)Math.toDegrees(Math.atan2(d.x, -d.z));
                  CloverPerson fighter = CloverNpcs.spawnPerson(
                     hage, this.edges ? "commoner" : "fighter_asta", new Vec3(fighterX, floorFight, fighterZ), fighterYaw, true, null, npc -> {
                        if (this.edges) {
                           npc.setLook("resident:outline_qa_race_elf");
                        }

                        npc.setNoAi(true);
                        npc.setInvulnerable(true);
                        npc.setYBodyRot(fighterYaw);
                        npc.setYHeadRot(fighterYaw);
                     }
                  );
                  if (fighter != null) {
                     this.spawnedFighters.add(fighter);
                  }

                  if (this.edges) {
                     Sheep sheep = (Sheep)EntityTypes.SHEEP.create(hage, EntitySpawnReason.COMMAND);
                     if (sheep == null) {
                        throw new IllegalStateException("No sheep for the silhouette test");
                     }

                     sheep.setNoAi(true);
                     sheep.snapTo(fighterX + Math.signum(d.x) * 0.9, floorFight, fighterZ + 1.6, 90.0F, 0.0F);
                     hage.addFreshEntity(sheep);
                     this.spawnedFighters.add(sheep);
                  }

                  return null;
               }
            );
            ClientAudit.Script.runCommand(mc, "time set " + timeWord);
            ClientAudit.Script.runCommand(mc, "weather clear");
         }
      );
      script.waitFor("ready_" + id, GAME, 0.4F, 120.0F, HageQa.settled(camX, camZ, 3));
      script.action("settle_look_" + id, GAME, 0.25F, (mc, s) -> {
         if (mc.player != null) {
            mc.player.yRotO = mc.player.getYRot();
            mc.player.xRotO = mc.player.getXRot();
         }
      });
   }

   private void capturePair(ClientAudit.Script script, String prefix, String place, boolean solas, boolean expectDark) {
      String base = prefix + "_" + place;
      script.action(base + "_set_off", GAME, 0.2F, (mc, s) -> AdaptiveSight.setQaOverride(0, true));
      script.capture(base + "_off", GAME, 0.35F);
      script.action(base + "_set_balanced", GAME, 0.2F, (mc, s) -> AdaptiveSight.setQaOverride(70, true));
      script.capture(base + "_balanced", GAME, 0.35F);
      script.action(
         base + "_check",
         GAME,
         0.1F,
         (mc, s) -> {
            AdaptiveSight.Stats st = AdaptiveSight.stats();
            s.log(
               String.format(
                  Locale.ROOT,
                  "place=%s targetDark=%.3f adapt=%.3f weight=%.3f solas=%s dhDepth=%s lmPasses=%d postPasses=%d",
                  base,
                  st.targetDark(),
                  st.currentAdapt(),
                  st.effectiveWeight(),
                  st.shaderPackInUse(),
                  st.dhDepthUsed(),
                  st.lightmapPasses(),
                  st.postPasses()
               )
            );
            if (expectDark) {
               boolean active = st.effectiveWeight() > 0.35F && !st.lightmapDisabled() && !st.postDisabled();
               boolean rightPipe = solas ? st.shaderPackInUse() && st.postPasses() > 0L : !st.shaderPackInUse() && st.lightmapPasses() > 0L;
               HageQa.result(
                  s, base + "_active", active && rightPipe, "weight=" + st.effectiveWeight() + " lm=" + st.lightmapPasses() + " post=" + st.postPasses()
               );
            } else {
               HageQa.result(
                  s,
                  base + "_noon_zero",
                  st.targetDark() == 0.0 && st.effectiveWeight() == 0.0F,
                  "targetDark=" + st.targetDark() + " weight=" + st.effectiveWeight()
               );
            }
         }
      );
      script.action(base + "_set_strong", GAME, 0.2F, (mc, s) -> AdaptiveSight.setQaOverride(100, true));
      script.capture(base + "_strong", GAME, 0.35F);
   }

   private void captureEased(ClientAudit.Script script, String prefix, String place, boolean solas) {
      String base = prefix + "_" + place;
      script.action(base + "_set_off", GAME, 0.2F, (mc, s) -> AdaptiveSight.setQaOverride(0, false));
      script.waitFor(base + "_eased_off", GAME, 0.2F, 20.0F, AdaptiveSightScenario::eased);
      script.capture(base + "_off", GAME, 0.35F);
      script.action(base + "_set_balanced", GAME, 0.2F, (mc, s) -> AdaptiveSight.setQaOverride(70, false));
      script.waitFor(base + "_eased_balanced", GAME, 0.2F, 20.0F, mc -> eyeLight(mc, LightLayer.BLOCK) >= 10 && eased(mc));
      script.capture(base + "_balanced", GAME, 0.35F);
      script.action(
         base + "_check",
         GAME,
         0.1F,
         (mc, s) -> {
            AdaptiveSight.Stats st = AdaptiveSight.stats();
            s.log(
               String.format(
                  Locale.ROOT,
                  "place=%s eyeBlockLight=%d eyeSkyLight=%d targetDark=%.3f adapt=%.3f weight=%.3f solas=%s",
                  base,
                  eyeLight(mc, LightLayer.BLOCK),
                  eyeLight(mc, LightLayer.SKY),
                  st.targetDark(),
                  st.currentAdapt(),
                  st.effectiveWeight(),
                  st.shaderPackInUse()
               )
            );
            boolean rightPipe = solas ? st.shaderPackInUse() && st.postPasses() > 0L : !st.shaderPackInUse() && st.lightmapPasses() > 0L;
            HageQa.result(
               s,
               base + "_lift_on_near_light",
               st.effectiveWeight() > 0.35F && eyeLight(mc, LightLayer.BLOCK) >= 10 && rightPipe,
               "blockLight=" + eyeLight(mc, LightLayer.BLOCK) + " weight=" + st.effectiveWeight()
            );
         }
      );
   }

   private void walkPastLamp(ClientAudit.Script script, String prefix, boolean solas) {
      String base = prefix + "_walk";
      script.action(base + "_setup", GAME, 0.2F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            this.clearFighters();
            p.teleportTo(hage, -33.5, 72.0, 10.5, Set.of(), -90.0F, 0.0F, true);
            double lampFloor = findFloor(hage, -28, 12, 82, 62, 72.0);
            this.lampPos[0] = BlockPos.containing(-28.0, lampFloor, 12.0);
            this.lampPos[1] = this.lampPos[0].above();

            for (int ix = 0; ix < 2; ix++) {
               this.savedLampBlocks[ix] = hage.getBlockState(this.lampPos[ix]);
            }

            hage.setBlock(this.lampPos[0], Blocks.OAK_FENCE.defaultBlockState(), 3);
            hage.setBlock(this.lampPos[1], Blocks.LANTERN.defaultBlockState(), 3);
            return null;
         });
         ClientAudit.Script.runCommand(mc, "time set midnight");
         AdaptiveSight.setQaOverride(70, false);
         this.walkMinWeight = Float.MAX_VALUE;
         this.walkMaxWeight = 0.0F;
      });
      script.waitFor(base + "_ready", GAME, 0.4F, 120.0F, HageQa.settled(-33.5, 10.5, 3));
      script.waitFor(base + "_eased", GAME, 0.2F, 20.0F, AdaptiveSightScenario::eased);

      for (int i = 0; i <= 12; i++) {
         double x = -33.5 + i;
         int step = i;
         float at = 0.3F + 0.25F * i;
         script.action(
            base + "_step_" + i,
            GAME,
            at,
            (mc, s) -> {
               HageQa.onServer(mc, p -> {
                  ServerLevel hage = HageQa.hage(p);
                  double floor = findFloor(hage, (int)Math.floor(x), (int)Math.floor(10.5), 82, 62, 72.0);
                  return p.teleportTo(hage, x, floor, 10.5, Set.of(), -90.0F, -4.0F, true);
               });
               AdaptiveSight.Stats st = AdaptiveSight.stats();
               this.walkMinWeight = Math.min(this.walkMinWeight, st.effectiveWeight());
               this.walkMaxWeight = Math.max(this.walkMaxWeight, st.effectiveWeight());
               s.log(
                  String.format(
                     Locale.ROOT,
                     "walk=%s step=%d x=%.1f eyeBlockLight=%d targetDark=%.3f adapt=%.3f weight=%.3f",
                     base,
                     step,
                     x,
                     eyeLight(mc, LightLayer.BLOCK),
                     st.targetDark(),
                     st.currentAdapt(),
                     st.effectiveWeight()
                  )
               );
            }
         );
         if (i % 3 == 0) {
            script.capture(String.format(Locale.ROOT, "%s_%02d", base, i), GAME, at + 0.05F);
         }
      }

      script.action(
         base + "_check",
         GAME,
         3.5F,
         (mc, s) -> {
            HageQa.result(
               s,
               base + "_no_pump",
               this.walkMinWeight > 0.35F && this.walkMaxWeight - this.walkMinWeight < 0.45F,
               "min=" + this.walkMinWeight + " max=" + this.walkMaxWeight
            );
            HageQa.onServer(mc, p -> {
               ServerLevel hage = HageQa.hage(p);

               for (int ix = 1; ix >= 0; ix--) {
                  if (this.lampPos[ix] != null && this.savedLampBlocks[ix] != null) {
                     hage.setBlock(this.lampPos[ix], this.savedLampBlocks[ix], 3);
                  }
               }

               return null;
            });
         }
      );
   }

   private static boolean eased(Minecraft mc) {
      AdaptiveSight.Stats st = AdaptiveSight.stats();
      return Math.abs(st.currentAdapt() - st.targetDark()) < 0.01;
   }

   private static int eyeLight(Minecraft mc, LightLayer layer) {
      return mc.level != null && mc.player != null ? mc.level.getBrightness(layer, BlockPos.containing(mc.player.getEyePosition())) : -1;
   }

   private void verifyCameraSetupScreen(ClientAudit.Script script, String prefix) {
      script.action(prefix + "_open_camera_setup", GAME, 0.2F, (mc, s) -> {
         AdaptiveSight.setQaOverride(null, true);
         CloverClientConfig.saveAdaptiveSight(70);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         mc.gui.setScreen(new CloverCameraSetupScreen(new PauseScreen(true)));
      });
      script.waitFor(
         prefix + "_camera_setup_open", CAMERA_UI, 0.4F, 15.0F, mc -> mc.gui.screen() instanceof CloverCameraSetupScreen screen && screen.layoutFrame() != null
      );
      script.capture(prefix + "_camera_setup", CAMERA_UI, 0.45F);
      script.action(prefix + "_camera_setup_preview_check", CAMERA_UI, 0.2F, (mc, s) -> {
         int def = CloverClientConfig.adaptiveSight();
         CloverClientConfig.previewAdaptiveSight(0);
         int off = CloverClientConfig.adaptiveSight();
         CloverClientConfig.previewAdaptiveSight(100);
         int strong = CloverClientConfig.adaptiveSight();
         CloverClientConfig.previewAdaptiveSight(70);
         HageQa.result(s, prefix + "_camera_slider_preview", def == 70 && off == 0 && strong == 100, "default=" + def + " off=" + off + " strong=" + strong);
         mc.gui.setScreen(null);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
   }

   private static void carveUndergroundCave(ServerLevel level) {
      for (int dx = -8; dx <= 8; dx++) {
         for (int dy = -2; dy <= 7; dy++) {
            for (int dz = -4; dz <= 20; dz++) {
               BlockPos pos = new BlockPos(200 + dx, 22 + dy, 200 + dz);
               boolean interior = dx >= -6 && dx <= 6 && dy >= 0 && dy <= 5 && dz >= -2 && dz <= 18;
               if (!interior) {
                  Block block = dy > -1 && (dx + dz & 3) != 0 ? Blocks.STONE : Blocks.DEEPSLATE;
                  level.setBlock(pos, block.defaultBlockState(), 3);
               } else {
                  level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
               }
            }
         }
      }

      for (int dy = 0; dy <= 5; dy++) {
         level.setBlock(new BlockPos(196, 22 + dy, 208), Blocks.COBBLESTONE.defaultBlockState(), 3);
         level.setBlock(new BlockPos(204, 22 + dy, 212), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 3);
      }

      for (int dx = -6; dx <= 6; dx++) {
         for (int dzx = -2; dzx <= 18; dzx++) {
            if ((dx * 7 + dzx * 13 & 7) == 0) {
               level.setBlock(new BlockPos(200 + dx, 21, 200 + dzx), Blocks.COBBLESTONE.defaultBlockState(), 3);
            }
         }
      }

      level.setBlock(new BlockPos(206, 25, 218), Blocks.COBBLESTONE.defaultBlockState(), 3);
      level.setBlock(new BlockPos(206, 26, 218), Blocks.SOUL_LANTERN.defaultBlockState(), 3);
   }

   private static double findFloor(ServerLevel level, int x, int z, int scanHi, int scanLo, double fallback) {
      for (int y = scanHi; y >= scanLo; y--) {
         BlockPos pos = new BlockPos(x, y, z);
         if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
            && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
            && level.getBlockState(pos.above(2)).getCollisionShape(level, pos.above(2)).isEmpty()) {
            return y + 1.0;
         }
      }

      return fallback;
   }

   private void clearFighters() {
      for (Entity e : this.spawnedFighters) {
         if (e != null && !e.isRemoved()) {
            e.discard();
         }
      }

      this.spawnedFighters.clear();
   }

   private static void shaders(boolean enabled) throws ReflectiveOperationException {
      Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
      Class<?> config = Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig");
      Object instance = api.getMethod("getInstance").invoke(null);
      Object settings = api.getMethod("getConfig").invoke(instance);
      config.getMethod("setShadersEnabledAndApply", boolean.class).invoke(settings, enabled);
   }
}
