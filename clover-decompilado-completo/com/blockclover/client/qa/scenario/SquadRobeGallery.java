package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.bench.ClientBench;
import com.blockclover.client.bench.FrameSampler;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.network.BenchStartPayload;
import com.blockclover.squad.PlayerSquad;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class SquadRobeGallery implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1768;
   private static final int ID = 1270000;
   private static final List<String> OUTFITS = List.of("commoner", "torn_shawl", "old_woman", "hage_linen_apron");
   private static final List<String> HAIR = List.of("spiky", "noelle", "back_braid", "vanessa");
   private static final List<String> VIEWS = List.of("front", "left", "back", "right");
   private static final double[] SCALES = new double[]{1.0, 0.9, 1.1};
   private final List<RemotePlayer> actors = new ArrayList<>();
   private final List<Map<String, Object>> windows = new ArrayList<>();
   private final List<CloverAppearance> expected = new ArrayList<>();
   private final Map<Integer, CloverAppearance> lastSubmitted = new LinkedHashMap<>();
   private final Method onSync;
   private final String prefix;
   private final List<String> squads;
   private final boolean shaders;
   private ResourceKey<Level> homeDimension;
   private GameType oldMode;
   private Difficulty oldDifficulty;
   private boolean timeAdvanced;
   private Vec3 home;
   private Vec3 origin;
   private Vec3 travel = Vec3.ZERO;
   private float homeYaw;
   private float homePitch;
   private float heading;
   private boolean oldHud;
   private boolean oldVsync;
   private boolean stepping;
   private boolean measuring;
   private int oldFov;
   private int oldLimit;
   private int ticks;
   private int minimumVisible;
   private int measuredFrames;
   private int siteX = 1768;
   private double oldCloakDistance;
   private long submitted;
   private long visible;
   private long verified;
   private long outlines;
   private CameraType oldCamera;
   private ArmorStand camera;

   public SquadRobeGallery() {
      this("", false, PlayerSquad.IDS);
   }

   SquadRobeGallery(String prefix, boolean shaders, List<String> squads) {
      this.squads = List.copyOf(squads);
      this.prefix = prefix;
      this.shaders = shaders;

      try {
         this.onSync = ClientAppearances.class.getDeclaredMethod("onSync", AppearanceSyncPayload.class, IPayloadContext.class);
         this.onSync.setAccessible(true);
      } catch (ReflectiveOperationException var5) {
         throw new IllegalStateException(var5);
      }
   }

   @Override
   public String description() {
      return "Fifty visible remote players with and without their squad garments";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      this.add(script, true);
      script.done(GAME, 0.4F);
   }

   void add(ClientAudit.Script s, boolean bench) {
      s.action("prepare_robe_stage", GAME, 0.0F, (mc, audit) -> {
         this.oldCloakDistance = CloverClientConfig.cloakMotionDistance();
         setCloakDistance(32.0);
         audit.log("Physics-enabled cloak comparison at 32 blocks; saved setting " + this.oldCloakDistance);
         this.oldCamera = mc.options.getCameraType();
         this.oldHud = mc.gui.hud.isHidden();
         this.oldFov = (Integer)mc.options.fov().get();
         this.oldVsync = (Boolean)mc.options.enableVsync().get();
         this.oldLimit = (Integer)mc.options.framerateLimit().get();
         double y = HageQa.onServer(mc, p -> {
            this.homeDimension = p.level().dimension();
            this.home = p.position();
            this.oldMode = p.gameMode();
            p.setGameMode(GameType.CREATIVE);
            MinecraftServer server = p.level().getServer();
            this.oldDifficulty = p.level().getDifficulty();
            server.setDifficulty(Difficulty.PEACEFUL, true);
            this.timeAdvanced = (Boolean)server.getGameRules().get(GameRules.ADVANCE_TIME);
            server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            ServerLevel level = p.level().getServer().overworld();
            this.siteX = findFlatSite(level);
            int floor = level.getChunk(this.siteX >> 4, 110).getHeight(Types.MOTION_BLOCKING, this.siteX, 1768) + 1;
            p.teleportTo(level, this.siteX + 0.5, floor, 1768.5, Set.of(), 0.0F, 0.0F, true);
            return (double)floor;
         });
         this.origin = new Vec3(this.siteX + 0.5, y + (bench ? 42 : 0), 1768.0 + (bench ? 0.5 : 18.5));
      });
      s.command("daylight_for_comparison", GAME, 0.0F, "time set noon");
      s.command("clear_weather_for_comparison", GAME, 0.0F, "weather clear");
      s.action(
         "record_packaged_robe_assets",
         GAME,
         0.0F,
         (mc, audit) -> {
            TreeMap<String, String> hashes = new TreeMap<>();
            Map<Identifier, Resource> resources = mc.getResourceManager()
               .listResources(
                  "character",
                  id -> id.getNamespace().equals("blockclover")
                     && id.getPath().startsWith("character/d4_atelier")
                     && (id.getPath().contains("/squadrobe_") || id.getPath().endsWith("/style.json"))
               );
            MessageDigest sha = MessageDigest.getInstance("SHA-256");

            for (Entry<Identifier, Resource> entry : resources.entrySet()) {
               try (InputStream in = entry.getValue().open()) {
                  hashes.put(entry.getKey().getPath(), HexFormat.of().formatHex(sha.digest(in.readAllBytes())));
               }
            }

            if (hashes.size() < 57) {
               audit.fail("Missing packaged squad assets: " + hashes.size());
            }

            Files.writeString(audit.output().resolve("squad-robe-assets.json"), new GsonBuilder().setPrettyPrinting().create().toJson(hashes));
         }
      );
      s.waitFor("stage_arrived", GAME, 0.2F, 25.0F, mc -> Math.abs(mc.player.getX() - this.siteX - 0.5) < 0.1 && mc.level.hasChunkAt(mc.player.blockPosition()));
      s.check("requested_shader_pipeline", GAME, 0.0F, mc -> CharacterOutline.shaderPackInUse() == this.shaders);
      s.action("stage_players", GAME, 0.0F, (mc, audit) -> {
         if (this.shaders) {
            String pack = String.valueOf(Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null));
            HageQa.result(audit, "active_shader_pack", "Solas Shader V3.7b.zip".equals(pack), pack);
         }

         int count = bench ? 50 : 8;
         hidden(mc, true);
         mc.options.fov().set(bench ? 54 : 43);
         if (bench) {
            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(260);
         }

         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());

         for (int i = 0; i < count; i++) {
            UUID id = UUID.nameUUIDFromBytes(("squad-robe-gallery-" + i).getBytes(StandardCharsets.UTF_8));
            RemotePlayer p = new RemotePlayer(mc.level, new GameProfile(id, "Knight" + (i + 1)));
            p.setId(1270000 + i);
            double scale = bench ? SCALES[i % SCALES.length] : (i < OUTFITS.size() ? 1.0 : (i % 2 == 0 ? 0.9 : 1.1));
            p.getAttribute(Attributes.SCALE).setBaseValue(scale);
            p.refreshDimensions();
            if (Math.abs(p.getScale() - scale) > 0.001 || Math.abs(p.getBbHeight() - 1.8 * scale) > 0.015) {
               throw new IllegalStateException("Player " + i + " expected scale " + scale + ", got " + p.getScale() + " and height " + p.getBbHeight());
            }

            this.actors.add(p);
            Vec3 at = this.position(i, bench);
            p.snapTo(at.x, at.y, at.z, 180.0F, 0.0F);
            mc.level.addEntity(p);
         }

         this.camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         this.frameCamera(mc, bench);
         CharacterRenderer.observeSubmittedLooks((idx, look) -> {
            int ix = idx - 1270000;
            if (ix >= 0 && ix < this.expected.size()) {
               this.lastSubmitted.put(ix, look);
               if (look.equals(this.expected.get(ix))) {
                  this.visible |= 1L << ix;
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(Post.class, e -> {
            this.verified = this.visible;
            if (this.measuring) {
               this.minimumVisible = Math.min(this.minimumVisible, Long.bitCount(this.visible));
               this.measuredFrames++;
            }

            this.visible = 0L;
         });
         NeoForge.EVENT_BUS.addListener(Pre.class, e -> {
            if (this.stepping && !this.actors.isEmpty()) {
               this.ticks++;
               double yaw = Math.toRadians(this.heading);
               double offset = Math.min(this.ticks, 30) * (this.actors.getFirst().isSprinting() ? 0.28 : 0.12);
               this.travel = new Vec3(-Math.sin(yaw) * offset, 0.0, Math.cos(yaw) * offset);

               for (int ix = 0; ix < this.actors.size(); ix++) {
                  RemotePlayer px = this.actors.get(ix);
                  px.moveOrInterpolateTo(this.position(ix, false), this.heading, 0.0F);
                  px.setYBodyRot(this.heading);
                  px.setYHeadRot(this.heading);
                  px.setOnGround(true);
               }

               this.frameCamera(mc, false);
            }
         });
         audit.log("Native body scales " + this.actors.stream().map(LivingEntity::getScale).distinct().sorted().toList());
         audit.log("RemotePlayer cast " + count + "; outfits " + OUTFITS + "; shader pack active " + CharacterOutline.shaderPackInUse());
      });
      if (bench) {
         this.benchmark(s);
      } else {
         this.galleries(s);
      }

      s.action("restore_robe_stage", GAME, 0.0F, (mc, audit) -> {
         CharacterRenderer.observeSubmittedLooks(null);
         setCloakDistance(this.oldCloakDistance);
         this.stepping = false;

         for (RemotePlayer p : this.actors) {
            mc.level.removeEntity(p.getId(), RemovalReason.DISCARDED);
         }

         this.actors.clear();
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldCamera);
         mc.options.enableVsync().set(this.oldVsync);
         mc.options.framerateLimit().set(this.oldLimit);
         mc.options.fov().set(this.oldFov);
         hidden(mc, this.oldHud);
         HageQa.onServer(mc, px -> {
            MinecraftServer server = px.level().getServer();
            server.setDifficulty(this.oldDifficulty, true);
            server.getGameRules().set(GameRules.ADVANCE_TIME, this.timeAdvanced, server);
            px.setGameMode(this.oldMode);
            return px.teleportTo(server.getLevel(this.homeDimension), this.home.x, this.home.y, this.home.z, Set.of(), this.homeYaw, this.homePitch, true);
         });
      });
   }

   private void galleries(ClientAudit.Script s) {
      SquadRobeEquipment equipment = new SquadRobeEquipment(this.prefix, this.squads);
      equipment.equip(s);
      ArrayList<String> cases = new ArrayList<>();
      cases.add("base");
      cases.addAll(this.squads);

      for (String squad : cases) {
         boolean on = !squad.equals("base");
         s.action("dress_" + squad, GAME, 0.0F, (mc, audit) -> {
            this.stepping = false;
            this.outlines = CharacterRenderer.stats().outlinePasses();
            this.dress(squad, on, false);
            this.placeView(mc, 180.0F);
         });
         s.waitFor("all_eight_drew_" + squad, GAME, 0.3F, 30.0F, mc -> this.allDrew());
         s.action(
            "submitted_looks_" + squad,
            GAME,
            0.0F,
            (mc, audit) -> audit.log(
               "Submitted player mask "
                  + Long.toHexString(this.verified)
                  + ", expected "
                  + this.expected.size()
                  + ", differing or unseen looks "
                  + this.missingLooks()
            )
         );
         s.action("walk_" + squad, GAME, 0.0F, (mc, audit) -> {
            this.placeView(mc, 180.0F);
            this.actors.forEach(p -> p.setSprinting(false));
         });
         s.waitFor("walking_" + squad, GAME, 0.0F, 8.0F, mc -> this.ticks >= 16 && this.allDrew());
         s.capture(this.prefix + squad + "_walk", GAME, 0.0F);

         for (int j = 0; j < VIEWS.size(); j++) {
            float yaw = 180 + j * 90;
            String name = squad + "_" + VIEWS.get(j);
            s.action("run_" + name, GAME, 0.0F, (mc, a) -> this.placeView(mc, yaw));
            s.waitFor(name + "_moving", GAME, 0.0F, 5.0F, mc -> this.ticks >= 16 && this.allDrew());
            s.capture(this.prefix + name, GAME, 0.0F);
            if (on && j == 2) {
               s.action(
                  squad + "_cloth_in_motion",
                  GAME,
                  0.0F,
                  (mc, audit) -> {
                     List<Double> tips = this.actors.stream().map(p -> CharacterRenderer.cloakTip(p.getId())).toList();
                     HageQa.result(
                        audit,
                        squad + "_cloth_moved_on_all_eight",
                        tips.stream().allMatch(t -> Double.isFinite(t) && Math.abs(t) > 0.008),
                        "hem deflections " + tips
                     );
                  }
               );
            }
         }

         s.check(
            squad + "_outline_submitted",
            GAME,
            0.0F,
            mc -> CharacterRenderer.stats().outlinePasses() > this.outlines && !CharacterRenderer.stats().outlineOff()
         );
         s.action("wear_" + squad, GAME, 0.0F, (mc, a) -> {
            this.stepping = false;
            this.placeView(mc, 180.0F);
            this.stepping = false;
            CloverClientConfig.clearFramingPreview();
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.fov().set(this.oldFov);
            hidden(mc, false);
            ClientAudit.Script.runCommand(mc, "clover squad set @p " + (on ? squad : "none"));
         });
         s.waitFor("self_robe_" + squad, GAME, 0.2F, 12.0F, mc -> {
            CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
            return look.squadRobe().equals(on ? "squad_" + squad : "none") && CharacterRenderer.request(look);
         });
         s.capture(this.prefix + squad + "_shoulder", GAME, 0.5F);
         equipment.belt(s, squad);
         s.action("first_person_" + squad, GAME, 0.0F, (mc, a) -> {
            CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(this.oldFov);
            hidden(mc, false);
         });
         s.waitFor("first_person_drawn_" + squad, GAME, 0.2F, 5.0F, mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON);
         s.capture(this.prefix + squad + "_first", GAME, 0.25F);
      }

      equipment.combat(s);
   }

   private void placeView(Minecraft mc, float yaw) {
      this.heading = yaw;
      this.ticks = 0;
      this.travel = Vec3.ZERO;
      this.visible = this.verified = 0L;
      CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
      mc.options.fov().set(43);
      hidden(mc, true);

      for (int i = 0; i < this.actors.size(); i++) {
         RemotePlayer p = this.actors.get(i);
         Vec3 at = this.position(i, false);
         p.snapTo(at.x, at.y, at.z, yaw, 0.0F);
         p.setYBodyRot(yaw);
         p.setYHeadRot(yaw);
         p.yBodyRotO = yaw;
         p.yHeadRotO = yaw;
         p.setSprinting(true);
      }

      this.frameCamera(mc, false);
      this.stepping = true;
   }

   private void dress(String squad, boolean on, boolean varied) throws ReflectiveOperationException {
      this.expected.clear();
      this.lastSubmitted.clear();
      this.visible = this.verified = 0L;

      for (int i = 0; i < this.actors.size(); i++) {
         RemotePlayer p = this.actors.get(i);
         String team = varied ? this.squads.get(i % this.squads.size()) : squad;
         String outfit = OUTFITS.get(i % OUTFITS.size());
         String hair = HAIR.get(i % HAIR.size());
         CloverAppearance record = ClientAppearances.defaults().with("outfit", outfit).with("hairStyle", hair);
         this.onSync.invoke(null, new AppearanceSyncPayload(p.getUUID(), record, p.getScale() < 1.0F ? "dwarf" : "human", team, on), null);
         CloverAppearance drawn = ClientAppearances.effective(p.getUUID());
         if (!drawn.squadRobe().equals(on ? "squad_" + team : "none") || !drawn.outfit().equals(outfit) || !drawn.hairStyle().equals(hair)) {
            throw new IllegalStateException("Wrong drawn garment on " + outfit + " for " + team + ": " + drawn.squadRobe());
         }

         this.expected.add(drawn);
         CharacterRenderer.request(drawn);
      }
   }

   private boolean allDrew() {
      return this.expected.size() == this.actors.size() && Long.bitCount(this.verified) == this.actors.size();
   }

   private List<String> missingLooks() {
      ArrayList<String> missing = new ArrayList<>();

      for (int i = 0; i < this.expected.size(); i++) {
         if ((this.verified & 1L << i) == 0L) {
            missing.add(i + ": " + this.lastSubmitted.get(i) + " expected " + this.expected.get(i));
         }
      }

      return missing;
   }

   private static void setCloakDistance(double distance) throws ReflectiveOperationException {
      Field field = CloverClientConfig.class.getDeclaredField("CLOAK_MOTION");
      field.setAccessible(true);
      ((DoubleValue)field.get(null)).set(distance);
   }

   private Vec3 position(int i, boolean bench) {
      return bench ? this.origin.add((i % 10 - 4.5) * 1.25, i / 10 * 2.15, 14.0 + i / 10 * 0.5) : this.origin.add((i - 3.5) * 1.28, 0.0, 11.0).add(this.travel);
   }

   private void frameCamera(Minecraft mc, boolean bench) {
      Vec3 eye = bench ? this.origin.add(0.0, 5.3, 0.0) : this.origin.add(0.0, 1.18, 2.1).add(this.travel);
      float pitch = bench ? 0.0F : 2.0F;
      this.camera.snapTo(eye.x, eye.y - this.camera.getEyeHeight(), eye.z, 0.0F, pitch);
      this.camera.setYHeadRot(0.0F);
      this.camera.setOldPosAndRot();
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.setCameraEntity(this.camera);
   }

   private void benchmark(ClientAudit.Script s) {
      for (int i = 0; i < 4; i++) {
         boolean on = i == 1 || i == 2;
         String name = "fifty_" + (on ? "on_" : "off_") + i;
         s.action(name + "_dress", GAME, 0.0F, (mc, a) -> this.dress("", on, true));
         s.waitFor(name + "_visible", GAME, 0.6F, 45.0F, mc -> this.allDrew());
         if (i < 2) {
            s.capture(this.prefix + name, GAME, 0.4F);
         }

         s.action(
            name + "_sample",
            GAME,
            0.0F,
            (mc, audit) -> FrameSampler.start(
               new BenchStartPayload(50, 14, 3, 8, true),
               new FrameSampler.Hooks() {
                  {
                     Objects.requireNonNull(SquadRobeGallery.this);
                  }

                  @Override
                  public void sampleStarted() {
                     SquadRobeGallery.this.minimumVisible = 50;
                     SquadRobeGallery.this.measuredFrames = 0;
                     SquadRobeGallery.this.submitted = CharacterRenderer.stats().bodySubmits();
                     SquadRobeGallery.this.measuring = true;
                  }

                  @Override
                  public void done(FrameSampler.Sample sample) {
                     SquadRobeGallery.this.measuring = false;
                     LinkedHashMap<String, Object> row = new LinkedHashMap<>(ClientBench.sampleJson(sample));
                     row.put("robes", on);
                     row.put("visible_players_min", SquadRobeGallery.this.minimumVisible);
                     row.put("native_frames_observed", SquadRobeGallery.this.measuredFrames);
                     row.put("player_body_submits", CharacterRenderer.stats().bodySubmits() - SquadRobeGallery.this.submitted);
                     SquadRobeGallery.this.windows.add(row);
                     HageQa.result(
                        audit,
                        name + "_complete",
                        SquadRobeGallery.this.measuredFrames > 0
                           && SquadRobeGallery.this.minimumVisible == 50
                           && sample.frames().frames() > 0
                           && sample.drawCallsAvg() > 0.0,
                        "visible "
                           + SquadRobeGallery.this.minimumVisible
                           + ", frames "
                           + SquadRobeGallery.this.measuredFrames
                           + ", draws "
                           + sample.drawCallsAvg()
                     );
                  }
               }
            )
         );
         s.waitFor(name + "_finished", GAME, 0.0F, 35.0F, mc -> !FrameSampler.running());
      }

      s.action(
         "save_fifty_player_cost",
         GAME,
         0.0F,
         (mc, audit) -> {
            Map<String, Object> result = Map.of(
               "settings",
               ClientBench.settings(mc),
               "environment",
               ClientBench.environment(),
               "windows",
               this.windows,
               "squads",
               this.squads,
               "shader_pack_active",
               this.shaders,
               "cloak_motion_distance",
               CloverClientConfig.cloakMotionDistance()
            );
            Files.writeString(audit.output().resolve(this.prefix + "squad-robe-cost.json"), new GsonBuilder().setPrettyPrinting().create().toJson(result));
         }
      );
   }

   private static int findFlatSite(ServerLevel level) {
      for (int sx = 1768; sx < 2792; sx += 64) {
         int base = level.getChunk(sx >> 4, 110).getHeight(Types.MOTION_BLOCKING, sx, 1768);
         boolean clear = true;

         for (int dx = -24; dx <= 24 && clear; dx += 2) {
            for (int dz = -16; dz <= 36; dz += 2) {
               int x = sx + dx;
               int z = 1768 + dz;
               int h = level.getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING, x, z);
               if (h != base || !level.getBlockState(new BlockPos(x, h, z)).is(Blocks.GRASS_BLOCK)) {
                  clear = false;
                  break;
               }
            }
         }

         if (clear) {
            return sx;
         }
      }

      return 1768;
   }

   private static void hidden(Minecraft mc, boolean on) {
      if (mc.gui.hud.isHidden() != on) {
         mc.gui.hud.toggle();
      }
   }
}
