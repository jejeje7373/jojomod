package com.blockclover.client.stats;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterHeadBounds;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.party.ClientParties;
import com.blockclover.stats.StatusLabelRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class SocialNameplates {
   static final ContextKey<Player> PLAYER = new ContextKey(BlockClover.id("social_name_player"));
   private static final Map<Integer, SocialNameplates.Tag> submitted = new LinkedHashMap<>();
   private static final List<Player> sampledPlayers = new ArrayList<>();
   private static final List<SocialNameplates.Projected> visible = new ArrayList<>();
   private static final Map<Player, SocialNameplates.Sight> sight = new WeakHashMap<>();
   private static final Map<Player, PlayerPlateRules.Plate> plates = new WeakHashMap<>();
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.clientAudit");
   private static final List<SocialNameplates.ShownPlate> shownPlates = new ArrayList<>();
   private static final Matrix4f view = new Matrix4f();
   private static final Vector4f corner = new Vector4f();
   private static double lastDrawTime = -1.0;
   private static final Map<Player, SocialNameplates.Lines> lines = new WeakHashMap<>();
   @Nullable
   private static NameplateBatch pending;
   private static int frame;
   private static float partialTick;
   private static boolean measuring;
   private static boolean skipPlates;
   private static long projectNanos;
   private static long drawNanos;
   private static int maxOffset;
   private static float frameError;
   private static float horizontalError;
   private static int clearanceStep;

   public static void qaMeasure(boolean enabled, boolean skip) {
      measuring = enabled;
      skipPlates = enabled && skip;
      drawNanos = 0L;
      projectNanos = 0L;
      maxOffset = 0;
      frameError = 0.0F;
   }

   public static long qaNanos() {
      return projectNanos + drawNanos;
   }

   public static int qaMaxOffset() {
      return maxOffset;
   }

   public static int qaDrawn() {
      return shownPlates.size();
   }

   public static float qaError() {
      return frameError;
   }

   public static float qaHorizontalError() {
      return horizontalError;
   }

   public static int qaClearanceStep() {
      return clearanceStep;
   }

   private static void compareToRenderedHeads(Minecraft mc) {
      horizontalError = 0.0F;
      frameError = 0.0F;
      int width = mc.getWindow().getWidth();
      int height = mc.getWindow().getHeight();
      HashMap<Integer, SocialNameplates.Projected> positions = new HashMap<>();

      for (SocialNameplates.Projected point : visible) {
         positions.put(point.tag.state.id, point);
      }

      for (SocialNameplates.ShownPlate plate : shownPlates) {
         SocialNameplates.Projected point = positions.get(plate.entityId());
         if (point != null) {
            float dx = point.x * width - plate.x();
            float dy = point.y * height - 2 * point.pixel - plate.bottom();
            horizontalError = Math.max(horizontalError, Math.abs(dx));
            frameError = Math.max(frameError, (float)Math.hypot(dx, dy));
         }
      }
   }

   private SocialNameplates() {
   }

   static void register(IEventBus bus) {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> sampleTick());
      NeoForge.EVENT_BUS.addListener(AfterLevel.class, SocialNameplates::project);
      bus.addListener(e -> e.registerBelow(VanillaGuiLayers.CROSSHAIR, BlockClover.id("social_nameplates"), (gui, delta) -> reserve(delta)));
      bus.addListener(event -> event.addListener(BlockClover.id("social_plate_text"), (ResourceManagerReloadListener)manager -> invalidateText()));
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> clear());
      NeoForge.EVENT_BUS.addListener(Unload.class, e -> {
         if (e.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   public static List<SocialNameplates.ShownPlate> shownPlates() {
      return List.copyOf(shownPlates);
   }

   public static void invalidateText() {
      lines.clear();
   }

   private static void reserve(DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      pending = null;
      if (mc.level != null && !mc.gui.hud.isHidden() && !skipPlates) {
         partialTick = delta.getGameTimeDeltaPartialTick(false);
         pending = new NameplateBatch(mc.gameRenderer.gameRenderState().guiRenderState);
      }
   }

   private static void clear() {
      pending = null;
      lines.clear();
      submitted.clear();
      sampledPlayers.clear();
      visible.clear();
      sight.clear();
      plates.clear();
      shownPlates.clear();
      lastDrawTime = -1.0;
   }

   private static void sampleTick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null && !sampledPlayers.isEmpty()) {
         double now = mc.level.getGameTime() / 20.0;

         for (Player player : sampledPlayers) {
            if (player != mc.player && player.level() == mc.level && !player.isRemoved()) {
               PlayerPlateRules.Plate plate = plates.computeIfAbsent(player, k -> PlayerPlateRules.newPlate());
               PlayerPlateRules.sample(plate, now, player.getHealth(), player.getMaxHealth());
            }
         }
      }
   }

   @Nullable
   private static Player eligible(AvatarRenderState state) {
      Player player = (Player)state.getRenderData(PLAYER);
      return player != null
            && !CharacterRenderer.portrait(state)
            && !CharacterOutline.renderingShadowPass()
            && state.nameTagAttachment != null
            && !ClientFightGroups.hasGhost(state.id)
         ? player
         : null;
   }

   static boolean collect(AvatarRenderState state, Component name, @Nullable Component label) {
      Player player = eligible(state);
      if (player == null) {
         return false;
      } else if (skipPlates) {
         return true;
      } else {
         Component effectiveLabel = state.isDiscrete ? null : label;
         submitted.compute(
            state.id,
            (id, existing) -> existing == null
               ? new SocialNameplates.Tag(state, player, name, effectiveLabel, null)
               : new SocialNameplates.Tag(state, player, name, effectiveLabel, existing.score)
         );
         return true;
      }
   }

   static boolean collectScore(AvatarRenderState state, Component score) {
      Player player = eligible(state);
      if (player == null) {
         return false;
      } else if (skipPlates) {
         return true;
      } else {
         submitted.compute(
            state.id,
            (id, existing) -> existing == null
               ? new SocialNameplates.Tag(state, player, null, null, score)
               : new SocialNameplates.Tag(state, player, existing.name, existing.label, score)
         );
         return true;
      }
   }

   private static void project(AfterLevel event) {
      long start = measuring ? System.nanoTime() : 0L;
      visible.clear();
      sampledPlayers.clear();
      shownPlates.clear();
      maxOffset = 0;
      clearanceStep = 0;
      drawNanos = 0L;
      frame++;
      NameplateBatch batch = pending;
      pending = null;
      Minecraft mc = Minecraft.getInstance();
      double now = mc.level == null ? -1.0 : ((double)mc.level.getGameTime() + partialTick) / 20.0;
      double dt = lastDrawTime < 0.0 ? 0.0 : Math.clamp(now - lastDrawTime, 0.0, 0.1);
      lastDrawTime = now;
      Matrix4fc worldProjection = CloverBookViewProjection.worldProjection();
      if (batch != null
         && mc.level != null
         && mc.player != null
         && !mc.gui.hud.isHidden()
         && !submitted.isEmpty()
         && Math.abs(worldProjection.m11()) >= 1.0E-4F) {
         Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
         view.set(worldProjection).mul(event.getModelViewMatrix());

         for (SocialNameplates.Tag tag : submitted.values()) {
            if (tag.player.level() == mc.level && !ClientFightGroups.hasGhost(tag.state.id)) {
               project(mc, camera, worldProjection, tag, dt);
            }
         }

         visible.sort(
            Comparator.comparingDouble(SocialNameplates.Projected::priority)
               .reversed()
               .thenComparingDouble(SocialNameplates.Projected::depth)
               .thenComparingInt(p -> p.tag.state.id)
         );
      }

      submitted.clear();
      if (measuring) {
         projectNanos = System.nanoTime() - start;
      }

      if (batch != null && !visible.isEmpty()) {
         draw(batch, now, dt);
      }

      if (measuring) {
         compareToRenderedHeads(mc);
      }
   }

   private static void project(Minecraft mc, Vec3 camera, Matrix4fc worldProjection, SocialNameplates.Tag tag, double dt) {
      AvatarRenderState state = tag.state;
      if (!(camera.distanceToSqr(state.x, state.y, state.z) > 4096.0)) {
         Vec3 anchor = new Vec3(state.x, state.y, state.z).add(state.nameTagAttachment);
         AABB head = (AABB)state.getRenderData(CharacterHeadBounds.POSED);
         Vec3 top = head == null
            ? anchor.subtract(camera).add(0.0, 0.35, 0.0)
            : new Vec3((head.minX + head.maxX) * 0.5, head.maxY, (head.minZ + head.maxZ) * 0.5);
         view.transform(corner.set((float)top.x, (float)top.y, (float)top.z, 1.0F));
         if (!(corner.w <= 0.05F)) {
            float depth = corner.w;
            float x = corner.x / depth;
            float y = corner.y / depth;
            if (!(Math.abs(x) > 1.15F) && !(y < -1.1F) && !(y > 1.1F)) {
               if (head != null) {
                  for (int i = 0; i < 8; i++) {
                     view.transform(
                        corner.set(
                           (float)((i & 1) == 0 ? head.minX : head.maxX),
                           (float)((i & 2) == 0 ? head.minY : head.maxY),
                           (float)((i & 4) == 0 ? head.minZ : head.maxZ),
                           1.0F
                        )
                     );
                     if (corner.w > 0.05F) {
                        y = Math.max(y, corner.y / corner.w);
                     }
                  }

                  if (y > 1.5F) {
                     return;
                  }
               }

               int height = mc.getWindow().getHeight();
               int pixel = Math.clamp((long)Math.round(Math.abs(worldProjection.m11()) * height * 0.0125F / depth), 1, 6);
               long tick = mc.level.getGameTime();
               SocialNameplates.Sight ray = sight.get(tag.player);
               boolean everyTick = state.isDiscrete
                  || tag.player != mc.player && PlayerPlateRules.needsEveryTickSight(plates.get(tag.player), tag.player.getHealth(), tag.player.getMaxHealth());
               if (SocialNameplateRules.shouldRefreshSight(everyTick, ray != null, tick, ray == null ? 0L : ray.tick)) {
                  BlockHitResult hit = mc.level.clip(new ClipContext(camera, camera.add(top), Block.COLLIDER, Fluid.NONE, mc.player));
                  ray = new SocialNameplates.Sight(tick, hit.getType() != Type.MISS);
                  sight.put(tag.player, ray);
               }

               if (!state.isDiscrete || !ray.occluded) {
                  if (tag.player != mc.player) {
                     sampledPlayers.add(tag.player);
                  }

                  float dist = (float)camera.distanceTo(anchor);
                  SocialNameplates.Lines text = lines.computeIfAbsent(tag.player, ignored -> new SocialNameplates.Lines());
                  float screenX = (1.0F + x) * 0.5F;
                  float screenY = (1.0F - y) * 0.5F;
                  float px = screenX * mc.getWindow().getWidth();
                  boolean continuous = text.lastFrame == frame - 1;
                  if (!continuous) {
                     text.speed = 0.0F;
                  } else if (dt > 0.0) {
                     float limit = mc.getWindow().getWidth() * 0.5F;
                     text.speed = Math.clamp((float)((px - text.lastX) / dt), -limit, limit);
                  }

                  double travel = Math.hypot(state.x - text.worldX, state.z - text.worldZ);
                  text.motion = continuous ? SocialNameplateRules.motion(text.motion, travel, dt) : 0.0;
                  float priority = SocialNameplateRules.priority(
                     Math.round(screenY * height) - 2 * pixel, pixel, continuous ? text.clearance : 0.0, text.motion
                  );
                  text.lastX = px;
                  text.worldX = state.x;
                  text.worldZ = state.z;
                  visible.add(new SocialNameplates.Projected(tag, screenX, screenY, depth, dist, pixel, ray.occluded, text, priority));
               }
            }
         }
      }
   }

   private static boolean isCreativeOrSpectator(Minecraft mc, Player player) {
      ClientPacketListener connection = mc.getConnection();
      PlayerInfo info = connection == null ? null : connection.getPlayerInfo(player.getUUID());
      if (info != null) {
         GameType mode = info.getGameMode();
         return mode == GameType.CREATIVE || mode == GameType.SPECTATOR;
      } else {
         return player.isCreative() || player.isSpectator();
      }
   }

   private static void draw(NameplateBatch batch, double now, double dt) {
      long start = measuring ? System.nanoTime() : 0L;
      Minecraft mc = Minecraft.getInstance();
      if (!visible.isEmpty() && !mc.gui.hud.isHidden()) {
         int width = mc.getWindow().getWidth();
         int height = mc.getWindow().getHeight();
         int guiScale = mc.getWindow().getGuiScale();
         float invScale = SocialNameplateRules.pixelScale(guiScale);
         if (!(invScale <= 0.0F) && width > 0 && height > 0) {
            int plateColor = SocialNameplateRules.plateColor(mc.options.getBackgroundOpacity(0.25F));
            boolean drawPlate = plateColor >>> 24 != 0;
            int lineHeight = 9;
            int labelStep = StatusLabelRules.lineStep();
            PlayerPlateRules.Size plateSize = PlayerPlateRules.config().size();
            List<SocialNameplateRules.Rect> occupied = new ArrayList<>();

            for (SocialNameplates.Projected p : visible) {
               SocialNameplates.Tag tag = p.tag;
               int unit = p.pixel;
               Player player = tag.player;
               boolean self = player == mc.player;
               boolean invisible = tag.state.isInvisible || tag.state.isInvisibleToPlayer || player.isInvisible();
               PlayerPlateRules.Who who = new PlayerPlateRules.Who(
                  p.dist,
                  tag.name != null,
                  p.occluded,
                  tag.state.isDiscrete,
                  invisible,
                  ClientFightGroups.hasGhost(tag.state.id),
                  KitchenCooks.all().containsKey(tag.state.id),
                  isCreativeOrSpectator(mc, player),
                  self
               );
               PlayerPlateRules.Plate plate = plates.computeIfAbsent(player, k -> PlayerPlateRules.newPlate());
               float rawHealth = player.getHealth();
               float rawMax = player.getMaxHealth();
               PlayerPlateRules.begin(plate, now, rawHealth, rawMax);
               PlayerPlateRules.tick(plate, now, dt, who);
               PlayerPlateRules.View plateView = PlayerPlateRules.view(plate, now);
               int liftPx = PlayerPlateRules.liftPx(plateView, unit);
               boolean barVisible = plateView.cover() > 0.0;
               boolean barSpace = liftPx > 0 || barVisible;
               int ink = SocialNameplateRules.ink(tag.state.isDiscrete, p.occluded);
               SocialNameplates.Lines text = p.text;
               int nameWidth = text.name.measure(mc.font, tag.name, ink);
               int labelWidth = text.label.measure(mc.font, tag.label, ink);
               int scoreWidth = text.score.measure(mc.font, tag.score, ink);
               int flags = (barSpace ? 1 : 0) | (tag.score != null ? 2 : 0) | (tag.name != null ? 4 : 0) | (tag.label != null ? 8 : 0);
               if (text.layout == null || nameWidth != text.nameWidth || labelWidth != text.labelWidth || scoreWidth != text.scoreWidth || text.flags != flags) {
                  text.nameWidth = nameWidth;
                  text.labelWidth = labelWidth;
                  text.scoreWidth = scoreWidth;
                  text.flags = flags;
                  text.layout = SocialNameplateRules.layout(
                     lineHeight,
                     labelStep,
                     10,
                     nameWidth,
                     labelWidth,
                     scoreWidth,
                     tag.name != null,
                     tag.label != null,
                     tag.score != null,
                     barSpace,
                     plateSize.width(),
                     plateSize.rowStep(),
                     plateSize.gapAbove()
                  );
               }

               SocialNameplateRules.Layout layout = text.layout;
               int span = (layout.maxWidth() * unit + 1) / 2;
               int x = Math.round(p.x * width);
               int rowsPx = SocialNameplateRules.totalHeightPx(layout.rows(), unit, liftPx);
               int headBottom = Math.round(p.y * height) - 2 * unit;
               if (x + span > 0 && x - span < width && headBottom > 0 && headBottom - rowsPx < height) {
                  boolean continuous = text.lastFrame == frame - 1;
                  int old = (int)Math.round(text.clearance);
                  text.lastFrame = frame;
                  text.clearance = SocialNameplateRules.release(text.clearance, unit, dt, continuous);
                  int desired = headBottom - (int)Math.round(text.clearance);
                  int bottom = SocialNameplateRules.place(x, span, headBottom, rowsPx, unit, text.speed, desired, occupied);
                  int offset = headBottom - bottom;
                  if (bottom != desired) {
                     text.clearance = offset;
                  }

                  if (bottom > 0) {
                     SocialNameplateRules.reserve(occupied, new SocialNameplateRules.Rect(x - span, bottom - rowsPx, x + span, bottom, text.speed));
                     if (measuring) {
                        maxOffset = Math.max(maxOffset, offset);
                        if (continuous) {
                           clearanceStep = Math.max(clearanceStep, Math.abs(old - offset));
                        }
                     }

                     boolean party = !self && ClientParties.isMember(player.getUUID());
                     if (tag.score != null || barVisible) {
                        batch.position(x, bottom, unit, invScale);
                        if (tag.score != null) {
                           if (drawPlate) {
                              batch.fill(
                                 SocialNameplateRules.plateLeft(scoreWidth),
                                 layout.scoreY() - 1,
                                 SocialNameplateRules.plateRight(scoreWidth),
                                 layout.scoreY() + lineHeight,
                                 plateColor
                              );
                           }

                           batch.text(text.score, layout.scoreY());
                        }

                        if (barVisible) {
                           PlayerPlatePaint.emit(-plateSize.width() / 2, layout.barY(), plateView, party, batch);
                        }
                     }

                     if (tag.name != null) {
                        batch.position(x, bottom - liftPx, unit, invScale);
                        if (drawPlate) {
                           batch.fill(
                              SocialNameplateRules.plateLeft(nameWidth),
                              layout.nameY() - 1,
                              SocialNameplateRules.plateRight(nameWidth),
                              layout.nameY() + lineHeight,
                              plateColor
                           );
                        }

                        batch.text(text.name, layout.nameY());
                        if (tag.label != null) {
                           batch.text(text.label, layout.labelY());
                        }
                     }

                     if (AUDIT || measuring) {
                        shownPlates.add(
                           new SocialNameplates.ShownPlate(
                              tag.state.id,
                              player.getScoreboardName(),
                              rawHealth,
                              rawMax,
                              plateView.cover(),
                              plateView.lift(),
                              plateView.fill(),
                              plateView.trail(),
                              plateView.low(),
                              plateView.hasHeal(),
                              party,
                              p.occluded,
                              x,
                              bottom,
                              liftPx,
                              unit,
                              offset
                           )
                        );
                     }
                  }
               }
            }

            batch.finish();
            if (measuring) {
               drawNanos = System.nanoTime() - start;
            }
         }
      }
   }

   private static final class Lines {
      final NameplateBatch.Line name = new NameplateBatch.Line();
      final NameplateBatch.Line label = new NameplateBatch.Line();
      final NameplateBatch.Line score = new NameplateBatch.Line();
      SocialNameplateRules.Layout layout;
      int nameWidth = -1;
      int scoreWidth;
      int labelWidth;
      int flags;
      double clearance;
      float lastX;
      float speed;
      double worldX;
      double worldZ;
      double motion;
      int lastFrame = -1;
   }

   private record Projected(
      SocialNameplates.Tag tag, float x, float y, float depth, float dist, int pixel, boolean occluded, SocialNameplates.Lines text, float priority
   ) {
   }

   public record ShownPlate(
      int entityId,
      String name,
      double health,
      double maxHealth,
      double cover,
      double lift,
      double fill,
      double trail,
      boolean low,
      boolean hasHeal,
      boolean party,
      boolean occluded,
      int x,
      int bottom,
      int liftPx,
      int unit,
      int clearancePx
   ) {
   }

   private record Sight(long tick, boolean occluded) {
   }

   private record Tag(AvatarRenderState state, Player player, @Nullable Component name, @Nullable Component label, @Nullable Component score) {
   }
}
