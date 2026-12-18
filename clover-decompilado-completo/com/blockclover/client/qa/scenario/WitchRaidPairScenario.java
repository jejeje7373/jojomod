package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.worldevent.EventPropMarks;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.worldevent.EventPropMark;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector4f;

public final class WitchRaidPairScenario implements ClientQaScenario {
   private static final Class<ClientAudit.AnyScreen> ANY = ClientAudit.AnyScreen.class;
   private static final List<String> SPELLS = List.of("witch_ash_volley", "witch_thread_snare", "witch_cinder_rake", "witch_curse_bloom");
   private final String role = System.getProperty("blockclover.qa.role");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final Map<Integer, CastStartPayload> lastCast = new ConcurrentHashMap<>();
   private final Map<String, Integer> casts = new TreeMap<>();
   private final Map<String, Integer> drawFrames = new TreeMap<>();
   private final Map<String, Integer> quadFrames = new TreeMap<>();
   private final Map<String, Integer> maxQuads = new TreeMap<>();
   private final Map<String, Integer> tellFrames = new TreeMap<>();
   private final Map<String, String> castViews = new TreeMap<>();
   private volatile boolean autoAim;
   private final Consumer<CastStartPayload> onCast = p -> {
      if (p.moveId().startsWith("witch_")) {
         synchronized (this.casts) {
            this.casts.merge(p.moveId(), 1, Integer::sum);
         }

         this.lastCast.put(p.entityId(), p);
      }
   };
   private final Consumer<Pre> onFrame = e -> this.frame(Minecraft.getInstance());

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 960L;
   }

   @Override
   public String description() {
      return "A whole witch raid on a dedicated server, from arrival to each player's private crate";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("ready", ANY, 0.0F, 90.0F, mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
      s.action("connect", ANY, 0.0F, (mc, x) -> connect(mc));
      this.waitFile(s, "base", 220.0F);
      s.action("hooks", ANY, 0.0F, (mc, x) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.gui.setScreen(null);
         ClientCasts.addListener(this.onCast);
         NeoForge.EVENT_BUS.addListener(this.onFrame);
      });
      s.waitFor(
         "terrain_ready", ANY, 0.0F, 45.0F, mc -> mc.player != null && mc.level != null && mc.level.isLoaded(mc.player.blockPosition()) && mc.player.onGround()
      );
      s.action("village_or_fields", ANY, 0.0F, (mc, x) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.player.setYRot(this.role.equals("A") ? 45.0F : -85.0F);
         mc.player.setXRot(2.0F);
      });
      s.capture("base_at_post", ANY, 10.5F);
      this.signal(s, "base_" + this.role);
      this.waitFile(s, "join", 220.0F);
      s.waitFor("invited", ANY, 0.0F, 45.0F, mc -> FieldDispatchHud.current().member().equals("invite"));
      s.capture("invite_at_post", ANY, 0.55F);
      s.waitFor("observer_group_marks", ANY, 0.0F, 15.0F, mc -> FieldDispatchHud.groupMarksDrawn() > 1 && FieldDispatchHud.current().groups().size() >= 8);
      s.action(
         "enlist",
         ANY,
         0.0F,
         (mc, x) -> {
            mc.gui.setScreen(null);
            if (this.role.equals("A")) {
               ClientAudit.Script.tapKey(
                  mc, Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("worldevent.blockclover.key")).findFirst().orElseThrow()
               );
            } else {
               mc.player.connection.sendCommand("cloverevent join");
            }
         }
      );
      s.waitFor("enrolled", ANY, 0.0F, 30.0F, mc -> FieldDispatchHud.current().member().equals("joined"));
      this.waitFile(s, "arrival", 220.0F);
      s.waitFor("riders_in", ANY, 0.0F, 60.0F, mc -> nearestWitch(mc) != null);
      s.check(
         "dispatch_witch_raid",
         ANY,
         0.0F,
         mc -> FieldDispatchHud.current().kind().equals("witch_raid")
            && FieldDispatchHud.current().member().equals("joined")
            && FieldDispatchHud.current().wave() >= 1
      );
      s.waitFor(
         "nearest_group",
         ANY,
         0.0F,
         15.0F,
         mc -> FieldDispatchHud.current().site().equals(this.role.equals("A") ? "church_bend" : "west_furrows") && FieldDispatchHud.groupMarksDrawn() > 0
      );
      s.capture("raid_at_post", ANY, 0.35F);
      this.markView(s, "arrival_route_first_person", EventPropMark.WARD_MAP);
      s.check("dispatch_drawn", ANY, 0.0F, mc -> FieldDispatchHud.drawn()[2] > 0);
      this.groupView(s, "arrival_riders_right_shoulder", CameraType.THIRD_PERSON_BACK, 100);
      this.groupView(s, "local_group_first_person", CameraType.FIRST_PERSON, 108);
      this.castView(s, "cast_at_me_first_person", true, CameraType.FIRST_PERSON);
      this.castView(s, "cast_at_me_right_shoulder", true, CameraType.THIRD_PERSON_BACK);
      this.castView(s, "cast_at_me_target_view", true, CameraType.THIRD_PERSON_FRONT);
      this.signal(s, "split_" + this.role);
      this.waitFile(s, "regroup", 360.0F);
      s.waitFor(
         "east_meadow",
         ANY,
         0.0F,
         60.0F,
         mc -> mc.player != null
            && mc.player.getX() > 290.0
            && FieldDispatchHud.current().wave() == 3
            && FieldDispatchHud.current().site().equals("east_meadow")
      );
      this.castView(s, "cast_at_other_side_view", false, CameraType.FIRST_PERSON);
      this.signal(s, "casts_captured_" + this.role);
      s.action("follow", ANY, 0.0F, (mc, x) -> this.autoAim = true);
      s.waitFor("raid_won", ANY, 0.0F, 560.0F, mc -> {
         if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }

         if (this.autoAim) {
            this.follow(mc);
         }

         return FieldDispatchHud.current().phase().equals("complete");
      });
      s.action("stop_follow", ANY, 0.0F, (mc, x) -> {
         this.autoAim = false;
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         face(mc, Vec3.atBottomCenterOf(FieldDispatchHud.current().center()).add(0.0, 1.0, 0.0));
      });
      s.capture("win_first_person", ANY, 0.3F);
      s.action("counters", ANY, 0.0F, this::counters);
      this.waitFile(s, "crate", 120.0F);
      s.waitFor("own_crate_visible", ANY, 0.0F, 30.0F, mc -> crates(mc, true) == 1);
      s.check("other_crate_not_tracked", ANY, 0.5F, mc -> crates(mc, false) == 1);
      s.action("face_crate", ANY, 0.0F, (mc, x) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         face(mc, crate(mc).getBoundingBox().getCenter());
      });
      s.capture("own_crate_first_person", ANY, 0.35F);
      s.action("crate_shoulder", ANY, 0.0F, (mc, x) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      s.capture("own_crate_right_shoulder", ANY, 0.35F);
      s.check("still_one_crate", ANY, 0.0F, mc -> crates(mc, false) == 1);
      this.signal(s, "crate_" + this.role);
      this.waitFile(s, "opened", 120.0F);
      s.waitFor(
         "reward_receipt",
         ANY,
         0.0F,
         30.0F,
         mc -> {
            LootRevealScreen screen = LootRevealScreen.current();
            return screen != null
               && screen.showing()
               && !screen.guarded()
               && !screen.pieces().isEmpty()
               && screen.pieces().stream().allMatch(piece -> RoadTrinkets.of(mc.player).piece(piece.id()) != null);
         }
      );
      s.capture("own_spoils", LootRevealScreen.class, 0.2F);
      s.action("close_spoils", LootRevealScreen.class, 0.0F, (mc, x) -> mc.gui.setScreen(null));
      this.signal(s, "receipt_" + this.role);
      this.waitFile(s, "cleanup", 120.0F);
      s.waitFor("client_cleanup", ANY, 0.0F, 30.0F, mc -> leftovers(mc).isEmpty());
      s.check("client_cleanup_clear", ANY, 0.0F, mc -> leftovers(mc).isEmpty());
      s.action(
         "cleanup_view",
         ANY,
         0.0F,
         (mc, x) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            face(
               mc,
               Vec3.atBottomCenterOf(
                  FieldDispatchHud.current().center().equals(BlockPos.ZERO) ? mc.player.blockPosition().north(8) : FieldDispatchHud.current().center()
               )
            );
         }
      );
      s.capture("cleanup_first_person", ANY, 0.3F);
      this.signal(s, "cleanup_" + this.role);

      for (String kind : List.of("hold_point", "herd_break", "road_relief")) {
         if (kind.equals("hold_point")) {
            this.markView(s, "field_map", EventPropMark.FIELD_MAP);
         }

         this.waitFile(s, kind + "_live", 90.0F);
         s.waitFor(
            kind + "_shared_wave",
            ANY,
            0.0F,
            20.0F,
            mc -> FieldDispatchHud.current().kind().equals(kind)
               && FieldDispatchHud.current().member().equals("joined")
               && FieldDispatchHud.current().wave() == 1
               && FieldDispatchHud.current().groups().size() >= 2
               && FieldDispatchHud.groupMarksDrawn() > 0
         );
         ArrayList<Integer> enemies = new ArrayList<>(4);
         s.action(kind + "_enemy", ANY, 0.0F, (mc, x) -> {
            for (String id : Files.readString(this.dir.resolve(kind + "_enemy_" + this.role)).split(",")) {
               enemies.add(Integer.parseInt(id.trim()));
            }

            if (enemies.size() != 4 || enemies.stream().distinct().count() != 4L) {
               throw new IllegalStateException("Expected four local enemies for " + kind + ", got " + enemies);
            }
         });
         int[] visible = new int[2];
         groundView(s, kind + "_group_first_person", CameraType.FIRST_PERSON, enemies, visible, 0);
         groundView(s, kind + "_at_post", CameraType.THIRD_PERSON_BACK, enemies, visible, 1);
         s.check(kind + "_local_group_visible", ANY, 0.0F, mc -> Math.max(visible[0], visible[1]) >= 3);
         this.signal(s, kind + "_" + this.role);
      }

      this.waitFile(s, "sacks_live", 90.0F);
      this.markView(s, "supply_sack", EventPropMark.GRAIN_SACK);
      this.signal(s, "sacks_" + this.role);
      this.waitFile(s, "done", 120.0F);
      s.action("unhook", ANY, 0.0F, (mc, x) -> {
         ClientCasts.removeListener(this.onCast);
         NeoForge.EVENT_BUS.unregister(this.onFrame);
         CloverTaskCamera.setQaAllowFirstPerson(false);
      });
      this.signal(s, "done_" + this.role);
      s.done(ANY, 0.1F);
   }

   private static void groundView(ClientAudit.Script s, String name, CameraType camera, List<Integer> enemies, int[] visible, int index) {
      int[] frames = new int[]{0};
      s.action("camera_" + name, ANY, 0.0F, (mc, x) -> mc.options.setCameraType(camera));
      s.waitFor(
         name,
         ANY,
         0.0F,
         8.0F,
         mc -> {
            if (mc.level != null && mc.player != null) {
               float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               Vec3 eye = mc.player.getEyePosition();
               Vec3 lens = mc.gameRenderer.mainCamera().position();
               Vec3 heading = Vec3.ZERO;
               ArrayList<Vec3> projections = new ArrayList<>(enemies.size());
               Vector4f clip = new Vector4f();

               for (int id : enemies) {
                  Entity enemy = mc.level.getEntity(id);
                  if (enemy == null || !enemy.isAlive()) {
                     return false;
                  }

                  Vec3 at = enemy.getPosition(partial).add(0.0, enemy.getBbHeight() * 0.5, 0.0);
                  heading = heading.add(at.subtract(eye).normalize());
                  if (QuestHud.worldToClip(at.x, at.y, at.z, clip)
                     && !(clip.w <= 0.05)
                     && !(Math.abs(clip.x) > 0.88 * clip.w)
                     && !(Math.abs(clip.y) > 0.76 * clip.w)
                     && mc.level.clip(new ClipContext(lens, at, Block.VISUAL, Fluid.NONE, mc.player)).getType() == Type.MISS) {
                     Vec3 screen = new Vec3(clip.x / clip.w, clip.y / clip.w, 0.0);
                     if (projections.stream().noneMatch(q -> q.distanceToSqr(screen) < 0.004)) {
                        projections.add(screen);
                     }
                  }
               }

               face(mc, eye.add(heading.normalize().scale(12.0)));
               int count = projections.size();
               if (++frames[0] < 3 || count < 4 && frames[0] < 5 || count < 3 && frames[0] < 10) {
                  return false;
               } else if (count >= 2 && (index != 1 || visible[0] >= 3 || count >= 3)) {
                  visible[index] = count;
                  s.log(name + " distinct local enemies projected " + count + " of " + enemies);
                  s.captureFrame(mc, name);
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      );
   }

   private void markView(ClientAudit.Script s, String name, EventPropMark mark) {
      s.waitFor("face_" + name, ANY, 0.0F, 15.0F, mc -> {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof DrillProp p && p.eventMark() == mark && p.distanceToSqr(mc.player) < 144.0) {
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               face(mc, p.position().add(0.0, p.getBbHeight() + 0.42, 0.0));
               return !p.hasCustomName() && !p.isCustomNameVisible();
            }
         }

         return false;
      });
      s.waitFor("pixel_" + name, ANY, 0.1F, 10.0F, mc -> EventPropMarks.lastDrawn() == mark && EventPropMarks.drawn() > 0);
      s.capture(name, ANY, 0.2F);
   }

   private void groupView(ClientAudit.Script s, String name, CameraType camera, int earliest) {
      s.action("camera_" + name, ANY, 0.0F, (mc, x) -> mc.options.setCameraType(camera));
      s.waitFor(
         name,
         ANY,
         0.13F,
         30.0F,
         mc -> {
            if (mc.player != null && mc.level != null) {
               long now = mc.level.getGameTime();
               long oldest = 0L;
               Vec3 eye = mc.player.getEyePosition();
               ArrayList<Vec3> directions = new ArrayList<>();
               ArrayList<Vec3> projections = new ArrayList<>();
               Vector4f clip = new Vector4f();

               for (Entity e : mc.level.entitiesForRendering()) {
                  if (e instanceof CloverPerson p && p.npcId().equals("event_witch") && !(p.distanceToSqr(mc.player) > 2025.0)) {
                     oldest = Math.max(oldest, now - p.witchFlightStart());
                     Vec3 at = p.getBoundingBox().getCenter();
                     directions.add(at.subtract(eye).normalize());
                     if (QuestHud.worldToClip(at.x, at.y, at.z, clip)
                        && !(clip.w <= 0.0F)
                        && !(Math.abs(clip.x) > 0.9 * clip.w)
                        && !(Math.abs(clip.y) > 0.8 * clip.w)) {
                        Vec3 screen = new Vec3(clip.x / clip.w, clip.y / clip.w, 0.0);
                        if (projections.stream().noneMatch(q -> q.distanceToSqr(screen) < 0.008)) {
                           projections.add(screen);
                        }
                     }
                  }
               }

               int visible = projections.size();
               if (oldest < earliest || visible < 4 && (visible < 3 || oldest <= earliest + 18)) {
                  int best = 0;
                  Vec3 look = Vec3.ZERO;

                  for (Vec3 seed : directions) {
                     int count = 0;
                     Vec3 aim = Vec3.ZERO;

                     for (Vec3 other : directions) {
                        if (!(seed.dot(other) < 0.54)) {
                           aim = aim.add(other);
                           count++;
                        }
                     }

                     if (count > best) {
                        best = count;
                        look = aim;
                     }
                  }

                  if (best > 0) {
                     face(mc, eye.add(look.normalize().scale(16.0)).add(0.0, 0.9, 0.0));
                  }

                  return false;
               } else {
                  s.log(name + " distinct riders projected " + visible + " at tick " + oldest);
                  s.captureFrame(mc, name);
                  return true;
               }
            } else {
               return false;
            }
         }
      );
   }

   private void frame(Minecraft mc) {
      if (mc.level != null) {
         long now = mc.level.getGameTime();
         int quads = CloverMoveVfxRenderer.lastQuads();

         for (int id : this.lastCast.keySet()) {
            CloverActiveCasts.Cast drawn = CloverActiveCasts.get(id);
            if (drawn != null && drawn.move().id().startsWith("witch_")) {
               String move = drawn.move().id();
               synchronized (this.casts) {
                  this.drawFrames.merge(move, 1, Integer::sum);
                  if (quads > 0) {
                     this.quadFrames.merge(move, 1, Integer::sum);
                     this.maxQuads.merge(move, quads, Math::max);
                  }

                  if (ClientTells.auditWarning(id, now)) {
                     this.tellFrames.merge(move, 1, Integer::sum);
                  }

                  if (quads > 0 && this.tellFrames.getOrDefault(move, 0) > 0 && !Files.exists(this.dir.resolve("seen_" + move + "_" + this.role))) {
                     this.write("seen_" + move + "_" + this.role);
                  }
               }
            }
         }
      }
   }

   private void counters(Minecraft mc, ClientAudit.Script x) throws IOException {
      Map<String, Object> out = new TreeMap<>();
      synchronized (this.casts) {
         for (String move : SPELLS) {
            out.put(
               move,
               Map.of(
                  "casts_received",
                  this.casts.getOrDefault(move, 0),
                  "frames_drawn",
                  this.drawFrames.getOrDefault(move, 0),
                  "frames_with_quads",
                  this.quadFrames.getOrDefault(move, 0),
                  "max_frame_quads",
                  this.maxQuads.getOrDefault(move, 0),
                  "frames_with_authored_tell",
                  this.tellFrames.getOrDefault(move, 0)
               )
            );
            boolean required = !move.equals("witch_curse_bloom") || Files.exists(this.dir.resolve("cast_" + move));
            boolean ok = this.casts.getOrDefault(move, 0) > 0 && this.maxQuads.getOrDefault(move, 0) > 0 && this.tellFrames.getOrDefault(move, 0) > 0;
            x.log(
               "counter "
                  + move
                  + ": casts "
                  + this.casts.getOrDefault(move, 0)
                  + ", max quads "
                  + this.maxQuads.getOrDefault(move, 0)
                  + ", tell frames "
                  + this.tellFrames.getOrDefault(move, 0)
                  + (required ? "" : " (not cast by the server)")
            );
            if (required && !ok) {
               x.fail("witch spell drawn on client " + this.role + ": " + move);
            }
         }
      }

      out.put("cast_views", this.castViews);
      out.put("plain_tell_fallback_peak", ClientTells.auditPeakFallbacks());
      Files.writeString(x.output().resolve("witch-raid-counters.json"), new GsonBuilder().setPrettyPrinting().create().toJson(out));
   }

   private void castView(ClientAudit.Script s, String name, boolean atMe, CameraType camera) {
      long[] armed = new long[]{-1L};
      s.waitFor(name, ANY, 0.0F, 150.0F, mc -> {
         if (mc.level != null && mc.player != null) {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            long now = mc.level.getGameTime();
            if (armed[0] >= 0L) {
               if (now - armed[0] < 2L) {
                  return false;
               } else {
                  s.captureFrame(mc, name);
                  return true;
               }
            } else {
               for (CastStartPayload p : this.lastCast.values()) {
                  long age = now - p.startTick();
                  Entity caster = mc.level.getEntity(p.entityId());
                  if (age >= 8L && age <= 16L && caster != null && CloverActiveCasts.get(p.entityId()) != null) {
                     double d = p.aim().subtract(mc.player.position()).horizontalDistance();
                     if (atMe ? !(d > 3.0) : !(d < 4.0)) {
                        mc.options.setCameraType(camera);
                        face(mc, atMe ? caster.getBoundingBox().getCenter() : caster.getBoundingBox().getCenter().add(p.aim()).scale(0.5));
                        this.castViews.put(name, p.moveId() + " age " + age);
                        s.log(name + ": " + p.moveId() + " from entity " + p.entityId() + " at cast age " + age);
                        armed[0] = now;
                        return false;
                     }
                  }
               }

               return false;
            }
         } else {
            return false;
         }
      });
   }

   private void follow(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         long now = mc.level.getGameTime();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);

         for (CastStartPayload p : this.lastCast.values()) {
            if (now - p.startTick() < 30L && mc.level.getEntity(p.entityId()) != null) {
               face(mc, p.aim());
               return;
            }
         }

         Entity w = nearestWitch(mc);
         if (w != null) {
            face(mc, w.getBoundingBox().getCenter());
         }
      }
   }

   private static List<String> leftovers(Minecraft mc) {
      ArrayList<String> out = new ArrayList<>();
      if (mc.level == null) {
         return out;
      } else {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson p && p.npcId().equals("event_witch")) {
               out.add("witch " + e.getId());
            }

            if (e instanceof DrillProp) {
               out.add("prop " + e.getId());
            }
         }

         if (CloverActiveCasts.count() > 0) {
            out.add("active casts " + CloverActiveCasts.count());
         }

         if (CloverMoveVfxRenderer.lastQuads() > 0) {
            out.add("move quads " + CloverMoveVfxRenderer.lastQuads());
         }

         return out;
      }
   }

   private static Entity nearestWitch(Minecraft mc) {
      Entity best = null;
      if (mc.level != null && mc.player != null) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson p && p.npcId().equals("event_witch") && (best == null || e.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) {
               best = e;
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private static int crates(Minecraft mc, boolean closedOnly) {
      int n = 0;
      if (mc.level != null) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity c && (!closedOnly || !c.isOpen())) {
               n++;
            }
         }
      }

      return n;
   }

   private static Entity crate(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof RewardChestEntity) {
            return e;
         }
      }

      throw new IllegalStateException("no crate");
   }

   private static void face(Minecraft mc, Vec3 at) {
      mc.gui.setScreen(null);
      Vec3 d = at.subtract(mc.player.getEyePosition());
      mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
      mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
   }

   private static void connect(Minecraft mc) {
      String host = System.getProperty("blockclover.qa.server");
      ConnectScreen.startConnecting(
         new TitleScreen(),
         mc,
         ServerAddress.parseString(host),
         new ServerData("Witch raid QA", host, net.minecraft.client.multiplayer.ServerData.Type.OTHER),
         false,
         null
      );
   }

   private void waitFile(ClientAudit.Script s, String file, float seconds) {
      s.waitFor(file, ANY, 0.0F, seconds, mc -> {
         if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }

         return Files.exists(this.dir.resolve(file));
      });
   }

   private void signal(ClientAudit.Script s, String file) {
      s.action(file, ANY, 0.0F, (mc, x) -> this.write(file));
   }

   private void write(String file) {
      try {
         Files.writeString(this.dir.resolve(file), "ok");
      } catch (IOException var3) {
         throw new IllegalStateException(var3);
      }
   }
}
