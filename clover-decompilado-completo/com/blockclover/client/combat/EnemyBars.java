package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.render.CloverPipelineHealth;
import com.blockclover.client.ui.CloverSafeBars;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.combat.BossBarRules;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.EnemyBarPayload;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class EnemyBars {
   private static final int RAY_EVERY = 4;
   private static final Matrix4f VIEW_PROJ = new Matrix4f();
   private static final Identifier AIM_TEXTURE = BlockClover.id("textures/gui/combat/melee_focus.png");
   private static final int AIM_WIDTH = 13;
   private static final int AIM_HEIGHT = 9;
   private static final Map<Integer, EnemyBars.Enemy> ENEMIES = new HashMap<>();
   private static final List<EnemyBars.Slot> SLOTS = new ArrayList<>();
   private static final Map<String, CloverUiTexture> GLOWS = new HashMap<>();
   private static final List<EnemyBars.Shown> SHOWN = new ArrayList<>();
   private static List<EnemyBars.Draw> pendingDraws = List.of();
   @Nullable
   private static EnemyBars.AimMark pendingAim;
   private static int pendingWidth;
   private static int pendingHeight;
   private static long worldFrame;
   private static long pendingFrame = -1L;
   private static int focused = -1;
   private static int pendingHitFocus = -1;
   private static long pendingHitFocusUntil = Long.MIN_VALUE;
   private static int shownTarget = -1;
   private static int aimTexel;
   @Nullable
   private static EnemyBars.AimMark shownAim;
   private static double last;
   private static boolean loggedFrameError;
   private static boolean qaMarksOnly;

   public static void setQaMarksOnly(boolean enabled) {
      qaMarksOnly = enabled;
   }

   private EnemyBars() {
   }

   static void register(IEventBus modBus) {
      for (int i = 0; i < 8; i++) {
         SLOTS.add(new EnemyBars.Slot(i));
      }

      modBus.addListener(event -> event.registerBelow(VanillaGuiLayers.CROSSHAIR, BlockClover.id("enemy_bars"), EnemyBars::renderGui));
      modBus.addListener(EventPriority.LOWEST, event -> event.registerAboveAll(BlockClover.id("boss_bars"), (gui, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         BossBars.render(gui, mc, mc.level == null ? 0.0 : now(mc));
      }));
      NeoForge.EVENT_BUS.addListener(EnemyBars::onAfterLevel);
      NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, event -> {
         if (event.getLevel().isClientSide() && BossBars.active(event.getEntity().getId())) {
            conceal(event.getEntity().getId());
         }
      });
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> clear());
      NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
         if (event.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   public static List<EnemyBars.Shown> shown() {
      return List.copyOf(SHOWN);
   }

   public static int shownTarget() {
      return shownTarget;
   }

   @Nullable
   public static int[] shownAimRect() {
      EnemyBars.AimMark m = shownAim;
      return m == null ? null : new int[]{m.x, m.y, 13 * m.texel, 9 * m.texel};
   }

   public static int aimMarkHeight(Entity entity, Vec3 cam, int mainHeight) {
      Minecraft mc = Minecraft.getInstance();
      Window window = mc.getWindow();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      double fov = CloverSafeBars.fovDegrees(CloverBookViewProjection.worldProjection());
      int w = window.getWidth() > 0 ? window.getWidth() : mc.gameRenderer.mainRenderTarget().width;
      int h = mainHeight > 0 ? mainHeight : Math.max(1, window.getHeight());
      return 9 * EnemyBarRules.texelPx(aimHead(entity, partial).distanceTo(cam), w, h, CloverTexelFrame.monitorHeight(window), fov, aimTexel);
   }

   public static int focused() {
      return focused;
   }

   public static void onConfirmedMeleeHit(int entityId) {
      if (entityId >= 0) {
         if (ENEMIES.containsKey(entityId)) {
            focused = entityId;
            pendingHitFocus = -1;
         } else {
            Minecraft mc = Minecraft.getInstance();
            pendingHitFocus = entityId;
            pendingHitFocusUntil = mc.level == null ? Long.MIN_VALUE : mc.level.getGameTime() + 10L;
         }
      }
   }

   static void receive(EnemyBarPayload p) {
      Minecraft mc = Minecraft.getInstance();
      if (p.is(16) && p.is(4)) {
         conceal(p.entity());
      } else if (mc.level != null && !ClientFightGroups.hasGhost(p.entity())) {
         if (p.is(16)) {
            BossBars.receive(p, mc.level.getGameTime());
         } else if (!BossBarRules.major(p.kit())) {
            BossBars.remove(p.entity());
         }

         double now = now(mc);
         EnemyBars.Enemy e = ENEMIES.get(p.entity());
         boolean over = p.is(4);
         if (e == null || e.bar.diedAt >= 0.0 && !over) {
            if (over) {
               return;
            }

            drop(e);
            e = new EnemyBars.Enemy(p);
            ENEMIES.put(p.entity(), e);
            if (mc.level.getEntity(e.id) instanceof LivingEntity entity) {
               health(e, entity, now);
               if (p.before() > e.bar.health) {
                  double to = e.bar.health;
                  e.bar.health = e.bar.chipFrom = e.bar.healFrom = Math.min(1.0F, p.before());
                  EnemyBarRules.onHealth(e.bar, now, to);
               }
            }
         }

         if (!p.kit().equals(e.state.kit())) {
            e.name = name(p.kit());
         }

         e.state = p;
         double at = now - p.ago() / 20.0;
         if (at > e.bar.fought) {
            EnemyBarRules.onFight(e.bar, at);
         }

         if (over) {
            EnemyBarRules.onDeath(e.bar, now, true);
         } else if (p.entity() == pendingHitFocus && mc.level.getGameTime() <= pendingHitFocusUntil) {
            focused = p.entity();
            pendingHitFocus = -1;
         }
      }
   }

   public static void conceal(int entityId) {
      BossBars.remove(entityId);
      drop(ENEMIES.get(entityId));
   }

   private static String name(String kit) {
      for (String key : new String[]{"blockclover.prelude.enemy." + kit, "blockclover.prelude.npc." + kit}) {
         if (Language.getInstance().has(key)) {
            return Component.translatable(key).getString();
         }
      }

      return "";
   }

   private static double now(Minecraft mc) {
      return ((double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) / 20.0;
   }

   private static void onAfterLevel(AfterLevel event) {
      worldFrame++;
      pendingDraws = List.of();
      pendingAim = null;
      pendingWidth = 0;
      pendingHeight = 0;
      pendingFrame = -1L;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         try {
            projectFrame(mc, event);
         } catch (RuntimeException var3) {
            if (!loggedFrameError) {
               loggedFrameError = true;
               BlockClover.LOGGER.warn("Enemy bars: projection hiccup (will keep retrying next frame)", var3);
            }
         }
      } else {
         SHOWN.clear();
         shownTarget = -1;
         shownAim = null;
      }
   }

   private static void projectFrame(Minecraft mc, AfterLevel event) {
      double now = now(mc);
      double dt = Math.clamp(now - last, 0.0, 0.1);
      last = now;
      Matrix4fc worldProj = CloverSafeBars.resolveProjection(
         CloverBookViewProjection.worldProjection(), event.getLevelRenderState().cameraRenderState.projectionMatrix
      );
      if (worldProj != null) {
         Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
         Matrix4fc view = event.getModelViewMatrix();
         VIEW_PROJ.set(worldProj).mul(view);
         Iterator<EnemyBars.Enemy> it = ENEMIES.values().iterator();

         while (it.hasNext()) {
            EnemyBars.Enemy e = it.next();
            if (ClientFightGroups.hasGhost(e.id)) {
               free(e);
               it.remove();
            } else {
               boolean hadMarks = e.marks.height() > 0;
               follow(mc, e, cam, now, dt);
               boolean idle = e.marks.height() == 0 && (e.bar.alpha <= 0.0 || hadMarks) && now - e.bar.fought >= 8.0;
               if (EnemyBarRules.gone(e.bar, now) || idle && e.bar.diedAt < 0.0 && !BossBars.active(e.id)) {
                  free(e);
                  it.remove();
               }
            }
         }

         reclaimOrphanSlots();
         if (!hiddenByHudOrMode(mc)) {
            Entity aimed = qaMarksOnly ? null : CloverShoulderAim.meleeIndicatorTarget(mc.player);
            if (aimed != null || !ENEMIES.isEmpty()) {
               int width = mc.getWindow().getWidth();
               int height = mc.getWindow().getHeight();
               if (width > 0 && height > 0) {
                  double fov = CloverSafeBars.fovDegrees(worldProj);
                  int monitorHeight = CloverTexelFrame.monitorHeight(mc.getWindow());
                  EnemyBars.AimMark mark = aimed == null ? null : aimMark(mc, aimed, width, height, monitorHeight, cam, fov);
                  List<EnemyBars.Draw> bars = List.of();
                  if (!ENEMIES.isEmpty()) {
                     if (mark != null && ENEMIES.containsKey(mark.entity)) {
                        focused = mark.entity;
                     } else {
                        focus(mc.level, cam, new Vec3(-view.m02(), -view.m12(), -view.m22()), now);
                     }

                     bars = layout(width, height, monitorHeight, cam, now, fov, mark);
                  }

                  pendingDraws = bars;
                  pendingAim = mark;
                  pendingWidth = width;
                  pendingHeight = height;
                  pendingFrame = worldFrame;
               }
            }
         }
      }
   }

   private static boolean hiddenByHudOrMode(Minecraft mc) {
      return mc.gui.hud.isHidden() && !qaMarksOnly || mc.player.isSpectator() || mc.player.isDeadOrDying() || UnlockMoment.active();
   }

   private static void reclaimOrphanSlots() {
      for (EnemyBars.Slot slot : SLOTS) {
         if (slot.owner != null && ENEMIES.get(slot.owner.id) != slot.owner) {
            slot.owner = null;
         }
      }
   }

   @Nullable
   private static EnemyBars.AimMark aimMark(Minecraft mc, Entity entity, int width, int height, int monitorHeight, Vec3 cam, double fov) {
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vec3 feet = entity.getPosition(partial);
      Vec3 head = aimHead(entity, partial);
      if (!mc.options.getCameraType().isFirstPerson() && blocked(mc, cam, head) && blocked(mc, cam, entity.getEyePosition(partial))) {
         return null;
      } else {
         CloverSafeBars.Projected pos = CloverSafeBars.project(head.x - cam.x, head.y - cam.y, head.z - cam.z, VIEW_PROJ, width, height);
         if (pos == null) {
            return null;
         } else {
            aimTexel = EnemyBarRules.texelPx(head.distanceTo(cam), width, height, monitorHeight, fov, aimTexel);
            int x = pos.x() - 13 * aimTexel / 2;
            int y = pos.y() - 9 * aimTexel;
            if (x + 13 * aimTexel > 0 && x < width && y < height) {
               if (y < 0) {
                  CloverSafeBars.Projected feetProj = CloverSafeBars.project(feet.x - cam.x, feet.y - cam.y, feet.z - cam.z, VIEW_PROJ, width, height);
                  if (feetProj == null || feetProj.ndcY() > 1.0F) {
                     return null;
                  }

                  y = 0;
               }

               return new EnemyBars.AimMark(entity.getId(), x, y, aimTexel);
            } else {
               return null;
            }
         }
      }
   }

   private static Vec3 aimHead(Entity entity, float partial) {
      EntityDimensions standing = entity.getDimensions(Pose.STANDING);
      double crown = standing.height();
      Vec3 top = standing.attachments().getNullable(EntityAttachment.PASSENGER, 0, 0.0F);
      if (top != null) {
         crown = Math.max(crown, top.y);
      }

      return entity.getPosition(partial).add(0.0, crown + 0.12, 0.0);
   }

   private static void follow(Minecraft mc, EnemyBars.Enemy e, Vec3 cam, double now, double dt) {
      boolean here = mc.level.getEntity(e.id) instanceof LivingEntity;
      if (here) {
         LivingEntity entity = (LivingEntity)mc.level.getEntity(e.id);
         e.marks = entity.isAlive() ? CombatStatusMarks.row(entity) : CombatStatusMarks.EMPTY;
         e.concealed = CloverLotusStatus.of(entity).cloakUntil() > entity.level().getGameTime() && !CloverLotusCombat.ally(mc.player, entity);
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 feet = entity.getPosition(partial);
         e.feet = feet;
         e.eye = feet.add(0.0, entity.getEyeHeight(), 0.0);
         e.anchor = e.marks.height() > 0
            ? aimHead(entity, partial)
            : feet.add(0.0, EnemyBarRules.anchorHeight(entity.getDimensions(Pose.STANDING).height()), 0.0);
         health(e, entity, now);
      } else {
         e.marks = CombatStatusMarks.EMPTY;
      }

      e.dist = e.seen() ? e.anchor.distanceTo(cam) : Double.MAX_VALUE;
      long tick = mc.level.getGameTime();
      if (e.seen() && e.dist <= 26.0 && Math.abs(tick - e.rayAt) >= 4L) {
         e.rayAt = tick;
         e.occluded = blocked(mc, cam, e.anchor) && blocked(mc, cam, e.eye);
      }

      EnemyBarRules.tick(e.bar, now, dt, new EnemyBarRules.Who(false, here ? e.dist : Double.MAX_VALUE, e.occluded, e.hidden, e.marks.height() > 0));
   }

   private static void health(EnemyBars.Enemy e, LivingEntity entity, double now) {
      if (entity.getCustomName() != null) {
         e.name = entity.getCustomName().getString();
      }

      float health = entity.getHealth();
      float max = entity.getMaxHealth();
      double share = health / Math.max(1.0F, max);
      if (max != e.max) {
         e.bar.health = e.bar.chipFrom = e.bar.healFrom = share;
      } else if (health != e.health) {
         EnemyBarRules.onHealth(e.bar, now, share);
      }

      e.health = health;
      e.max = max;
      if (health <= 0.0F) {
         EnemyBarRules.onDeath(e.bar, now, false);
      }
   }

   private static boolean blocked(Minecraft mc, Vec3 from, Vec3 to) {
      return mc.level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, mc.player)).getType() != Type.MISS;
   }

   private static void focus(ClientLevel level, Vec3 cam, Vec3 look, double now) {
      EnemyBars.Enemy best = null;
      double least = Double.MAX_VALUE;

      for (EnemyBars.Enemy e : ENEMIES.values()) {
         if (e.bar.alpha > 0.0 && e.bar.diedAt < 0.0 && level.getEntity(e.id) instanceof LivingEntity entity) {
            Vec3 hit = (Vec3)entity.getBoundingBox().inflate(0.3).clip(cam, cam.add(look.scale(26.0))).orElse(null);
            if (hit != null && hit.distanceToSqr(cam) < least) {
               least = hit.distanceToSqr(cam);
               best = e;
            }
         }
      }

      EnemyBars.Enemy before = ENEMIES.get(focused);
      if (best != null) {
         focused = best.id;
      } else if (before == null || before.bar.alpha <= 0.0) {
         focused = ENEMIES.values()
            .stream()
            .filter(ex -> ex.bar.alpha > 0.0 && ex.bar.diedAt < 0.0)
            .min(Comparator.comparingDouble(ex -> ex.dist))
            .map(ex -> ex.id)
            .orElse(-1);
      }
   }

   private static List<EnemyBars.Draw> layout(int width, int height, int monitorHeight, Vec3 cam, double now, double fov, @Nullable EnemyBars.AimMark mark) {
      Map<Integer, EnemyBars.Draw> all = new HashMap<>();
      List<EnemyBarRules.Placed> places = new ArrayList<>();

      for (EnemyBars.Enemy e : ENEMIES.values()) {
         boolean marksOnly = qaMarksOnly || BossBarRules.major(e.state.kit()) || now - e.bar.fought >= 8.0 && e.marks.height() > 0;
         if (!e.concealed && e.seen() && !(e.bar.alpha <= 0.0) && (!marksOnly || e.marks.height() != 0)) {
            CloverSafeBars.Projected proj = CloverSafeBars.project(e.anchor.x - cam.x, e.anchor.y - cam.y, e.anchor.z - cam.z, VIEW_PROJ, width, height);
            if (proj == null) {
               free(e);
            } else {
               e.texel = EnemyBarRules.texelPx(e.dist, width, height, monitorHeight, fov, e.texel);
               EnemyBarPayload s = e.state;
               EnemyBarRules.Tier tier = EnemyBarRules.Tier.values()[Math.clamp((long)s.tier(), 0, 2)];
               boolean target = e.id == focused;
               boolean standard = tier == EnemyBarRules.Tier.STANDARD;
               EnemyBarPaint.Spec spec = new EnemyBarPaint.Spec(
                  tier, s.level(), e.name, target || !standard, s.floor(), s.phaseAt(), s.is(1), s.is(2), e.id, s.poise(), false
               );
               EnemyBarPaint.Size size = EnemyBarPaint.size(spec);
               int footY = proj.y();
               if (e.marks.height() > 0) {
                  footY -= (size.h() - size.ay() + e.marks.height()) * e.texel;
               }

               if (mark != null && e.id == mark.entity) {
                  int belowFoot = size.h() - size.ay() + e.marks.height();
                  footY = Math.min(footY, mark.y - (belowFoot + 1) * e.texel);
                  if (footY - size.ay() * e.texel < 0) {
                     footY = mark.y + 9 * mark.texel + (size.ay() + 1) * e.texel;
                  }
               } else if (footY - size.ay() * e.texel < 0) {
                  CloverSafeBars.Projected feetProj = CloverSafeBars.project(e.feet.x - cam.x, e.feet.y - cam.y, e.feet.z - cam.z, VIEW_PROJ, width, height);
                  if (feetProj != null) {
                     footY = CloverSafeBars.clampTopFootY(footY, size.ay(), e.texel, feetProj.y(), height);
                  }
               }

               int rectX = proj.x() - size.ax() * e.texel;
               int rectY = footY - size.ay() * e.texel;
               int rectW = size.w() * e.texel;
               int rectH = (size.h() + e.marks.height()) * e.texel;
               if (!CloverSafeBars.intersectsViewport(rectX, rectY, rectW, rectH, width, height)) {
                  e.hidden = false;
                  free(e);
               } else {
                  int placedW = Math.max(size.pw() + size.len() + 6, size.w() - 12);
                  EnemyBarRules.Placed at = new EnemyBarRules.Placed(
                     e.id,
                     proj.x(),
                     footY,
                     placedW * e.texel,
                     (13 + (spec.showName() ? 9 : 0) + e.marks.height()) * e.texel,
                     e.texel,
                     e.dist,
                     target,
                     target || !standard || s.is(8),
                     e.bar.diedAt >= 0.0,
                     e.hidden,
                     e.lift
                  );
                  places.add(at);
                  all.put(e.id, new EnemyBars.Draw(e, spec, EnemyBarRules.view(e.bar, now), size, at, now, marksOnly));
               }
            }
         } else {
            free(e);
         }
      }

      Map<Integer, Integer> ys = EnemyBarRules.layout(places);
      List<EnemyBars.Draw> out = new ArrayList<>();

      for (EnemyBars.Draw d : all.values()) {
         Integer y = ys.get(d.enemy.id);
         d.enemy.hidden = y == null;
         if (y != null) {
            d.enemy.lift = d.at.y() - y;
         }

         if (d.view.cover() > 0.0) {
            out.add(d);
         } else {
            free(d.enemy);
         }
      }

      out.sort(Comparator.comparingDouble(dx -> dx.enemy.dist));
      if (out.size() > 8) {
         for (int i = 8; i < out.size(); i++) {
            free(out.get(i).enemy);
         }

         out = new ArrayList<>(out.subList(0, 8));
      }

      if (!CloverPipelineHealth.preferSolidBars()) {
         for (EnemyBars.Draw d : out) {
            paintSlotSafe(d);
         }
      }

      return out.reversed();
   }

   private static void paintSlotSafe(EnemyBars.Draw d) {
      EnemyBars.Enemy e = d.enemy;
      if (e.slot == null) {
         e.slot = SLOTS.stream().filter(s -> s.owner == null).findFirst().orElse(null);
         if (e.slot == null) {
            return;
         }

         e.slot.owner = e;
         e.slot.painted = null;
      }

      EnemyBarRules.View v = d.view;
      int len = d.size.len();
      EnemyBars.Key key = new EnemyBars.Key(
         d.spec,
         EnemyBarPaint.texels(len, v.fill()),
         EnemyBarPaint.texels(len, v.chip()),
         v.heal() == null ? -1 : EnemyBarPaint.texels(len, v.heal()[0]),
         v.heal() == null ? 0.0 : v.heal()[2],
         v.flash(),
         v.dead(),
         v.front(),
         d.spec.stunned() ? EnemyBarPaint.march(d.now) : 0,
         e.marks,
         d.marksOnly
      );
      EnemyBars.Slot slot = e.slot;
      if (slot.texture.id() == null || !key.equals(slot.painted)) {
         try {
            CloverTexelSurface s;
            if (d.marksOnly) {
               s = new CloverTexelSurface(e.marks.width(), e.marks.height());
               CombatStatusMarks.paint(s, e.marks, 0, 0);
            } else {
               s = CombatStatusMarks.under(EnemyBarPaint.paint(d.spec, v, d.now), e.marks);
            }

            slot.texture.upload(s);
            slot.painted = key;
            slot.w = s.w;
            slot.h = s.h;
         } catch (RuntimeException var7) {
            CloverPipelineHealth.markTexturePathFailed("enemy bar texture upload", var7);
            slot.texture.retire();
            slot.painted = null;
         }
      }
   }

   @Nullable
   private static Identifier glowId(EnemyBarPaint.Spec spec, EnemyBarPaint.Size size) {
      try {
         CloverUiTexture texture = GLOWS.computeIfAbsent(
            spec.tier().name().toLowerCase(Locale.ROOT) + "_" + size.pw(), k -> new CloverUiTexture("enemy_bar_glow_" + k)
         );
         if (texture.id() == null) {
            EnemyBarPaint.Glow mask = EnemyBarPaint.glowMask(spec);
            CloverTexelSurface s = new CloverTexelSurface(mask.w(), mask.h());

            for (int i = 0; i < s.data.length; i++) {
               s.data[i] = Math.round(mask.alpha()[i] * 255.0F) << 24 | 16777215;
            }

            texture.upload(s);
         }

         return texture.id();
      } catch (RuntimeException var6) {
         CloverPipelineHealth.markTexturePathFailed("enemy bar glow upload", var6);
         return null;
      }
   }

   private static void renderGui(GuiGraphicsExtractor gui, DeltaTracker delta) {
      SHOWN.clear();
      shownTarget = -1;
      shownAim = null;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null && pendingFrame == worldFrame) {
         int winW = mc.getWindow().getWidth();
         int winH = mc.getWindow().getHeight();
         if (winW > 0 && winH > 0 && winW == pendingWidth && winH == pendingHeight) {
            List<EnemyBars.Draw> draws = pendingDraws;
            EnemyBars.AimMark mark = pendingAim;
            if ((!draws.isEmpty() || mark != null) && !hiddenByHudOrMode(mc)) {
               if (CloverSafeBars.beginRealPixels(gui, mc.getWindow())) {
                  try {
                     boolean forceSolid = CloverPipelineHealth.preferSolidBars();

                     for (EnemyBars.Draw d : draws) {
                        EnemyBarRules.View v = d.view;
                        int t = d.at.t();
                        int x = d.at.x() - d.size.ax() * t + v.shake() * t;
                        int y = d.at.y() - d.enemy.lift - d.size.ay() * t;
                        if (d.marksOnly) {
                           if (!forceSolid && d.enemy.slot != null) {
                              CloverSafeBars.blit(
                                 gui,
                                 d.enemy.slot.texture.id(),
                                 d.at.x() - d.enemy.slot.w * t / 2,
                                 y + d.size.h() * t,
                                 d.enemy.slot.w * t,
                                 d.enemy.slot.h * t,
                                 16777215,
                                 v.cover(),
                                 false
                              );
                           }
                        } else {
                           double plateAlpha = v.cover() * (v.dead() >= 0.0 ? 1.0 - Math.max(0.0, (v.dead() - 0.35) / 0.65) : 1.0);
                           boolean drewTextured = false;
                           if (!forceSolid && d.enemy.slot != null && d.enemy.slot.texture.id() != null) {
                              EnemyBarPaint.Tone tone = EnemyBarPaint.glowTone(d.spec, v);
                              double fade = v.cover() * (v.dead() >= 0.0 ? Math.max(0.0, 1.0 - v.dead() * 3.0) : 1.0);
                              int baseW = 12 + d.size.pw() + d.size.len() + 5;
                              int pad = 7 * t;
                              int gw = (baseW + 14) * t;
                              int gh = (d.size.h() + 14) * t;
                              Identifier glow = glowId(d.spec, d.size);
                              if (glow != null) {
                                 CloverSafeBars.blit(gui, glow, x - pad, y - pad, gw, gh, tone.colour(), tone.strength() * fade, true);
                              }

                              drewTextured = CloverSafeBars.blit(
                                 gui, d.enemy.slot.texture.id(), x, y, d.enemy.slot.w * t, d.enemy.slot.h * t, 16777215, plateAlpha, false
                              );
                           }

                           if (!drewTextured) {
                              CloverSafeBars.drawEnemyFallback(
                                 gui,
                                 mc.font,
                                 x,
                                 y,
                                 t,
                                 d.size.pw(),
                                 d.size.len(),
                                 d.spec.level(),
                                 d.spec.name(),
                                 d.spec.showName() && v.dead() < 0.0,
                                 d.spec.tier() != EnemyBarRules.Tier.STANDARD,
                                 v.fill(),
                                 v.chip(),
                                 v.heal() == null ? 0.0 : v.heal()[0],
                                 v.heal() != null,
                                 v.flash(),
                                 d.spec.stunned(),
                                 d.spec.armoured(),
                                 d.spec.phaseAt(),
                                 d.spec.spar(),
                                 d.spec.poise(),
                                 plateAlpha,
                                 d.now
                              );
                           }

                           SHOWN.add(
                              new EnemyBars.Shown(
                                 d.enemy.id,
                                 d.spec.name(),
                                 d.spec.level(),
                                 d.spec.tier().ordinal(),
                                 v.cover(),
                                 d.enemy.bar.health,
                                 t,
                                 d.spec.stunned(),
                                 d.spec.armoured(),
                                 d.spec.spar() > 0.0,
                                 d.spec.phaseAt(),
                                 v.dead() >= 0.0,
                                 d.at.x(),
                                 d.at.y() - d.enemy.lift
                              )
                           );
                        }
                     }

                     if (mark != null) {
                        boolean drewMark = !forceSolid
                           && CloverSafeBars.blit(gui, AIM_TEXTURE, mark.x, mark.y, 13 * mark.texel, 9 * mark.texel, 16777215, 1.0, false);
                        if (!drewMark) {
                           drawAimFallback(gui, mark);
                        }

                        shownTarget = mark.entity;
                        shownAim = mark;
                     }
                  } finally {
                     CloverSafeBars.endRealPixels(gui);
                  }
               }
            }
         }
      }
   }

   private static void drawAimFallback(GuiGraphicsExtractor gui, EnemyBars.AimMark mark) {
      int t = Math.max(1, mark.texel);
      int cx = mark.x + 13 * t / 2;
      int cy = mark.y + 9 * t / 2;
      gui.fill(cx - 4 * t, cy - 2 * t, cx + 4 * t, cy, -991584);
      gui.fill(cx - 2 * t, cy, cx + 2 * t, cy + 2 * t, -991584);
      gui.fill(cx - t, cy + 2 * t, cx + t, cy + 3 * t, -2852);
   }

   private static void free(EnemyBars.Enemy e) {
      if (e.slot != null) {
         e.slot.owner = null;
         e.slot = null;
      }
   }

   private static void drop(@Nullable EnemyBars.Enemy e) {
      if (e != null) {
         free(e);
         ENEMIES.remove(e.id);
      }
   }

   private static void clear() {
      BossBars.clear();
      ENEMIES.values().forEach(EnemyBars::free);
      ENEMIES.clear();
      SHOWN.clear();
      pendingDraws = List.of();
      pendingAim = null;
      pendingWidth = 0;
      pendingHeight = 0;
      pendingFrame = -1L;
      focused = -1;
      pendingHitFocus = -1;
      pendingHitFocusUntil = Long.MIN_VALUE;
      shownTarget = -1;
      aimTexel = 0;
      shownAim = null;
      last = 0.0;
      SLOTS.forEach(s -> {
         s.owner = null;
         s.painted = null;
         s.texture.retire();
      });
      GLOWS.values().forEach(CloverUiTexture::dispose);
      GLOWS.clear();
   }

   private record AimMark(int entity, int x, int y, int texel) {
   }

   private record Draw(
      EnemyBars.Enemy enemy, EnemyBarPaint.Spec spec, EnemyBarRules.View view, EnemyBarPaint.Size size, EnemyBarRules.Placed at, double now, boolean marksOnly
   ) {
   }

   private static final class Enemy {
      final int id;
      EnemyBarPayload state;
      String name;
      final EnemyBarRules.Bar bar = new EnemyBarRules.Bar(1.0);
      float health = -1.0F;
      float max = -1.0F;
      Vec3 feet = Vec3.ZERO;
      Vec3 anchor = Vec3.ZERO;
      Vec3 eye = Vec3.ZERO;
      CombatStatusMarks.Row marks = CombatStatusMarks.EMPTY;
      boolean occluded;
      boolean hidden;
      boolean concealed;
      long rayAt = -4611686018427387904L;
      int lift;
      int texel;
      double dist;
      @Nullable
      EnemyBars.Slot slot;

      Enemy(EnemyBarPayload state) {
         this.id = state.entity();
         this.state = state;
         this.name = EnemyBars.name(state.kit());
      }

      boolean seen() {
         return this.max > 0.0F;
      }
   }

   private record Key(
      EnemyBarPaint.Spec spec,
      int fill,
      int chip,
      int healFrom,
      double heal,
      double flash,
      double dead,
      boolean front,
      int march,
      CombatStatusMarks.Row marks,
      boolean marksOnly
   ) {
   }

   public record Shown(
      int entity,
      String name,
      int level,
      int tier,
      double cover,
      double health,
      int texel,
      boolean stunned,
      boolean armoured,
      boolean spar,
      double phaseAt,
      boolean dying,
      int x,
      int y
   ) {
   }

   private static final class Slot {
      final CloverUiTexture texture;
      @Nullable
      EnemyBars.Enemy owner;
      @Nullable
      EnemyBars.Key painted;
      int w;
      int h;

      Slot(int i) {
         this.texture = new CloverUiTexture("enemy_bar_" + i);
      }
   }
}
