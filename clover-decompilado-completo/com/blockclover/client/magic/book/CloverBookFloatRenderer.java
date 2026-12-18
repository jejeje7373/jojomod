package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.ClientCasterRide;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.ClientSekkeSeat;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.BookBearer;
import com.blockclover.magic.CloverBookFollow;
import com.blockclover.magic.CloverBookMotion;
import com.blockclover.magic.CloverBookPlacement;
import com.blockclover.magic.CloverBookSpring;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeClock;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.UnlockMomentMotion;
import com.blockclover.network.CastStartPayload;
import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager.ControllerRegistrar;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoObjectRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.util.GeckoLibUtil;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class CloverBookFloatRenderer {
   private static final RawAnimation FLOAT_IDLE = RawAnimation.begin().thenLoop("float_idle");
   private static final RawAnimation OPEN = RawAnimation.begin().thenPlayAndHold("open");
   private static final RawAnimation FLIP = RawAnimation.begin().thenLoop("flip");
   private static final RawAnimation CAST = RawAnimation.begin().thenPlayAndHold("cast");
   private static final RawAnimation CLOSE = RawAnimation.begin().thenPlayAndHold("close");
   private static final String[] OPEN_SCALED = new String[]{"cover_front", "spine"};
   private static final double FULL_OPEN = 180.0;
   private static final int BLEND_TICKS = 2;
   private static double bobAmp = Double.NaN;
   private static double bobPeriod;
   private static double openScale;
   private static final Map<String, CloverBookFloatRenderer.BookRenderer> RENDERERS = new HashMap<>();
   private static final Map<Integer, CloverBookFloatRenderer.Holder> HOLDERS = new HashMap<>();
   private static final Map<Integer, CloverBookFloatRenderer.Holder> CUTSCENE_HOLDERS = new HashMap<>();
   @Nullable
   private static CloverBookFloatRenderer.Holder portraitBook;
   @Nullable
   private static ClientLevel previousLevel;
   @Nullable
   private static Consumer<CloverBookFloatRenderer.MotionSample> motionObserver;
   @Nullable
   private static BiConsumer<Integer, Matrix4f> headObserver;
   private static long frame;
   private static final long ERROR_REST_NANOS = 5000000000L;
   private static boolean failed;
   private static long failedAt;
   @Nullable
   private static CloverBookFloatRenderer.UnlockSample unlockSample;
   private static long unlockFrame = -1L;
   private static final String[] MOVING_BONES = new String[]{
      "grimoire", "page_flip_1", "page_flip_2", "page_flip_3", "page_flip_4", "page_flip_5", "page_flip_6"
   };

   private CloverBookFloatRenderer() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(CloverBookFloatRenderer::onSubmit);
      NeoForge.EVENT_BUS.addListener(CloverBookFloatRenderer::onLoggingOut);
   }

   public static boolean drawn(int entityId) {
      CloverBookFloatRenderer.Holder h = HOLDERS.get(entityId);
      return h != null && h.drawFrame == frame && h.drawnWeight > 0.0;
   }

   @Nullable
   public static CloverMoveCore.Frame openBookFrame(int entityId) {
      CloverBookFloatRenderer.Holder h = HOLDERS.get(entityId);
      if (h != null && h.drawFrame == frame && !(h.drawnWeight <= 0.0) && h.lastBookPos != null) {
         Vector3f right = h.lastBookRot.transform(new Vector3f(1.0F, 0.0F, 0.0F));
         Vector3f up = h.lastBookRot.transform(new Vector3f(0.0F, 1.0F, 0.0F));
         Vector3f forward = h.lastBookRot.transform(new Vector3f(0.0F, 0.0F, -1.0F));
         return new CloverMoveCore.Frame(
            new double[]{h.lastBookPos.x, h.lastBookPos.y, h.lastBookPos.z},
            new double[]{right.x, right.y, right.z},
            new double[]{up.x, up.y, up.z},
            new double[]{forward.x, forward.y, forward.z}
         );
      } else {
         return null;
      }
   }

   @Nullable
   public static CloverBookFloatRenderer.BookShift shift(int entityId) {
      CloverBookFloatRenderer.Holder holder = HOLDERS.get(entityId);
      return holder == null ? null : holder.shift;
   }

   public static void observeMotion(@Nullable Consumer<CloverBookFloatRenderer.MotionSample> observer) {
      motionObserver = observer;
   }

   @Nullable
   public static NpcBooks.CoverFrame auditHipFrame(int id) {
      CloverBookFloatRenderer.Holder h = HOLDERS.get(id);
      if (NpcBooks.auditing() && h != null && h.drawFrame == frame && h.drawnWeight == 0.0 && h.lastBookPos != null) {
         NpcBookBatch.Mesh mesh = NpcBookBatch.DATA.meshes().get(h.book);
         if (mesh == null) {
            return null;
         } else {
            Vec3 at = h.lastBookPos;
            return NpcBooks.coverFrame(mesh, h.closedScale, h.lastBookRot, at.x, at.y, at.z, 0.0, "");
         }
      } else {
         return null;
      }
   }

   public static String auditHipStatus(int id) {
      CloverBookFloatRenderer.Holder h = HOLDERS.get(id);
      return h == null
         ? "no holder"
         : h.book + " frame=" + frame + " draw=" + h.drawFrame + " belt=" + h.beltFrame + " deployment=" + h.drawnWeight + " position=" + h.lastBookPos;
   }

   public static void observeHead(@Nullable BiConsumer<Integer, Matrix4f> observer) {
      headObserver = observer;
   }

   public static void observePageMesh(@Nullable BiConsumer<Integer, CloverBookInk.Mesh> observer) {
      CloverBookAuraLayer.observePageMesh(observer);
   }

   static String clipAt(@Nullable CloverGrimoires.Move move, double tick) {
      if (move == null || tick < move.flipTick() || tick >= move.endTick()) {
         return "open";
      } else if (tick < move.glowTick()) {
         return "flip";
      } else {
         return tick < move.dissipateTick() ? "cast" : "close";
      }
   }

   private static RawAnimation raw(String clip) {
      return switch (clip) {
         case "flip" -> FLIP;
         case "cast" -> CAST;
         case "close" -> CLOSE;
         default -> OPEN;
      };
   }

   public static void belt(
      AvatarRenderState state, PoseStack feet, ComboOneMotion.Pose pose, SubmitNodeCollector collector, int light, CameraRenderState camera
   ) {
      Minecraft mc = Minecraft.getInstance();
      if (!resting() && mc.level != null && mc.level.getEntity(state.id) instanceof AbstractClientPlayer player && player.isAlive() && !player.isInvisible()) {
         CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
         if (book != null) {
            boolean preview = CharacterRenderer.portrait(state);
            if (!preview || !BattleMode.bookDrawn(player)) {
               if (!preview) {
                  changeLevel(mc.level);
               }

               CloverBookFloatRenderer.Holder h = preview ? null : holder(book.id(), state.id);
               boolean drawn = BattleMode.bookDrawn(player);
               if (h != null && (drawn || h.weight > 0.0 || headObserver != null)) {
                  pose.boneMatrix("bipedHead", 24.0F, h.head).scaleLocal(0.0625F);
                  feet.last().pose().mul(h.head, h.head);
                  h.headCamera = camera.pos;
                  h.headFrame = frame + 1L;
                  if (headObserver != null) {
                     headObserver.accept(state.id, new Matrix4f(h.head));
                  }
               }

               if (preview || h.weight != 1.0 || !drawn) {
                  CloverBookCarry placement = CloverBookCarry.of(player);
                  Matrix4f anchor = placement.anchor(feet.last().pose(), pose);
                  if (!preview) {
                     h.waist = camera.pos.add(anchor.m30(), anchor.m31(), anchor.m32());
                     Matrix4f closed = placement.place(anchor);
                     h.closed = camera.pos.add(closed.m30(), closed.m31(), closed.m32());
                     closed.getUnnormalizedRotation(h.closedRotation).normalize();
                     h.closedScale = closed.getScale(new Vector3f()).x;
                     h.beltFrame = frame + 1L;
                  } else {
                     if (portraitBook == null || !portraitBook.book.equals(book.id()) || portraitBook.animatable.entityId != state.id) {
                        portraitBook = new CloverBookFloatRenderer.Holder(book.id(), state.id);
                     }

                     PoseStack stack = new PoseStack();
                     stack.mulPose(placement.place(anchor));
                     renderBook(portraitBook, stack, collector, camera, light, state.partialTick, 0.0F, 0.0F);
                  }
               }
            }
         }
      }
   }

   private static CloverBookFloatRenderer.Holder holder(String id, int entityId) {
      CloverBookFloatRenderer.Holder h = HOLDERS.get(entityId);
      if (h == null || !h.book.equals(id)) {
         h = new CloverBookFloatRenderer.Holder(id, entityId);
         HOLDERS.put(entityId, h);
      }

      return h;
   }

   private static boolean resting() {
      return failed && System.nanoTime() - failedAt < 5000000000L;
   }

   private static void onSubmit(SubmitCustomGeometryEvent event) {
      if (!resting()) {
         try {
            submit(event);
         } catch (RuntimeException var2) {
            if (!failed) {
               BlockClover.LOGGER.error("Floating book: drawing failed; trying again every 5 seconds", var2);
            }

            failed = true;
            failedAt = System.nanoTime();
            HOLDERS.clear();
            NpcBooks.clear();
         }
      }
   }

   private static void submit(SubmitCustomGeometryEvent event) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      changeLevel(level);
      if (level != null) {
         frame++;
         Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
         Camera camera = mc.gameRenderer.mainCamera();

         for (AbstractClientPlayer player : level.players()) {
            if (!player.isInvisible()
               && !player.isSpectator()
               && player.isAlive()
               && (player != mc.player || !ClientCeremony.active() && !ClientRevchiCutscene.active())) {
               CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(player);
               if (equipped != null) {
                  float partial = partial(mc, level, player);
                  boolean sword = CloverUnrealSword.held(player);
                  boolean striking = sword && ClientComboOne.phase(player, (double)level.getGameTime() + partial) != null;
                  ClientSwordLocomotion.Frame pose = sword && !striking ? ClientSwordLocomotion.attachmentFrame(player, partial) : null;
                  if (striking) {
                     submit(player, equipped, 1.0, event, level, camera, cam, ClientComboOne.bodyYaw(player.getId(), partial));
                  } else if (pose != null) {
                     submit(player, equipped, 1.0, event, level, camera, cam, pose.bodyYaw());
                  } else {
                     submit(player, equipped, 1.0, event, level, camera, cam);
                  }
               }
            }
         }

         NpcBooks.submit(level, event);
         if (!ClientModes.isEmpty()) {
            for (ClientModes.Mode mode : List.copyOf(ClientModes.all().values())) {
               if (level.getEntity(mode.state().entityId()) instanceof LivingEntity holder && !(holder instanceof Player) && !NpcBooks.handles(holder)) {
                  CloverGrimoires.Book book = CloverGrimoires.bookOf(mode.state().moveId());
                  CloverBookPlacement place = CloverBookPlacement.of(mode.def());
                  if (book != null
                     && (place != null || "mimosa".equals(book.id()))
                     && !holder.isInvisible()
                     && holder.isAlive()
                     && !(holder instanceof BookBearer bearer && !bearer.bearsGrimoire(book.id()))) {
                     double tick = mode.poseTick((double)level.getGameTime() + partial(mc, level, holder));
                     double weight = place != null
                        ? place.weight(tick)
                        : CloverBookFloatRenderer.Hip.ramp(tick, mode.def().beat("summon"), mode.def().beat("open"))
                           * (1.0 - CloverBookFloatRenderer.Hip.ramp(tick, mode.def().beat("dissipate"), mode.def().beat("end")));
                     if (weight > 0.0) {
                        submit(holder, book, weight, event, level, camera, cam);
                     }
                  }
               }
            }
         }

         ClientCasts.forEachNpc(
            level,
            (caster, cast) -> {
               if (!NpcBooks.handles(caster)) {
                  CloverGrimoires.Book bookx = CloverGrimoires.bookOf(cast.moveId());
                  CloverMoveDef def = CloverMoveVfxRenderer.def(cast.moveId());
                  if (bookx != null
                     && def != null
                     && !CloverCastTable.bookless(cast.moveId())
                     && !ClientModes.has(caster.getId())
                     && !caster.isInvisible()
                     && caster.isAlive()
                     && !(caster instanceof BookBearer bearerx && !bearerx.bearsGrimoire(bookx.id()))) {
                     double tickx = (double)level.getGameTime() + partial(mc, level, caster) - cast.startTick();
                     if ("sekke_shooting_star".equals(cast.moveId()) || ClientMarsEffects.known(cast.moveId())) {
                        tickx = ClientCasts.poseTick(cast, tickx);
                     }

                     double weightx = CloverBookFloatRenderer.Hip.ramp(tickx, def.beat("summon"), def.beat("open"))
                        * (1.0 - CloverBookFloatRenderer.Hip.ramp(tickx, def.beat("dissipate"), def.beat("end")));
                     if (weightx > 0.0) {
                        submit(caster, bookx, weightx, event, level, camera, cam);
                     }
                  }
               }
            }
         );
         HOLDERS.values().removeIf(h -> h.frame != frame);
      }
   }

   private static float partial(Minecraft mc, ClientLevel level, LivingEntity holder) {
      return level.tickRateManager().isEntityFrozen(holder) ? 1.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
   }

   private static void submit(
      LivingEntity player, CloverGrimoires.Book book, double appear, SubmitCustomGeometryEvent event, ClientLevel level, Camera camera, Vec3 cam
   ) {
      submit(player, book, appear, event, level, camera, cam, Float.NaN);
   }

   private static void submit(
      LivingEntity player,
      CloverGrimoires.Book book,
      double appear,
      SubmitCustomGeometryEvent event,
      ClientLevel level,
      Camera camera,
      Vec3 cam,
      float swordYaw
   ) {
      if (!ClientLotusEffects.cloaked(player)) {
         UnlockMoment.View unlock = player == Minecraft.getInstance().player ? UnlockMoment.view(book.id()) : null;
         if (unlock != null || player != camera.entity() || !CloverTaskCamera.hidesLocalPlayer(player)) {
            PoseStack poseStack = event.getPoseStack();
            CloverBookFloatRenderer.Holder holder = holder(book.id(), player.getId());
            holder.frame = frame;
            holder.animatable.npcPose = null;
            holder.animatable.stamped = null;
            holder.animatable.unlock = unlock;
            if (unlock != null) {
               unlock(holder, unlock, level, poseStack, event, cam, player, player == camera.entity() && !camera.isDetached());
            } else {
               boolean firstPerson = player == camera.entity() && !camera.isDetached();
               float partial = partial(Minecraft.getInstance(), level, player);
               double holderTicks = (double)player.tickCount + partial;
               double ticks = (double)level.getGameTime() + partial;
               Vec3 feet = player.getPosition(partial);
               if (!firstPerson && player instanceof AbstractClientPlayer avatar) {
                  feet = ClientDodgePose.renderFeet(avatar, partial, feet);
               }

               double drawn = player instanceof AbstractClientPlayer p ? holder.deployment(BattleMode.bookDrawn(p), holderTicks) : 1.0;
               if (drawn == 0.0) {
                  holder.animatable.aura = null;
                  holder.animatable.clip = OPEN;
                  holder.spring.reset();
                  holder.shift = null;
                  if (!firstPerson && holder.beltFrame == frame) {
                     CharacterOutline.closedBookBounds(holder.closed.x - cam.x, holder.closed.y - cam.y, holder.closed.z - cam.z, holder.closedScale);
                     holder.animatable.hip = true;

                     try {
                        placeBook(
                           holder,
                           level,
                           poseStack,
                           event,
                           cam,
                           holderTicks,
                           partial,
                           false,
                           feet,
                           holder.closed,
                           holder.closedRotation,
                           holder.closedScale,
                           0.0,
                           0.0,
                           0.0
                        );
                     } finally {
                        holder.animatable.hip = false;
                     }
                  }
               } else {
                  CloverBookFollow.Result follow = holder.follow
                     .update(holderTicks / 20.0, new double[]{feet.x, feet.y, feet.z}, CloverBookFollowState.labYaw(player.getViewYRot(partial)), firstPerson);
                  ClientModes.Mode mode = ClientModes.get(player.getId(), ticks);
                  boolean sword = Float.isFinite(swordYaw);
                  CloverMoveDef placement = sword
                     ? CloverMoveVfxRenderer.def(book.mode())
                     : (mode != null && mode.def().id().equals(book.mode()) ? mode.def() : null);
                  CloverBookFloatRenderer.Hip hip = placement == null ? null : holder.hip(placement);
                  double elapsed = mode != null ? mode.s(ticks) : (sword ? holderTicks : 0.0);
                  double modeTick = placement == null
                     ? 0.0
                     : (mode != null ? mode.poseTick(ticks) : CloverModeClock.held(placement.mode(), placement.mode().hold() + elapsed, Double.NaN));
                  CloverBookAuraLayer.Cast modeAura = placement == null
                     ? null
                     : CloverBookAuraLayer.sample(player.getId(), placement.id(), modeTick, elapsed, firstPerson);
                  if ("luck".equals(book.id())) {
                     List<ClientLuckEffects.Run> activeEq = ClientLuckEffects.activeEquipment(player.getId(), ticks);

                     for (ClientLuckEffects.Run eq : activeEq) {
                        CloverBookAuraLayer.Cast eqAura = CloverBookAuraLayer.sample(
                           player.getId(), eq.cast.move(), eq.visualTick(ticks), Math.max(0.0, ticks - eq.cast.start()), firstPerson
                        );
                        modeAura = CloverBookAuraLayer.overlay(modeAura, eqAura);
                     }

                     if (activeEq.isEmpty() && modeAura == null) {
                        CloverLuckStatus luckStatus = CloverLuckStatus.of(player);
                        if (luckStatus.boots() || luckStatus.gloves()) {
                           String moveId = luckStatus.boots() ? "luck_thunder_god_boots" : "luck_thunder_god_gloves";
                           double hold = luckStatus.boots() ? 34.0 : 32.0;
                           modeAura = CloverBookAuraLayer.sample(player.getId(), moveId, hold, holderTicks, firstPerson);
                        }
                     }
                  }

                  CastStartPayload cast = ClientCasts.active(player.getId(), level.getGameTime());
                  boolean page = cast != null && CloverSwordAbility.of(cast.moveId()) != null;
                  CloverGrimoires.Move move = cast != null
                        && !page
                        && !CloverCastTable.bookless(cast.moveId())
                        && (!(player instanceof Player) || book.page(cast.moveId()) != null)
                     ? CloverGrimoires.move(cast.moveId())
                     : null;
                  double castTick = cast == null ? 0.0 : ticks - cast.startTick();
                  if (cast != null
                     && ("sekke_shooting_star".equals(cast.moveId()) || ClientMarsEffects.known(cast.moveId()) || ClientLuckEffects.known(cast.moveId()))) {
                     castTick = ClientCasts.poseTick(cast, castTick);
                  }

                  CloverBookAuraLayer.Cast spellAura = move == null
                     ? null
                     : CloverBookAuraLayer.sample(player.getId(), move.id(), castTick, castTick, firstPerson);
                  CloverGrimoires.Move modeMove = hip != null ? hip.move() : (placement == null ? null : CloverGrimoires.move(placement.id()));
                  String clip = move != null && castTick < move.endTick() ? clipAt(move, castTick) : clipAt(modeMove, modeTick);
                  holder.animatable.clip = raw(clip);
                  holder.animatable.aura = CloverBookAuraLayer.overlay(modeAura, spellAura);
                  ClientCombos.Run swing = ClientCombos.current(player.getId(), ticks);
                  float pageYaw = !page
                     ? 0.0F
                     : cast.yaw() - (float)Math.toDegrees(CloverSwordAbility.of(cast.moveId()).bodyYaw(castTick, CloverSwordAbility.side(cast.seed())));
                  CloverBookFloatRenderer.Motion motion = CloverBookFloatRenderer.Motion.of(
                     !page && move == null ? null : CloverMoveVfxRenderer.def(cast.moveId()), castTick, hip == null ? null : placement, modeTick, page
                  );
                  float bodyYaw = sword
                     ? swordYaw
                     : (
                        swing != null
                           ? swing.start.yaw()
                           : (
                              page
                                 ? pageYaw
                                 : (
                                    firstPerson && hip != null && hip.place().hasFirstPerson()
                                       ? player.getViewYRot(partial)
                                       : Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)
                                 )
                           )
                     );
                  double lift = ClientMarsEffects.riderHeight(player, partial);
                  if (cast != null && move != null && "heath_heavenly_ice_fang".equals(move.id())) {
                     CloverCastRigCore rig = CloverPlayerAnimations.rig(cast);
                     CloverUnrealMove.Timeline take = rig == null ? null : rig.takes(1);
                     if (take != null) {
                        lift += take.lift(castTick);
                     }
                  }

                  double harpeBookPitch = ClientMarsEffects.harpeBookPitch(player, ticks, partial, firstPerson);
                  draw(
                     holder,
                     follow,
                     hip,
                     modeTick,
                     hip == null ? 0.0 : hip.place().weight(modeTick),
                     appear,
                     bodyYaw,
                     feet,
                     level,
                     poseStack,
                     event,
                     cam,
                     holderTicks,
                     partial,
                     firstPerson,
                     sword,
                     motion,
                     ClientSekkeSeat.eye(cast, castTick).add(0.0, lift, 0.0).add(ClientCasterRide.offset(player, partial)),
                     drawn,
                     harpeBookPitch,
                     player.getEyeHeight()
                  );
               }
            }
         }
      }
   }

   private static void draw(
      CloverBookFloatRenderer.Holder holder,
      CloverBookFollow.Result follow,
      @Nullable CloverBookFloatRenderer.Hip hip,
      double modeTick,
      double w,
      double appear,
      float bodyYaw,
      Vec3 feet,
      ClientLevel level,
      PoseStack poseStack,
      SubmitCustomGeometryEvent event,
      Vec3 cam,
      double holderTicks,
      float partial,
      boolean firstPerson,
      boolean drawnSword,
      @Nullable CloverBookFloatRenderer.Motion motion,
      Vec3 rideEye,
      double drawn,
      double harpeBookPitch,
      float eyeHeight
   ) {
      loadPlacement();
      if (!firstPerson && w < 1.0 && holder.headFrame == frame) {
         follow = CloverBookFollow.clearHead(follow, 1, holder.innerGap(follow));
      }

      double[] f = follow.pos();
      double[] rot = holder.follow.restRot();
      Vector3d pos = new Vector3d(f[0], f[1], f[2]);
      Quaternionf q = new Quaternionf()
         .rotationY((float)follow.yaw())
         .rotateZYX((float)Math.toRadians(rot[2]), (float)Math.toRadians(rot[1]), (float)Math.toRadians(rot[0]));
      double scale = appear;
      double open = openScale;
      Vector3d chase = new Vector3d();
      if (hip != null && w > 0.0) {
         double yaw = CloverBookFollowState.labYaw(bodyYaw);
         double c = Math.cos(yaw);
         double s = Math.sin(yaw);
         double[] at = hip.place().at(modeTick, firstPerson, drawnSword);
         double[] hr = hip.place().rot(firstPerson);
         Vector3d hp = new Vector3d(feet.x + at[0] * c + at[2] * s, feet.y + at[1], feet.z - at[0] * s + at[2] * c);
         Quaternionf hq = new Quaternionf()
            .rotationY((float)yaw)
            .rotateZYX((float)Math.toRadians(hr[2]), (float)Math.toRadians(hr[1]), (float)Math.toRadians(hr[0]));
         if (motion != null && firstPerson) {
            double[] third = hip.place().at(modeTick, false, drawnSword);
            double dx = third[0] - at[0];
            double dz = third[2] - at[2];
            chase.set(dx * c + dz * s, third[1] - at[1], -dx * s + dz * c).mul(w);
         }

         pos.lerp(hp, w);
         q.slerp(hq, (float)w);
         scale = appear + (hip.place().scale() - 1.0) * w * appear;
         open += (hip.place().open() / 180.0 - open) * w;
      }

      double bob = bobPeriod > 0.0 ? bobAmp * Math.sin((Math.PI * 2) * holderTicks / bobPeriod) : 0.0;
      if (motion == null) {
         holder.spring.reset();
         holder.shift = null;
      } else {
         bob *= 1.0 - w;
         double[] rigid = new double[]{pos.x, pos.y + bob, pos.z};
         CloverBookSpring.Pose m = holder.spring
            .update(
               motion.spec(),
               holderTicks,
               new double[]{rigid[0] + chase.x, rigid[1] + chase.y, rigid[2] + chase.z},
               CloverBookFollowState.labYaw(bodyYaw),
               motion.tick(),
               motion.floatClock(),
               motion.loop()
            )
            .share(firstPerson ? motion.spec().firstPerson() : 1.0);
         double[] t = m.tilt();
         double[] o = m.offset();
         float yaw = (float)m.yaw();
         q.premul(
            new Quaternionf()
               .rotationY(yaw)
               .rotateZ((float)Math.toRadians(t[2]))
               .rotateY((float)Math.toRadians(t[1]))
               .rotateX((float)Math.toRadians(t[0]))
               .rotateY(-yaw)
         );
         pos.add(o[0], o[1], o[2]);
         holder.shift = new CloverBookFloatRenderer.BookShift(rigid, m);
      }

      pos.add(rideEye.x, rideEye.y, rideEye.z);
      Vec3 book = new Vec3(pos.x, pos.y + bob, pos.z);
      if (Math.abs(harpeBookPitch) > 1.0E-4) {
         double labYaw = follow.yaw();
         Quaternionf pitchQ = new Quaternionf().fromAxisAngleRad((float)Math.cos(labYaw), 0.0F, (float)(-Math.sin(labYaw)), (float)harpeBookPitch);
         if (firstPerson) {
            Vec3 pivot = feet.add(0.0, eyeHeight, 0.0);
            Vector3f rel = new Vector3f((float)(book.x - pivot.x), (float)(book.y - pivot.y), (float)(book.z - pivot.z)).rotate(pitchQ);
            book = new Vec3(pivot.x + rel.x, pivot.y + rel.y, pivot.z + rel.z);
         } else {
            book = book.add(0.0, 0.3 * Math.sin(harpeBookPitch), 0.0);
         }

         q = new Quaternionf(pitchQ).mul(q);
      }

      if (drawn < 1.0) {
         if (!firstPerson && holder.beltFrame == frame) {
            book = holder.closed.lerp(book, drawn);
            q = new Quaternionf(holder.closedRotation).slerp(q, (float)drawn);
            scale = Mth.lerp(drawn, holder.closedScale, scale);
         } else {
            scale *= drawn;
         }

         open *= drawn;
      }

      placeBook(holder, level, poseStack, event, cam, holderTicks, partial, firstPerson, feet, book, q, scale, open, drawn, follow.lag());
   }

   @Nullable
   public static CloverBookFloatRenderer.UnlockSample unlockSample() {
      return unlockFrame == frame ? unlockSample : null;
   }

   private static void unlock(
      CloverBookFloatRenderer.Holder holder,
      UnlockMoment.View u,
      ClientLevel level,
      PoseStack poseStack,
      SubmitCustomGeometryEvent event,
      Vec3 cam,
      LivingEntity player,
      boolean firstPerson
   ) {
      UnlockMomentMotion.Frame m = u.frame();
      double rise = m.rise();
      double scale = u.readScale();
      Vec3 book = u.eye().add(u.read().x, u.read().y, u.read().z);
      Quaternionf q = new Quaternionf(u.readRotation());
      if (holder.beltFrame >= 0L) {
         book = holder.closed.lerp(book, rise);
         q = new Quaternionf(holder.closedRotation).slerp(q, (float)rise);
         scale = Mth.lerp(rise, holder.closedScale, scale);
      } else {
         scale *= rise;
      }

      book = book.add(u.arc().x * m.swing(), u.arc().y * m.swing(), u.arc().z * m.swing());
      float strength = (float)(UnlockMomentMotion.data().halo() * m.glow());
      holder.animatable.aura = strength <= 0.0F
         ? null
         : new CloverBookAuraLayer.Cast(
            player.getId(),
            u.element() == null ? "chain" : u.element(),
            strength,
            (float)(u.seconds() * 20.0),
            (float)(u.seconds() * 20.0),
            firstPerson,
            u.element() == null,
            (float)(0.97 * UnlockMomentMotion.data().layer() * m.glow())
         );
      holder.animatable.clip = OPEN;
      holder.spring.reset();
      holder.shift = null;
      float partial = partial(Minecraft.getInstance(), level, player);
      placeBook(
         holder,
         level,
         poseStack,
         event,
         cam,
         (double)player.tickCount + partial,
         partial,
         firstPerson,
         player.getPosition(partial),
         book,
         q,
         scale,
         UnlockMomentMotion.data().readOpen() / 180.0 * m.open(),
         m.open(),
         0.0
      );
      CloverBookUnlockPage.Drawn page = CloverBookUnlockPage.lastDrawn();
      boolean paged = page != null && page.book().equals(holder.book);
      unlockSample = new CloverBookFloatRenderer.UnlockSample(
         book,
         scale,
         holder.openDegrees,
         u.element(),
         strength,
         firstPerson,
         paged ? page.face() : -1,
         paged ? page.head() : -1,
         paged && page.pen(),
         paged ? page.foil() : 0.0F,
         paged ? page.inkLight() : 0.0F,
         paged ? page.inked() : 0,
         paged ? page.quads() : 0
      );
      unlockFrame = frame;
   }

   private static void placeBook(
      CloverBookFloatRenderer.Holder holder,
      ClientLevel level,
      PoseStack poseStack,
      SubmitCustomGeometryEvent event,
      Vec3 cam,
      double ticks,
      float partial,
      boolean firstPerson,
      Vec3 feet,
      Vec3 book,
      Quaternionf rotation,
      double scale,
      double open,
      double drawn,
      double lag
   ) {
      BlockPos lightPos = BlockPos.containing(book);
      int light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, lightPos), level.getBrightness(LightLayer.SKY, lightPos));
      poseStack.pushPose();
      poseStack.translate(book.x - cam.x, book.y - cam.y, book.z - cam.z);
      poseStack.mulPose(rotation);
      poseStack.scale((float)scale, (float)scale, (float)scale);

      try {
         renderBook(holder, poseStack, event.getSubmitNodeCollector(), event.getLevelRenderState().cameraRenderState, light, partial, (float)open, (float)drawn);
         holder.drawFrame = frame;
         holder.drawnWeight = drawn;
         holder.lastBookPos = book;
         holder.lastBookRot.set(rotation);
         if (motionObserver != null) {
            motionObserver.accept(
               new CloverBookFloatRenderer.MotionSample(
                  holder.animatable.entityId,
                  ticks,
                  firstPerson,
                  feet,
                  book,
                  cam,
                  lag,
                  holder.book,
                  drawn,
                  holder.openDegrees,
                  holder.beltFrame == frame ? holder.waist : feet,
                  scale
               )
            );
         }
      } finally {
         poseStack.popPose();
      }
   }

   private static void renderBook(
      CloverBookFloatRenderer.Holder holder,
      PoseStack stack,
      SubmitNodeCollector collector,
      CameraRenderState camera,
      int light,
      float partial,
      float open,
      float drawn
   ) {
      CloverBookFloatRenderer.BookRenderer renderer = RENDERERS.computeIfAbsent(holder.book, CloverBookFloatRenderer.BookRenderer::new);
      renderer.performRenderPass(
         holder.animatable,
         null,
         stack,
         collector,
         camera,
         light,
         partial,
         (info, bones) -> {
            float[] board = new float[]{0.0F};

            for (String bone : OPEN_SCALED) {
               bones.ifPresent(bone, snapshot -> {
                  if (bone.equals("cover_front")) {
                     board[0] = snapshot.getRotY();
                  }

                  snapshot.setRotY(bone.equals("spine") ? 0.0F : snapshot.getRotY() * open);
                  if (bone.equals("cover_front")) {
                     holder.openDegrees = Math.toDegrees(Math.abs(snapshot.getRotY()));
                  }
               });
            }

            if (drawn < 1.0F) {
               for (String bone : MOVING_BONES) {
                  bones.ifPresent(
                     bone,
                     snapshot -> snapshot.setRotation(snapshot.getRotX() * drawn, snapshot.getRotY() * drawn, snapshot.getRotZ() * drawn)
                        .setTranslation(snapshot.getTranslateX() * drawn, snapshot.getTranslateY() * drawn, snapshot.getTranslateZ() * drawn)
                        .setScale(
                           Mth.lerp(drawn, 1.0F, snapshot.getScaleX()),
                           Mth.lerp(drawn, 1.0F, snapshot.getScaleY()),
                           Mth.lerp(drawn, 1.0F, snapshot.getScaleZ())
                        )
                  );
               }
            }

            NpcBookMotion.Pose npc = holder.animatable.npcPose;
            if (npc != null) {
               float boardYaw = NpcBookBatch.DATA.curves().cover(npc.open());
               bones.ifPresent("grimoire", bone -> bone.setRotation(0.0F, 0.0F, 0.0F).setTranslation(0.0F, 0.0F, 0.0F).setScale(1.0F, 1.0F, 1.0F));
               bones.ifPresent("cover_front", bone -> bone.setRotY(boardYaw));
               holder.openDegrees = Math.toDegrees(Math.abs(boardYaw));
               float amount = boardYaw / NpcBookBatch.DATA.curves().cover(1.0);

               for (int i = 0; i < 6; i++) {
                  float yaw = NpcBookBatch.DATA.curves().leaf(i, npc.flip()) * amount;
                  bones.ifPresent("page_flip_" + (i + 1), bone -> bone.setRotation(0.0F, yaw, 0.0F));
               }
            }

            UnlockMoment.View unlock = holder.animatable.unlock;
            if (unlock != null) {
               for (int k = 0; k < unlock.leaves().length; k++) {
                  float yaw = Math.signum(board[0]) * (float)Math.toRadians(unlock.leaves()[k]) * drawn;
                  bones.ifPresent("page_flip_" + (k + 1), snapshot -> snapshot.setRotation(0.0F, yaw, 0.0F));
               }
            }
         }
      );
   }

   private static void loadPlacement() {
      if (Double.isNaN(bobAmp)) {
         JsonObject place = CloverCastTable.get().placements().get("float_front");
         JsonObject bob = place.has("bob") && place.get("bob").isJsonObject() ? place.getAsJsonObject("bob") : null;
         bobPeriod = bob == null ? 0.0 : bob.get("periodTicks").getAsDouble();
         bobAmp = bob == null ? 0.0 : bob.get("amp").getAsDouble();
         openScale = place.get("open").getAsDouble() / 180.0;
      }
   }

   public static void renderCutsceneBook(
      String bookId,
      int holderId,
      Vec3 worldPos,
      Quaternionf rotation,
      double scale,
      double open,
      double drawn,
      @Nullable String element,
      float auraStrength,
      float auraTick,
      SubmitCustomGeometryEvent event
   ) {
      if (!resting()) {
         Minecraft mc = Minecraft.getInstance();
         ClientLevel level = mc.level;
         if (level != null) {
            changeLevel(level);
            CloverBookFloatRenderer.Holder holder = CUTSCENE_HOLDERS.get(holderId);
            if (holder == null || !holder.book.equals(bookId)) {
               holder = new CloverBookFloatRenderer.Holder(bookId, holderId);
               CUTSCENE_HOLDERS.put(holderId, holder);
            }

            holder.animatable.unlock = null;
            holder.animatable.clip = OPEN;
            holder.animatable.aura = element != null && auraStrength > 0.01F
               ? new CloverBookAuraLayer.Cast(holderId, element, auraStrength, auraTick, auraTick, false, false)
               : null;
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
            placeBook(holder, level, event.getPoseStack(), event, cam, auraTick, partial, false, worldPos, worldPos, rotation, scale, open, drawn, 0.0);
         }
      }
   }

   static void npcCast(
      String book,
      LivingEntity person,
      Vec3 at,
      Quaternionf rotation,
      double scale,
      NpcBookMotion.Pose pose,
      String element,
      @Nullable NpcBookBatch.Mesh stamped,
      SubmitCustomGeometryEvent event,
      double now
   ) {
      ClientLevel level = (ClientLevel)person.level();
      CloverBookFloatRenderer.Holder holder = holder(book, person.getId());
      holder.frame = frame;
      holder.animatable.unlock = null;
      holder.animatable.clip = OPEN;
      holder.animatable.npcPose = pose;
      holder.animatable.stamped = stamped;
      holder.animatable.aura = pose.aura() > 0.0 && !element.isEmpty()
         ? new CloverBookAuraLayer.Cast(person.getId(), element, (float)pose.aura(), (float)now, (float)now, false, element.equals("chain"))
         : null;
      placeBook(
         holder,
         level,
         event.getPoseStack(),
         event,
         event.getLevelRenderState().cameraRenderState.pos,
         now,
         partial(Minecraft.getInstance(), level, person),
         false,
         person.position(),
         at,
         rotation,
         scale,
         pose.open(),
         1.0,
         0.0
      );
   }

   private static void onLoggingOut(LoggingOut event) {
      NpcBooks.clear();
      HOLDERS.clear();
      CUTSCENE_HOLDERS.clear();
      portraitBook = null;
      previousLevel = null;
      motionObserver = null;
      headObserver = null;
      CloverBookUnlockPage.close();
   }

   private static void changeLevel(@Nullable ClientLevel level) {
      if (level != previousLevel) {
         NpcBooks.clear();
         HOLDERS.clear();
         CUTSCENE_HOLDERS.clear();
         portraitBook = null;
         previousLevel = level;
      }
   }

   static final class BookAnimatable implements GeoAnimatable {
      final int entityId;
      boolean hip;
      private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
      RawAnimation clip = CloverBookFloatRenderer.OPEN;
      @Nullable
      NpcBookMotion.Pose npcPose;
      @Nullable
      NpcBookBatch.Mesh stamped;
      @Nullable
      CloverBookAuraLayer.Cast aura;
      @Nullable
      UnlockMoment.View unlock;

      BookAnimatable(int entityId) {
         this.entityId = entityId;
      }

      public void registerControllers(ControllerRegistrar controllers) {
         controllers.add(new AnimationController("float", 0, test -> test.setAndContinue(CloverBookFloatRenderer.FLOAT_IDLE)));
         controllers.add(new AnimationController("cast", 2, test -> test.setAndContinue(this.clip)));
      }

      public AnimatableInstanceCache getAnimatableInstanceCache() {
         return this.cache;
      }
   }

   private static final class BookModel extends GeoModel<CloverBookFloatRenderer.BookAnimatable> {
      private final Identifier model;
      private final Identifier texture;
      private BakedGeoModel source;
      private BakedGeoModel skin;
      private final int boardLightFloor;

      BookModel(String book) {
         this.model = BlockClover.id("grimoire/" + book);
         this.texture = CloverBookTextures.color(book);
         NpcBookBatch.Mesh mesh = NpcBookBatch.DATA.meshes().get(book);
         this.boardLightFloor = mesh == null ? 0 : mesh.boardLightFloor();
      }

      public BakedGeoModel getBakedModel(Identifier id) {
         BakedGeoModel baked = super.getBakedModel(id);
         if (baked.isMissingno()) {
            return baked;
         } else {
            if (this.source != baked) {
               this.skin = CeremonyBookSkin.wrap(baked, this.boardLightFloor);
               this.source = baked;
            }

            return this.skin;
         }
      }

      public Identifier getModelResource(GeoRenderState renderState) {
         return this.model;
      }

      public Identifier getTextureResource(GeoRenderState renderState) {
         return this.texture;
      }

      public Identifier getAnimationResource(CloverBookFloatRenderer.BookAnimatable animatable) {
         return this.model;
      }
   }

   private static final class BookRenderer extends GeoObjectRenderer<CloverBookFloatRenderer.BookAnimatable, Void, GeoRenderState> {
      BookRenderer(String book) {
         super(new CloverBookFloatRenderer.BookModel(book));
         this.withRenderLayer(new CloverBookAuraLayer(this, CloverBookTextures.foil(book)));
         this.withRenderLayer(new CloverBookUnlockPage(this, book));
      }

      public RenderType getRenderType(GeoRenderState state, Identifier texture) {
         return state.hasGeckolibData(CloverBookAuraLayer.CLOSED_HIP) ? CharacterOutline.closedBookType(texture) : RenderTypes.entityCutoutCull(texture);
      }

      public void adjustRenderPose(RenderPassInfo<GeoRenderState> renderPassInfo) {
      }
   }

   public record BookShift(double[] pivot, CloverBookSpring.Pose pose) {
   }

   record Hip(CloverGrimoires.Move move, CloverBookPlacement place) {
      static double ramp(double tick, double a, double b) {
         if (!(b > a)) {
            return tick >= a ? 1.0 : 0.0;
         } else {
            double x = Math.max(0.0, Math.min(1.0, (tick - a) / (b - a)));
            return x * x * (3.0 - 2.0 * x);
         }
      }

      @Nullable
      static CloverBookFloatRenderer.Hip of(CloverMoveDef def) {
         CloverBookPlacement place = CloverBookPlacement.of(def);
         return place == null
            ? null
            : new CloverBookFloatRenderer.Hip(
               new CloverGrimoires.Move(
                  def.id(),
                  (int)Math.round(def.beat("flip")),
                  (int)Math.round(def.beat("glow")),
                  (int)Math.round(def.beat("release")),
                  (int)Math.round(def.beat("impact")),
                  (int)Math.round(def.beat("dissipate")),
                  (int)Math.round(def.beat("end")),
                  (int)Math.round(def.lastTick())
               ),
               place
            );
      }
   }

   private static final class Holder {
      final String book;
      final CloverBookFloatRenderer.BookAnimatable animatable;
      final CloverBookFollowState follow = new CloverBookFollowState(CloverCastTable.get().follow());
      final CloverBookSpring spring = new CloverBookSpring();
      @Nullable
      CloverBookFloatRenderer.BookShift shift;
      long frame;
      long beltFrame = -1L;
      long drawFrame = -1L;
      long headFrame = -1L;
      final Matrix4f head = new Matrix4f();
      Vec3 headCamera = Vec3.ZERO;
      Vec3 waist = Vec3.ZERO;
      Vec3 closed = Vec3.ZERO;
      @Nullable
      Vec3 lastBookPos;
      final Quaternionf closedRotation = new Quaternionf();
      final Quaternionf lastBookRot = new Quaternionf();
      float closedScale;
      double openDegrees;
      double weight;
      double drawnWeight;
      double lastTick = Double.NaN;
      @Nullable
      private CloverMoveDef hipDef;
      @Nullable
      private CloverBookFloatRenderer.Hip hip;

      double innerGap(CloverBookFollow.Result book) {
         double c = Math.cos(book.yaw());
         double s = Math.sin(book.yaw());
         double x = this.headCamera.x - book.pos()[0] + this.head.m30() + 28.0F * this.head.m10();
         double z = this.headCamera.z - book.pos()[2] + this.head.m32() + 28.0F * this.head.m12();
         double radius = 4.0
            * (
               Math.abs(c * this.head.m00() - s * this.head.m02())
                  + Math.abs(c * this.head.m10() - s * this.head.m12())
                  + Math.abs(c * this.head.m20() - s * this.head.m22())
            );
         return c * x - s * z - radius;
      }

      double deployment(boolean combat, double now) {
         if (!Double.isNaN(this.lastTick) && !(now < this.lastTick - 1.0) && !(now - this.lastTick > 2.0)) {
            this.weight = Math.clamp(this.weight + (combat ? 1 : -1) * Math.max(0.0, now - this.lastTick) / 2.0, 0.0, 1.0);
         } else {
            this.weight = combat ? 1.0 : 0.0;
         }

         this.lastTick = now;
         return this.weight;
      }

      @Nullable
      CloverBookFloatRenderer.Hip hip(CloverMoveDef def) {
         if (this.hipDef != def) {
            this.hipDef = def;
            this.hip = CloverBookFloatRenderer.Hip.of(def);
         }

         return this.hip;
      }

      Holder(String book, int entityId) {
         this.book = book;
         this.animatable = new CloverBookFloatRenderer.BookAnimatable(entityId);
      }
   }

   record Motion(CloverBookMotion spec, double tick, double floatClock, double loop) {
      @Nullable
      static CloverBookFloatRenderer.Motion of(
         @Nullable CloverMoveDef cast, double castTick, @Nullable CloverMoveDef held, double modeTick, boolean equippedPage
      ) {
         if (cast != null && cast.bookMotion() != null && castTick <= cast.beat("end")) {
            return equippedPage && held != null && held.mode() != null
               ? new CloverBookFloatRenderer.Motion(cast.bookMotion(), castTick, modeTick, held.mode().loop())
               : new CloverBookFloatRenderer.Motion(cast.bookMotion(), castTick, castTick, 0.0);
         } else {
            return held != null && held.bookMotion() != null && held.mode() != null
               ? new CloverBookFloatRenderer.Motion(held.bookMotion(), modeTick, modeTick, held.mode().loop())
               : null;
         }
      }
   }

   public record MotionSample(
      int entityId,
      double holderTicks,
      boolean firstPerson,
      Vec3 feet,
      Vec3 book,
      Vec3 camera,
      double followLag,
      String bookId,
      double drawWeight,
      double openDegrees,
      Vec3 anchor,
      double scale
   ) {
   }

   public record UnlockSample(
      Vec3 book,
      double scale,
      double openDegrees,
      @Nullable String element,
      float aura,
      boolean firstPerson,
      int face,
      int head,
      boolean pen,
      float foil,
      float inkLight,
      int inked,
      int quads
   ) {
   }
}
