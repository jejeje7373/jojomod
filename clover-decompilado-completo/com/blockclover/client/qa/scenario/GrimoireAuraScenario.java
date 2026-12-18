package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookAuraRules;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverItems;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

public final class GrimoireAuraScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private CameraType originalCamera;
   private int originalFov;
   private GameType originalMode;
   private ResourceKey<Level> originalDimension;
   private Vec3 originalPos;
   private float originalYaw;
   private float originalPitch;
   private ItemStack originalHand;
   private ArmorStand sideCamera;
   private GrimoireAuraScenario.Samples samples;

   @Override
   public String description() {
      return "Casting-book aura in daylight: real spells in F5 and side view; six turning leaves and both covers";
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      NeoForge.EVENT_BUS.addListener(this::onSubmit);
      NeoForge.EVENT_BUS.addListener(this::onFrame);
      script.action("setup", GAME, 1.0F, (mc, s) -> {
         this.originalCamera = mc.options.getCameraType();
         this.originalFov = (Integer)mc.options.fov().get();
         HageQa.onServer(mc, player -> {
            this.originalDimension = player.level().dimension();
            this.originalPos = player.position();
            this.originalYaw = player.getYRot();
            this.originalPitch = player.getXRot();
            this.originalMode = player.gameMode();
            this.originalHand = player.getMainHandItem().copy();
            ServerLevel flat = player.level().getServer().overworld();
            player.setGameMode(GameType.CREATIVE);
            flat.getChunk(0, 0);
            return player.teleportTo(flat, 8.5, flat.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 8, 8), 8.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      script.command("daylight", GAME, 0.0F, "time set noon");
      script.command("clear_weather", GAME, 0.0F, "weather clear");
      script.waitFor(
         "flat_ready",
         GAME,
         0.5F,
         20.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD && Math.abs(mc.player.getX() - 8.5) < 0.5 && Math.abs(mc.player.getZ() - 8.5) < 0.5
      );

      for (DeferredItem<CloverGrimoireItem> entry : CloverItems.GRIMOIRES) {
         CloverGrimoireItem item = (CloverGrimoireItem)entry.get();
         GrimoireAuraScenario.Light light = GrimoireAuraScenario.Light.of(item.book());
         if (light != null) {
            for (GrimoireAuraScenario.View view : GrimoireAuraScenario.View.values()) {
               this.cast(script, item, light, view);
            }
         }
      }

      script.action(
         "restore",
         GAME,
         0.0F,
         (mc, s) -> {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(this.originalCamera);
            mc.options.fov().set(this.originalFov);
            HageQa.onServer(
               mc,
               player -> {
                  player.setItemInHand(InteractionHand.MAIN_HAND, this.originalHand);
                  player.setGameMode(this.originalMode);
                  return player.teleportTo(
                     player.level().getServer().getLevel(this.originalDimension),
                     this.originalPos.x,
                     this.originalPos.y,
                     this.originalPos.z,
                     Set.of(),
                     this.originalYaw,
                     this.originalPitch,
                     true
                  );
               }
            );
         }
      );
      script.done(GAME, 0.5F);
   }

   private void cast(ClientAudit.Script script, CloverGrimoireItem item, GrimoireAuraScenario.Light light, GrimoireAuraScenario.View view) {
      CloverGrimoires.Move move = light.move();
      String name = item.book().id() + "_" + view.name().toLowerCase(Locale.ROOT);
      script.action(name + "_setup", GAME, 0.0F, (mc, s) -> {
         this.camera(mc, view);
         HageQa.onServer(mc, player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            return null;
         });
      });
      HageQa.drawBook(script, name, item.book().id());
      script.waitFor(
         name + "_idle",
         GAME,
         0.3F,
         5.0F,
         mc -> mc.player.getMainHandItem().is(item)
            && CloverBookFloatRenderer.drawn(mc.player.getId())
            && CloverBookAura.lastDrawn(mc.player.getId()) == null
            && BattleMode.bar() != null
            && BattleMode.bar().look() == MoveBarPaint.look(item.book().id())
      );
      script.action(name + "_cast", GAME, 0.0F, (mc, s) -> {
         this.samples = new GrimoireAuraScenario.Samples(light, item);
         HageQa.castPage(mc, move.id());
      });
      script.waitFor(
         name + "_charge_frame",
         GAME,
         0.0F,
         5.0F,
         mc -> {
            CloverBookAuraPose draw = CloverBookAura.lastDrawn(mc.player.getId());
            if (draw != null
               && !(draw.tick() < move.glowTick() + 2)
               && !(draw.tick() >= move.impactTick())
               && !(draw.strength() <= 0.45)
               && inFrame(mc, view, draw)) {
               script.log(String.format(Locale.ROOT, "%s charge tick %.2f strength %.3f", name, draw.tick(), draw.strength()));
               return true;
            } else {
               return false;
            }
         }
      );
      script.capture(name + "_charge", GAME, 0.0F);
      script.waitFor(name + "_lingering_spell", GAME, 0.0F, 10.0F, mc -> this.samples.firstClear != null);
      script.waitFor(
         name + "_over",
         GAME,
         0.0F,
         20.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
            && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())
            && (!CloverMimosaKit.isPage(move.id()) || CloverMimosaKit.cooldownLeft(mc.player, move.id(), 0.0F) <= 0.0F)
            && (!CloverLuckKit.isPage(move.id()) || CloverLuckKit.cooldownLeft(mc.player, move.id(), 0.0F) <= 0.0F)
      );
      script.action(
         name + "_aura_ended_on_beat",
         GAME,
         0.0F,
         (mc, s) -> HageQa.result(
            s,
            name + "_aura_ended_on_beat",
            this.samples.firstClear != null && this.samples.firstFault == null,
            "layer end "
               + this.samples.layer.end()
               + ", observed "
               + this.samples.lingerFrames
               + " linger frames, first clear "
               + this.samples.firstClear
               + ", first unexpected "
               + this.samples.firstFault
         )
      );
      script.action(
         name + "_geometry",
         GAME,
         0.15F,
         (mc, s) -> {
            int moving = this.samples.movingLeaves();
            HageQa.result(
               s,
               name + "_posed_aura",
               this.samples.frames > 1 && this.samples.valid && moving >= 5 && this.samples.fan > 25.0,
               String.format(
                  Locale.ROOT,
                  "%d submitted frames, pose checks %b, %d leaves turned, widest fan %.2f degrees",
                  this.samples.frames,
                  this.samples.valid,
                  moving,
                  this.samples.fan
               )
            );
            HageQa.result(
               s,
               name + "_extinguished",
               CloverBookFloatRenderer.drawn(mc.player.getId()) && CloverBookAura.lastDrawn(mc.player.getId()) == null,
               "book still held after cast"
            );
            this.samples = null;
         }
      );
   }

   private void camera(Minecraft mc, GrimoireAuraScenario.View view) {
      mc.setCameraEntity(mc.player);
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      mc.options.fov().set(view == GrimoireAuraScenario.View.THIRD ? 56 : 38);
      if (view == GrimoireAuraScenario.View.SIDE) {
         if (this.sideCamera == null) {
            this.sideCamera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         }

         Vec3 focus = mc.player.position().add(0.15, 1.0, 0.2);
         Vec3 towards = new Vec3(-3.9, -0.42, -0.8);
         float yaw = (float)Math.toDegrees(Math.atan2(-towards.x, towards.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(towards.y, towards.horizontalDistance())));
         this.sideCamera.snapTo(focus.x, focus.y - this.sideCamera.getEyeHeight(), focus.z, yaw, pitch);
         this.sideCamera.setYHeadRot(yaw);
         mc.setCameraEntity(this.sideCamera);
      }
   }

   private static boolean inFrame(Minecraft mc, GrimoireAuraScenario.View view, CloverBookAuraPose draw) {
      Camera camera = mc.gameRenderer.mainCamera();
      if (!draw.firstPerson() && camera.isDetached()) {
         Matrix4f clip = camera.getViewRotationProjectionMatrix(new Matrix4f());
         if (draw.surfaces().size() < 2) {
            return false;
         } else {
            for (int i = 0; i < 2; i++) {
               for (Vector3f point : draw.surfaces().get(i)) {
                  if (!inside(clip, point)) {
                     return false;
                  }
               }
            }

            Vec3 feet = mc.player.position().subtract(camera.position());
            return inside(clip, feet.toVector3f()) && inside(clip, feet.add(0.0, mc.player.getBbHeight(), 0.0).toVector3f());
         }
      } else {
         return false;
      }
   }

   private static boolean inside(Matrix4f clip, Vector3f relative) {
      Vector4f p = clip.transform(new Vector4f(relative, 1.0F));
      return p.w > 0.0F && Math.abs(p.x) < 0.98 * p.w && Math.abs(p.y) < 0.98 * p.w;
   }

   private void onSubmit(SubmitCustomGeometryEvent event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.samples != null && mc.player != null && mc.level != null) {
         long now = mc.level.getGameTime();
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
         String id = this.samples.layer.move().id();
         double partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         if (cast != null && id.equals(cast.moveId())) {
            this.samples.start = cast.startTick();
            this.samples.frameTick = now - cast.startTick() + partial;
         } else if (this.samples.start != Long.MIN_VALUE && ClientMarsEffects.known(id)) {
            ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), this.samples.start, id);
            this.samples.frameTick = run != null && !run.finished(now + partial) ? now - this.samples.start + partial : Double.NaN;
         } else if (this.samples.start != Long.MIN_VALUE && ClientLuckEffects.known(id)) {
            ClientLuckEffects.Run run = ClientLuckEffects.run(mc.player.getId(), this.samples.start, id);
            this.samples.frameTick = run != null && !run.finished(now + partial) ? now - this.samples.start + partial : Double.NaN;
         } else {
            this.samples.frameTick = Double.NaN;
         }
      }
   }

   private void onFrame(Post event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (this.samples != null && player != null && !Double.isNaN(this.samples.frameTick)) {
         double tick = this.samples.frameTick;
         this.samples.frameTick = Double.NaN;
         CloverBookAuraPose draw = CloverBookAura.lastDrawn(player.getId());
         if (tick >= this.samples.layer.end()) {
            this.samples.observeEnd(tick, player.getMainHandItem().is(this.samples.item), CloverBookFloatRenderer.drawn(player.getId()), draw);
         }

         if (draw != null) {
            this.samples.add(draw, player.getId());
         }
      }
   }

   private record EndFrame(double tick, boolean held, boolean bookDrawn, Float auraTick) {
   }

   private record Light(CloverGrimoires.Move move, String element, double start, double end, DoubleUnaryOperator strength) {
      static GrimoireAuraScenario.Light of(CloverGrimoires.Book book) {
         for (CloverGrimoires.Move move : book.moves()) {
            if (CloverSwordAbility.of(move.id()) == null
               && !CloverCastTable.bookless(move.id())
               && (!CloverLuckKit.isPage(move.id()) || move.id().equals("luck_thunderclap_crumbling_orb"))) {
               CloverMoveDef def;
               try {
                  def = CloverMoveDef.load(move.id());
               } catch (IOException var6) {
                  throw new UncheckedIOException(var6);
               }

               CloverMoveDef.Layer layer = def.layers().stream().filter(l -> l.kind().equals("bookAura")).findFirst().orElse(null);
               if (layer != null) {
                  return new GrimoireAuraScenario.Light(
                     move, layer.element(), layer.start(), layer.end(), tick -> CloverMoveCore.sampleNum(layer.strength(), tick, 1.0)
                  );
               } else {
                  String edition = CloverBookAuraRules.edition(book.id());
                  return edition == null
                     ? null
                     : new GrimoireAuraScenario.Light(
                        move, edition, def.beat("open"), def.beat("end"), tick -> CloverBookAuraRules.editionStrength(def::beat, tick)
                     );
               }
            }
         }

         return null;
      }
   }

   private static final class Samples {
      private final GrimoireAuraScenario.Light layer;
      private final CloverGrimoireItem item;
      private final double[] least = new double[6];
      private final double[] greatest = new double[6];
      private boolean valid = true;
      private int frames;
      private double fan;
      private double frameTick = Double.NaN;
      private long start = Long.MIN_VALUE;
      private int lingerFrames;
      private GrimoireAuraScenario.EndFrame firstClear;
      private GrimoireAuraScenario.EndFrame firstFault;

      Samples(GrimoireAuraScenario.Light layer, CloverGrimoireItem item) {
         this.layer = layer;
         this.item = item;
         Arrays.fill(this.least, 180.0);
      }

      void observeEnd(double tick, boolean held, boolean bookDrawn, CloverBookAuraPose aura) {
         this.lingerFrames++;
         if (held && bookDrawn && aura == null) {
            if (this.firstClear == null) {
               this.firstClear = new GrimoireAuraScenario.EndFrame(tick, true, true, null);
            }
         } else if (this.firstFault == null) {
            this.firstFault = new GrimoireAuraScenario.EndFrame(tick, held, bookDrawn, aura == null ? null : aura.tick());
         }
      }

      void add(CloverBookAuraPose draw, int entityId) {
         this.frames++;
         double strength = this.layer.strength().applyAsDouble(draw.tick());
         this.valid = this.valid
            & (
               draw.entityId() == entityId
                  && this.layer.element().equals(draw.element())
                  && !draw.firstPerson()
                  && draw.tick() >= this.layer.start()
                  && draw.tick() < this.layer.end()
                  && draw.strength() > 0.0F
                  && Math.abs(strength - draw.strength()) < 0.002
            );
         List<List<Vector3f>> surfaces = draw.surfaces();
         int visibleLeaves = draw.exposedLeaves();
         if (visibleLeaves >>> this.least.length == 0
            && surfaces.size() == 2 + Integer.bitCount(visibleLeaves)
            && !surfaces.stream().anyMatch(qx -> qx.size() != 4)) {
            List<Vector3f> back = surfaces.getFirst();
            Vector3f width = new Vector3f((Vector3fc)back.get(1)).sub((Vector3fc)back.get(0));
            float boardWidth = width.length();
            double minAngle = 180.0;
            double maxAngle = 0.0;

            for (int i = 0; i < surfaces.size(); i++) {
               List<Vector3f> q = surfaces.get(i);
               Vector3f across = new Vector3f((Vector3fc)q.get(1)).sub((Vector3fc)q.get(0));
               this.valid = this.valid
                  & (
                     q.stream().allMatch(Vector3f::isFinite)
                        && boardWidth > 0.1F
                        && boardWidth < 1.0F
                        && Math.abs(across.length() / boardWidth - 1.0F) < 0.25
                        && q.get(0).distance((Vector3fc)q.get(3)) > boardWidth
                        && Math.abs(q.get(2).distance((Vector3fc)q.get(3)) - across.length()) < 0.01
                        && q.get(0).distance((Vector3fc)back.get(0)) < boardWidth * 0.45
                        && q.get(3).distance((Vector3fc)back.get(3)) < boardWidth * 0.45
                  );
               if (i >= 2) {
                  double angle = Math.toDegrees(width.angle(across));
                  int leaf = Integer.numberOfTrailingZeros(visibleLeaves);
                  visibleLeaves &= visibleLeaves - 1;
                  this.least[leaf] = Math.min(this.least[leaf], angle);
                  this.greatest[leaf] = Math.max(this.greatest[leaf], angle);
                  minAngle = Math.min(minAngle, angle);
                  maxAngle = Math.max(maxAngle, angle);
               }
            }

            this.fan = Math.max(this.fan, maxAngle - minAngle);
         } else {
            this.valid = false;
         }
      }

      int movingLeaves() {
         int count = 0;

         for (int i = 0; i < this.least.length; i++) {
            if (this.greatest[i] - this.least[i] > 3.0) {
               count++;
            }
         }

         return count;
      }
   }

   private static enum View {
      THIRD,
      SIDE;
   }
}
