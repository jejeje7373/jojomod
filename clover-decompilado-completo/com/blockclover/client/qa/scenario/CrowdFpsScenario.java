package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearances;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.bench.ClientBench;
import com.blockclover.client.bench.DrawCallCounter;
import com.blockclover.client.bench.FrameSampler;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.CharacterVertexStream;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.network.BenchStartPayload;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import jdk.jfr.Recording;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class CrowdFpsScenario implements ClientQaScenario, FrameSampler.Hooks {
   private static final int BASE = 1530000;
   private static final int COUNT = 120;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<RemotePlayer> actors = new ArrayList<>();
   private final List<Map<String, Object>> windows = new ArrayList<>();
   private final Path output = Path.of(System.getProperty("blockclover.clientAuditOutput", "client-qa-audit"));
   private int floor;
   private int savedFps;
   private int fov;
   private int dressed;
   private int warm;
   private int minDressed;
   private int composed;
   private int binds;
   private long tierChanges;
   private long indices;
   private long written;
   private long flightStart;
   private double p95;
   private boolean hidden;
   private boolean flying;
   private boolean vsync;
   private boolean sampling;
   private boolean frozen;
   private boolean reference;
   private CameraType camera;
   private InactivityFpsLimit idle;
   private GameType mode;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private ResourceKey<Level> dimension;
   private CharacterRenderer.Stats start;
   private Recording flight;

   @Override
   public String description() {
      return "120 animated players, three 30 s samples per renderer and a separate JFR profile";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("ready", ClientAudit.AnyScreen.class, 0.0F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         return mc.player != null && mc.player.tickCount >= 20 && mc.gui.screen() == null;
      });
      s.action("flat", GAME, 0.0F, (mc, a) -> {
         Options o = mc.options;
         this.savedFps = (Integer)o.framerateLimit().get();
         this.fov = (Integer)o.fov().get();
         this.vsync = (Boolean)o.enableVsync().get();
         this.idle = (InactivityFpsLimit)o.inactivityFpsLimit().get();
         this.camera = o.getCameraType();
         this.hidden = mc.gui.hud.isHidden();
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }

         o.setCameraType(CameraType.THIRD_PERSON_BACK);
         o.enableVsync().set(false);
         o.framerateLimit().set(260);
         o.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
         o.fov().set(72);
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.dimension = p.level().dimension();
            this.mode = p.gameMode();
            this.flying = p.getAbilities().flying;
            this.frozen = p.level().getServer().tickRateManager().isFrozen();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            ServerLevel flat = p.level().getServer().overworld();
            this.floor = flat.getChunk(63, 63).getHeight(Types.MOTION_BLOCKING, 1012, 1012) + 1;
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            return p.teleportTo(flat, 1012.5, this.floor + 3, 1012.5, Set.of(), 0.0F, 17.0F, true);
         });
      });
      s.waitFor(
         "loaded",
         GAME,
         0.0F,
         20.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD && Math.abs(mc.player.getX() - 1012.5) < 1.0 && mc.level.hasChunkAt(mc.player.blockPosition().south(30))
      );
      s.command("noon", GAME, 0.0F, "time set noon");
      s.action("dress", GAME, 0.5F, this::spawn);
      s.waitFor("ready_120", GAME, 0.0F, 25.0F, mc -> this.warm >= 20);
      s.capture("crowd_live", GAME, 0.5F);

      for (int i = 1; i <= 6; i++) {
         int run = i;
         s.action("start_" + i, GAME, 1.0F, (mc, a) -> {
            this.reference = run == 1 || run == 4 || run == 5;
            CharacterVertexStream.referenceForQa(this.reference);
            FrameSampler.start(new BenchStartPayload(120, 15, run <= 2 ? 10 : 2, 30, true), this);
         });
         s.waitFor("window_" + i, GAME, 0.0F, 52.0F, mc -> this.windows.size() == run);
         s.action(
            "check_" + i,
            GAME,
            0.0F,
            (mc, a) -> {
               Map<String, Object> data = this.windows.get(run - 1);
               a.log("sample " + data);
               HageQa.result(
                  a, "continuous_" + run, Boolean.TRUE.equals(data.get("valid")), data.get("renderer") + ", 120 dressed, uncapped, vertex route checked"
               );
               Files.writeString(this.output.resolve("crowd.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.windows));
            }
         );
      }

      s.action("profile", GAME, 0.0F, (mc, a) -> {
         this.flight = new Recording();
         this.flight.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1L));
         this.flight.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(1L));
         this.flight.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s");
         this.flight.start();
         this.flightStart = System.nanoTime();
      });
      s.waitFor("profile_only", GAME, 0.0F, 18.0F, mc -> System.nanoTime() - this.flightStart >= 10000000000L);
      s.action("dump", GAME, 0.0F, (mc, a) -> {
         this.flight.stop();
         this.flight.dump(this.output.resolve("crowd.jfr"));
         this.flight.close();
         this.flight = null;
      });
      s.capture("crowd_finished", GAME, 0.5F);
      s.action("hold_lighting", GAME, 1.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(true);
         return null;
      }));
      float t = this.pair(s, "", 1.5F);
      t = this.pair(s, "_side", t);
      t = this.pair(s, "_close", t);
      s.action("restore", GAME, t + 0.3F, (mc, a) -> this.restore(mc));
      s.done(ClientAudit.InLevel.class, 0.5F);
   }

   private float pair(ClientAudit.Script s, String suffix, float t) {
      s.action("prepare" + suffix, GAME, t, (mc, a) -> {
         if (!suffix.isEmpty()) {
            for (RemotePlayer actor : this.actors) {
               float facing = suffix.equals("_side") ? 90.0F : 180.0F;
               double z = actor.getZ() - (suffix.equals("_close") ? 4.5 : 0.0);
               actor.snapTo(actor.getX(), this.floor, z, facing, 0.0F);
               actor.setYBodyRot(facing);
               actor.setYHeadRot(facing);
               actor.setOldPosAndRot();
            }
         }

         CharacterRenderer.holdCrowdPosesForQa(true, suffix.isEmpty() ? Float.NaN : (suffix.equals("_side") ? 90.0F : 180.0F));
         CharacterVertexStream.referenceForQa(true);
         this.written = CharacterVertexStream.written();
      });
      s.capture("reference" + suffix, GAME, t + 1.0F);
      s.action("enable" + suffix, GAME, t + 1.3F, (mc, a) -> {
         if (CharacterVertexStream.written() != this.written) {
            a.fail("bulk writes during reference" + suffix);
         }

         CharacterVertexStream.referenceForQa(false);
      });
      s.capture("optimized" + suffix, GAME, t + 2.1F);
      s.action("repeat" + suffix, GAME, t + 2.4F, (mc, a) -> {
         if (CharacterVertexStream.written() == this.written) {
            a.fail("no bulk writes during optimized" + suffix);
         }

         CharacterVertexStream.referenceForQa(true);
      });
      s.capture("control" + suffix, GAME, t + 3.2F);
      s.action(
         "pixels" + suffix,
         GAME,
         t + 4.0F,
         (mc, a) -> {
            CharacterVertexStream.referenceForQa(false);
            CharacterRenderer.holdCrowdPosesForQa(false, Float.NaN);
            NativeImage before = this.screenshot("reference" + suffix);

            try {
               NativeImage after = this.screenshot("optimized" + suffix);

               try {
                  NativeImage control = this.screenshot("control" + suffix);

                  try {
                     int changed = 0;
                     int drift = 0;
                     int foreign = 0;

                     for (int y = 0; y < before.getHeight(); y++) {
                        for (int x = 0; x < before.getWidth(); x++) {
                           int b = before.getPixel(x, y);
                           int c = control.getPixel(x, y);
                           int v = after.getPixel(x, y);
                           if (b != c) {
                              drift++;
                           }

                           if (b != v) {
                              changed++;
                           }

                           if (b == c && v != b) {
                              foreign++;
                           }
                        }
                     }

                     HageQa.result(
                        a, "same_pixels" + suffix, changed == 0 && drift == 0, "changed=" + changed + " drift=" + drift + " stablePixelsChanged=" + foreign
                     );
                  } catch (Throwable var18) {
                     if (control != null) {
                        try {
                           control.close();
                        } catch (Throwable var17) {
                           var18.addSuppressed(var17);
                        }
                     }

                     throw var18;
                  }

                  if (control != null) {
                     control.close();
                  }
               } catch (Throwable var19) {
                  if (after != null) {
                     try {
                        after.close();
                     } catch (Throwable var16) {
                        var19.addSuppressed(var16);
                     }
                  }

                  throw var19;
               }

               if (after != null) {
                  after.close();
               }
            } catch (Throwable var20) {
               if (before != null) {
                  try {
                     before.close();
                  } catch (Throwable var15) {
                     var20.addSuppressed(var15);
                  }
               }

               throw var20;
            }

            if (before != null) {
               before.close();
            }
         }
      );
      return t + 4.2F;
   }

   private NativeImage screenshot(String name) throws Exception {
      NativeImage var3;
      try (InputStream stream = Files.newInputStream(this.output.resolve("screenshots").resolve(name + ".png"))) {
         var3 = NativeImage.read(stream);
      }

      return var3;
   }

   private void spawn(Minecraft mc, ClientAudit.Script a) throws Exception {
      Method sync = ClientAppearances.class.getDeclaredMethod("onSync", AppearanceSyncPayload.class, IPayloadContext.class);
      sync.setAccessible(true);

      for (int i = 0; i < 120; i++) {
         int row = i / 12;
         RemotePlayer actor = new RemotePlayer(mc.level, new GameProfile(new UUID(422L, i + 1), "Peer" + i));
         if (mc.level.getEntity(1530000 + i) != null) {
            throw new IllegalStateException("occupied id");
         }

         actor.setId(1530000 + i);
         double x = (i % 12 - 5.5 + (row % 2 == 0 ? -0.18 : 0.18)) * (1.15 + row * 0.115);
         float facing = 180 + (i * 41 % 95 - 47);
         actor.snapTo(1012.5 + x, this.floor, 1019.0 + row * 2.5, facing, 0.0F);
         actor.setYBodyRot(facing);
         actor.setYHeadRot(facing);
         actor.setOnGround(true);
         mc.level.addEntity(actor);
         this.actors.add(actor);
         sync.invoke(null, new AppearanceSyncPayload(actor.getUUID(), CloverAppearances.rolled(6000 + i)), null);
      }

      CharacterRenderer.observeSubmittedLooks((id, look) -> {
         if (id >= 1530000 && id < 1530120) {
            this.dressed++;
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (!this.actors.isEmpty()) {
            this.warm = this.dressed == 120 ? this.warm + 1 : 0;
            if (this.sampling) {
               this.minDressed = Math.min(this.minDressed, this.dressed);
            }

            this.dressed = 0;
         }
      });
      a.log("camera " + mc.player.position() + " floor=" + this.floor + " surface=" + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
   }

   @Override
   public void sampleStarted() {
      this.minDressed = 120;
      this.sampling = true;
      this.start = CharacterRenderer.stats();
      this.tierChanges = CharacterRenderer.tierChanges();
      this.composed = AppearanceTextures.stats().composedSinceClear();
      this.binds = DrawCallCounter.binds();
      this.indices = CharacterOutline.characterIndices();
      this.written = CharacterVertexStream.written();
   }

   @Override
   public void frameTimes(long[] nanos, int count) {
      Arrays.sort(nanos, 0, count);
      this.p95 = nanos[(int)Math.ceil(count * 0.95) - 1] / 1000000.0;
   }

   @Override
   public void done(FrameSampler.Sample sample) {
      this.sampling = false;
      double n = sample.frames().frames();
      CharacterRenderer.Stats end = CharacterRenderer.stats();
      Map<String, Object> data = ClientBench.sampleJson(sample);
      int[] tiers = new int[3];

      for (RemotePlayer p : this.actors) {
         int tier = CharacterRenderer.drawnTier(p.getId());
         if (tier >= 0 && tier < tiers.length) {
            tiers[tier]++;
         }
      }

      data.put("figures", 120);
      data.put("renderer", this.reference ? "reference" : "optimized");
      data.remove("distance_blocks");
      data.put("tiers", Arrays.toString(tiers));
      data.put("tier_changes", CharacterRenderer.tierChanges() - this.tierChanges);
      data.put("p95_ms", this.p95);
      data.put("texture_binds_per_frame", (DrawCallCounter.binds() - this.binds) / n);
      data.put("body_submits_per_frame", (end.bodySubmits() - this.start.bodySubmits()) / n);
      data.put("depth_draws_per_frame", (end.batchedDepthDraws() - this.start.batchedDepthDraws()) / n);
      data.put("colour_indices_per_frame", (CharacterOutline.characterIndices() - this.indices) / n);
      data.put("bulk_vertices_per_frame", (CharacterVertexStream.written() - this.written) / n);
      data.put("models_created", end.models() - this.start.models());
      data.put("textures_composed", AppearanceTextures.stats().composedSinceClear() - this.composed);
      data.put("gpu_texture_bytes", end.gpuBytes());
      data.put("min_dressed", this.minDressed);
      data.put(
         "valid",
         this.minDressed == 120
            && sample.cappedTicks() == 0
            && sample.throttledTicks() == 0
            && CharacterVertexStream.written() == this.written == this.reference
            && end.failures() == this.start.failures()
            && sample.frames().seconds() >= 30.0
            && sample.screenOpenTicks() == 0
      );
      this.windows.add(data);
   }

   private void restore(Minecraft mc) throws Exception {
      if (this.flight != null) {
         this.flight.close();
      }

      this.flight = null;
      FrameSampler.abort();
      CharacterRenderer.holdCrowdPosesForQa(false, Float.NaN);
      CharacterVertexStream.referenceForQa(false);
      CharacterRenderer.observeSubmittedLooks(null);

      for (RemotePlayer p : this.actors) {
         if (mc.level != null && mc.level.getEntity(p.getId()) == p) {
            mc.level.removeEntity(p.getId(), RemovalReason.DISCARDED);
         }
      }

      this.actors.clear();
      if (this.camera != null) {
         mc.options.framerateLimit().set(this.savedFps);
         mc.options.fov().set(this.fov);
         mc.options.enableVsync().set(this.vsync);
         mc.options.inactivityFpsLimit().set(this.idle);
         mc.options.setCameraType(this.camera);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         this.camera = null;
      }

      if (this.home != null) {
         HageQa.onServer(mc, px -> {
            px.level().getServer().tickRateManager().setFrozen(this.frozen);
            px.setGameMode(this.mode);
            px.getAbilities().flying = this.flying;
            px.onUpdateAbilities();
            return px.teleportTo(px.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
         this.home = null;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      try {
         this.restore(mc);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
