package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterLodRules;
import com.blockclover.appearance.CharacterStyle;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverLookComposer;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.camera.MeleeAnimationCamera;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientMeleeCombo;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.combat.CloverAstaStrainAura;
import com.blockclover.client.combat.CloverDemonSlayerModel;
import com.blockclover.client.combat.ComboOneFirstPerson;
import com.blockclover.client.combat.ComboOneTrailRenderer;
import com.blockclover.client.combat.RoadFighterPresentation;
import com.blockclover.client.combat.WardenPresentation;
import com.blockclover.client.combat.WitchPresentation;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.farming.FarmGesture;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.anim.ClientRevchiRansomPose;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverMeleeCombo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class CharacterRenderer {
   public static final ContextKey<Float> FADE = new ContextKey(BlockClover.id("character_fade"));
   public static final ContextKey<CharacterRenderer.CharacterLook> LOOK = new ContextKey(BlockClover.id("character_look"));
   public static final ContextKey<ComboOneMotion.Pose> COMBO_ONE = new ContextKey(BlockClover.id("combo_one_pose"));
   private static final ContextKey<Float> STRAIN = new ContextKey(BlockClover.id("asta_muscle_strain"));
   private static final ContextKey<String> SWORD_LOCOMOTION = new ContextKey(BlockClover.id("sword_locomotion_clip"));
   private static final ContextKey<Boolean> GUI_PORTRAIT = new ContextKey(BlockClover.id("gui_portrait"));
   public static final ContextKey<String> ROAD_WARDROBE = new ContextKey(BlockClover.id("road_wardrobe"));
   public static final ContextKey<Boolean> ROAD_CAST_BODY = new ContextKey(BlockClover.id("road_cast_body"));
   public static final ContextKey<Integer> GROUPED_SKIN = new ContextKey(BlockClover.id("grouped_skin"));
   private static long comboBodies;
   private static long worldSwordSubmits;
   private static long comboFirstPerson;
   private static long strainBodies;
   private static long strainHands;
   private static long armoredBodies;
   private static long locomotionBodies;
   private static long locomotionHands;
   private static String bodyClip = "";
   private static String handClip = "";
   @Nullable
   private static CharacterRenderer.SwordDrawObserver swordDrawObserver;
   @Nullable
   private static CharacterRenderer.AvatarDrawObserver avatarDrawObserver;
   @Nullable
   private static BiConsumer<Integer, CloverAppearance> submittedLookObserver;
   @Nullable
   private static Map<Integer, CharacterRenderer.HeldPose> qaCrowdPoses;
   private static float qaFacing;
   @Nullable
   private static BiConsumer<Integer, String> fighterWeaponObserver;
   @Nullable
   private static CharacterRenderer.SleeveDrawObserver sleeveDrawObserver;
   private static final int SPLIT = 0;
   private static final int PACKED = 1;
   private static final List<List<Map<CloverAppearance, CharacterRenderer.CharacterLook>>> READY = List.of(new ArrayList<>(), new ArrayList<>());
   private static final List<List<Set<CloverAppearance>>> FAILED = List.of(new ArrayList<>(), new ArrayList<>());
   private static final Set<String> NOT_PACKABLE = new HashSet<>();
   private static final Int2IntOpenHashMap SELECTED = new Int2IntOpenHashMap();
   private static final Int2IntOpenHashMap DRAWN = new Int2IntOpenHashMap();
   private static double[] switches = new double[0];
   private static double hysteresis;
   @Nullable
   private static String[] tierVariants;
   private static final WornLooks<CharacterRenderer.CharacterLook> WORN = new WornLooks<>(CharacterRenderer.CharacterLook::sources);
   private static int seenGeneration = -1;
   private static long bodySubmits;
   private static long armSubmits;
   private static int failures;
   private static long tierChanges;
   private static boolean guiPreview;

   @Nullable
   public static String articulatedClip(AvatarRenderState state) {
      return (String)state.getRenderData(SWORD_LOCOMOTION);
   }

   public static boolean portrait(AvatarRenderState state) {
      return (Boolean)state.getRenderDataOrDefault(GUI_PORTRAIT, false);
   }

   public static long strainBodySubmits() {
      return strainBodies;
   }

   public static long strainHandSubmits() {
      return strainHands;
   }

   public static long armoredBodySubmits() {
      return armoredBodies;
   }

   public static long comboOneBodySubmits() {
      return comboBodies;
   }

   public static long worldSwordSubmits() {
      return worldSwordSubmits;
   }

   public static long comboOneFirstPersonSubmits() {
      return comboFirstPerson;
   }

   public static CharacterRenderer.LocomotionDraws locomotionDraws() {
      return new CharacterRenderer.LocomotionDraws(bodyClip, locomotionBodies, handClip, locomotionHands);
   }

   public static void observeSwordDraws(@Nullable CharacterRenderer.SwordDrawObserver observer) {
      swordDrawObserver = observer;
   }

   public static void observeAvatarDraws(@Nullable CharacterRenderer.AvatarDrawObserver observer) {
      avatarDrawObserver = observer;
   }

   public static void holdCrowdPosesForQa(boolean hold, float facing) {
      qaCrowdPoses = hold ? new HashMap<>() : null;
      qaFacing = facing;
   }

   public static void observeSubmittedLooks(@Nullable BiConsumer<Integer, CloverAppearance> observer) {
      submittedLookObserver = observer;
   }

   public static void observeFighterWeapons(@Nullable BiConsumer<Integer, String> observer) {
      fighterWeaponObserver = observer;
   }

   public static void observeSleeveDraws(@Nullable CharacterRenderer.SleeveDrawObserver observer) {
      sleeveDrawObserver = observer;
   }

   private CharacterRenderer() {
   }

   public static void register(IEventBus modBus) {
      ComboOneTrailRenderer.register(modBus);
      BlockClover.LOGGER.info("Character renderer: start-up mode {}", CharacterRenderMode.get().id());
      modBus.addListener(CharacterRenderer::registerModifier);
      modBus.addListener(CharacterRenderer::registerReloadListener);
      modBus.addListener(CharacterOutline::registerPipelines);
      modBus.addListener(PortraitLighting::register);
      NeoForge.EVENT_BUS.addListener(CharacterOutline::onAfterOpaqueBlocks);
      NeoForge.EVENT_BUS.addListener(CharacterOutline::onAfterOpaqueFeatures);
      NeoForge.EVENT_BUS.addListener(CharacterOutline::onAfterTranslucentFeatures);
      NeoForge.EVENT_BUS.addListener(CharacterOutline::onAfterLevel);
      NeoForge.EVENT_BUS.addListener(CharacterRenderer::onLoggingOut);
      NeoForge.EVENT_BUS.addListener(CharacterRenderer::onRenderArm);
      NeoForge.EVENT_BUS.addListener(CharacterRenderer::onClientTick);
      NeoForge.EVENT_BUS.addListener(event -> CloakStates.tick());
      NeoForge.EVENT_BUS.addListener(CharacterRenderer::onFrame);
      NeoForge.EVENT_BUS.addListener(CharacterRenderer::onEntityLeave);
      NeoForge.EVENT_BUS.addListener(CharacterRenderCommand::register);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getLevel().isClientSide()) {
            qaCrowdPoses = null;
            WORN.clear();
         }
      });
      AppearanceTextures.addReleaseListener(WORN::evicted);
   }

   private static void registerModifier(RegisterRenderStateModifiersEvent event) {
      event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
         public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
            CharacterRenderer.extract(avatar, state);
         }
      });
   }

   private static void registerReloadListener(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("character_models"), (ResourceManagerReloadListener)manager -> {
         CharacterModels.clear();
         CharacterEmblems.clear();
         CharacterOutline.free();
      });
   }

   private static String[] tierVariants() {
      String[] variants = tierVariants;
      if (variants == null) {
         variants = AppearanceCatalog.get().variants().toArray(new String[0]);

         for (int layout = 0; layout <= 1; layout++) {
            for (int i = 0; i < variants.length; i++) {
               READY.get(layout).add(new HashMap<>());
               FAILED.get(layout).add(new HashSet<>());
            }
         }

         switches = new double[Math.max(0, variants.length - 1)];
         tierVariants = variants;
      }

      return variants;
   }

   private static void onLoggingOut(LoggingOut event) {
      qaCrowdPoses = null;
      WORN.clear();
      CharacterOutline.free();
      AstaStrainLayers.logout();
      WardenPresentation.logout();
      CloakStates.clear();
      ClientEatingPose.clear();
   }

   private static void onFrame(Pre event) {
      CharacterOutline.beginFrame();
      CloakStates.beginFrame();
      tierVariants();
      if (switches.length != 0) {
         Minecraft mc = Minecraft.getInstance();
         double scale = CharacterLodRules.scale(mc.getWindow().getHeight(), mc.gameRenderer.mainCamera().getFov());
         switches[0] = CloverClientConfig.lod1Distance() * scale;

         for (int i = 1; i < switches.length; i++) {
            switches[i] = Math.max(switches[i - 1], i == 1 ? CloverClientConfig.lod2Distance() * scale : switches[i - 1]);
         }

         hysteresis = CloverClientConfig.lodHysteresis();
      }
   }

   private static void onEntityLeave(EntityLeaveLevelEvent event) {
      if (event.getLevel().isClientSide()) {
         WORN.leave(event.getEntity().getId());
         SELECTED.remove(event.getEntity().getId());
         DRAWN.remove(event.getEntity().getId());
         CharacterEmblems.leave(event.getEntity().getId());
         CloakStates.leave(event.getEntity().getId());
         ClientEatingPose.forget(event.getEntity().getId());
      }
   }

   private static CloverAppearance lookOf(Avatar avatar) {
      return ClientAppearances.effective(avatar.getUUID());
   }

   public static <T> T guiPreview(Supplier<T> extract) {
      guiPreview = true;

      Object var1;
      try {
         var1 = extract.get();
      } finally {
         guiPreview = false;
      }

      return (T)var1;
   }

   private static void extract(Avatar avatar, AvatarRenderState state) {
      extract(avatar.getId(), lookOf(avatar), state);
      if (CharacterRenderMode.get().draws && !guiPreview && avatar instanceof AbstractClientPlayer player && !state.isSpectator) {
         if (CloverMeleeCombo.bookBattle(player) && !player.isUsingItem() || ClientEatingPose.isConsumingBasket(player.getId())) {
            state.getMainHandItemState().clear();
         }

         float tension = AstaStrainSurface.amount(player, (double)player.level().getGameTime() + state.partialTick);
         if (tension > 0.0F && state.getRenderData(LOOK) != null) {
            CharacterRenderer.CharacterLook previous = (CharacterRenderer.CharacterLook)state.getRenderData(LOOK);
            CharacterRenderer.CharacterLook split = drawable(previous.appearance(), previous.tier(), 0);
            if (split != null) {
               state.setRenderData(LOOK, split);
               state.setRenderData(STRAIN, tension);
            }
         }

         ComboOneChain.Phase phase = ClientComboOne.phase(player.getId(), state.partialTick);
         if (phase != null) {
            state.bodyRot = ClientComboOne.bodyYaw(player.getId(), state.partialTick);
            ComboOneMotion.Pose pose = ClientSwordLocomotion.attackPose(player, state.partialTick, phase, state.bodyRot);
            state.setRenderData(COMBO_ONE, pose);
            ComboOneTrailRenderer.extract(player, state, phase);
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
         } else {
            ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sampleForRender(player, state.partialTick);
            if (frame == null) {
               frame = ClientMeleeCombo.frame(player, state.partialTick);
               if (frame == null) {
                  frame = ClientMeleeLocomotion.sampleForRender(player, state.partialTick);
                  if (frame != null && state.attackTime > 0.0F && !CloverMeleeCombo.bookBattle(player)) {
                     ComboOneMotion.Pose action = PlayerContextPose.held(frame.pose(), state);
                     frame = new ClientSwordLocomotion.Frame(frame.clipId(), frame.seconds(), frame.bodyYaw(), action);
                  }
               }

               MeleeAnimationCamera.observe(player, state.partialTick, frame);
               if (frame == null) {
                  return;
               }
            } else {
               state.getMainHandItemState().clear();
            }

            state.setRenderData(COMBO_ONE, frame.pose());
            state.setRenderData(SWORD_LOCOMOTION, frame.clipId());
            state.bodyRot = frame.bodyYaw();
         }

         state.isCrouching = false;
      }
   }

   public static void poseArticulated(AvatarRenderState state, ComboOneMotion.Pose pose, String take) {
      state.setRenderData(COMBO_ONE, pose);
      state.setRenderData(SWORD_LOCOMOTION, take);
   }

   public static void finishAvatar(Avatar avatar, AvatarRenderState state) {
      finishAvatarPose(avatar, state);
      if (qaCrowdPoses != null && state.getRenderData(COMBO_ONE) != null) {
         CharacterRenderer.HeldPose held = qaCrowdPoses.computeIfAbsent(
            avatar.getId(),
            id -> {
               double[] cloth = (double[])state.getRenderData(CloakStates.POSE);
               float yaw = avatar != Minecraft.getInstance().player && !Float.isNaN(qaFacing) ? qaFacing : state.bodyRot;
               return new CharacterRenderer.HeldPose(
                  (ComboOneMotion.Pose)state.getRenderData(COMBO_ONE), cloth == null ? null : (double[])cloth.clone(), yaw, state.ageInTicks
               );
            }
         );
         state.setRenderData(COMBO_ONE, held.bones());
         if (held.cloth() != null) {
            state.setRenderData(CloakStates.POSE, held.cloth());
         }

         state.bodyRot = held.yaw();
         state.ageInTicks = held.age();
      }
   }

   private static void finishAvatarPose(Avatar avatar, AvatarRenderState state) {
      if (CharacterRenderMode.get().draws) {
         boolean preview = portrait(state);
         if (preview || state.isSpectator) {
            ComboOneMotion.Pose idle = PlayerContextPose.idle(state);
            poseArticulated(state, idle, ComboOneMotion.meleeTake("idle"));
         } else if (!(avatar instanceof AbstractClientPlayer player)) {
            PlayerContextPose.mannequin(state);
         } else {
            CloverPlayerAnimations.PoseFrame keyed = (CloverPlayerAnimations.PoseFrame)state.getRenderData(CloverPlayerAnimations.POSE);
            ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(COMBO_ONE);
            if (pose == null && keyed != null && keyed.cast()) {
               PlayerContextPose.context(state, player);
               pose = (ComboOneMotion.Pose)state.getRenderData(COMBO_ONE);
            }

            if (pose == null) {
               ClientSwordLocomotion.Frame frame = ClientMeleeLocomotion.ordinaryFrame(player, state.partialTick);
               if (frame == null) {
                  finishContext(state);
               } else {
                  state.yRot = Mth.wrapDegrees(state.yRot + state.bodyRot - frame.bodyYaw());
                  state.bodyRot = frame.bodyYaw();
                  pose = PlayerContextPose.held(frame.pose(), state);
                  pose = PlayerContextPose.farming(pose, state);
                  pose = ClientEatingPose.apply(pose, player, state);
                  pose = PlayerContextPose.carryPup(pose, player);
                  double at = (double)player.level().getGameTime() + state.partialTick;
                  pose = ClientRevchiRansomPose.overlay(pose, player, at);
                  pose = ClientTakes.coughOverlay(pose, player, at);
                  poseArticulated(state, pose, frame.clipId());
                  state.isCrouching = false;
               }
            } else {
               boolean busyCombat = ClientComboOne.phase(player.getId(), state.partialTick) != null || keyed != null && keyed.cast();
               if (!busyCombat) {
                  if (state.getRenderData(FarmGesture.KEY) != null) {
                     pose = PlayerContextPose.farming(pose, state);
                  }

                  pose = ClientEatingPose.apply(pose, player, state);
                  pose = PlayerContextPose.carryPup(pose, player);
               }

               double at = (double)player.level().getGameTime() + state.partialTick;
               pose = ClientRevchiRansomPose.overlay(pose, player, at);
               if (!busyCombat) {
                  pose = ClientTakes.coughOverlay(pose, player, at);
               }

               state.setRenderData(COMBO_ONE, pose);
            }
         }
      }
   }

   public static void finishContext(AvatarRenderState state) {
      if (CharacterRenderMode.get().draws && state.getRenderData(COMBO_ONE) == null) {
         PlayerContextPose.context(state, null);
      }
   }

   public static void extract(int entityId, CloverAppearance appearance, AvatarRenderState state) {
      if (guiPreview) {
         state.setRenderData(GUI_PORTRAIT, true);
      }

      CharacterRenderMode mode = CharacterRenderMode.get();
      if (mode.draws) {
         try {
            int tier = 0;
            if (mode.lod && switches.length > 0 && !guiPreview) {
               Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
               double dx = state.x - camera.x;
               double dy = state.y + state.boundingBoxHeight * 0.5 - camera.y;
               double dz = state.z - camera.z;
               tier = CharacterLodRules.select(SELECTED.get(entityId), Math.sqrt(dx * dx + dy * dy + dz * dz), switches, hysteresis);
               SELECTED.put(entityId, tier);
            }

            boolean forceSplit = WardenPresentation.isWardenLook(appearance);
            int layout = !forceSplit && CharacterRenderPath.get().packed ? 1 : 0;
            CharacterRenderer.CharacterLook look;
            if (guiPreview) {
               look = drawable(appearance, tier, layout);
               if (look == null && entityId != -1) {
                  look = WORN.current(entityId);
               }
            } else {
               look = worn(entityId, appearance, tier, layout);
            }

            if (look != null) {
               state.setRenderData(LOOK, look);
               CloakMotion.Fit cloak = guiPreview ? null : look.cloak();
               if (cloak != null) {
                  CloakStates.extract(entityId, cloak, state);
               }

               int before = guiPreview ? -1 : DRAWN.put(entityId, look.tier());
               if (before >= 0 && before != look.tier()) {
                  tierChanges++;
               }
            }
         } catch (RuntimeException var12) {
            if (entityId != -1 && WORN.current(entityId) != null) {
               state.setRenderData(LOOK, WORN.current(entityId));
            }

            fail("extracting a look", var12);
         }
      }
   }

   @Nullable
   private static CharacterRenderer.CharacterLook worn(int id, CloverAppearance appearance, int tier, int layout) {
      return WORN.resolve(id, drawable(appearance, tier, layout));
   }

   @Nullable
   private static CharacterRenderer.CharacterLook drawable(CloverAppearance appearance, int tier, int layout) {
      CharacterRenderer.CharacterLook look = ready(appearance, tier, layout);
      if (look != null) {
         return look;
      } else {
         List<Map<CloverAppearance, CharacterRenderer.CharacterLook>> ready = READY.get(layout);
         int tiers = tierVariants().length;

         for (int step = 1; step < tiers; step++) {
            int lower = tier - step;
            int upper = tier + step;
            if (lower >= 0 && (look = ready.get(lower).get(appearance)) != null) {
               return look;
            }

            if (upper < tiers && (look = ready.get(upper).get(appearance)) != null) {
               return look;
            }
         }

         return null;
      }
   }

   @Nullable
   private static CharacterRenderer.CharacterLook ready(CloverAppearance appearance, int tier, int layout) {
      tierVariants();
      CharacterRenderer.CharacterLook look = READY.get(layout).get(tier).get(appearance);
      return look != null ? look : prepare(appearance, tier, layout);
   }

   @Nullable
   private static CharacterRenderer.CharacterLook prepare(CloverAppearance appearance, int tier, int layout) {
      if (FAILED.get(layout).get(tier).contains(appearance)) {
         return null;
      } else {
         String variant = tierVariants()[tier];
         AppearanceTextures.ComposedLook composed = AppearanceTextures.request(variant, appearance);
         if (composed == null) {
            return null;
         } else if (!composed.textures().isEmpty() && !composed.failed()) {
            CharacterStyle style = AppearanceTextures.loadedStyle(variant);
            if (tier == 0 && style != null && style.outline() != null) {
               CharacterOutline.configure(style.outline().px());
            }

            boolean overhead = style != null && "overhead".equals(style.lightFor(appearance.outfit()));
            if (layout == 1) {
               CharacterRenderer.CharacterLook packed = preparePacked(variant, composed, appearance, tier, overhead);
               if (packed != null) {
                  READY.get(1).get(tier).put(appearance, packed);
                  return packed;
               } else {
                  CharacterRenderer.CharacterLook split = ready(appearance, tier, 0);
                  if (split != null) {
                     READY.get(1).get(tier).put(appearance, split);
                  } else if (FAILED.get(0).get(tier).contains(appearance)) {
                     FAILED.get(1).get(tier).add(appearance);
                  }

                  return split;
               }
            } else {
               try {
                  List<CharacterRenderer.Layer> layers = new ArrayList<>();
                  long gpuBytes = 0L;

                  for (int i = 0; i < composed.textures().size(); i++) {
                     CloverLookComposer.Texture texture = composed.textures().get(i);
                     String key = composed.keys().get(i);
                     layers.addAll(splitLayers(variant, texture, key, overhead));
                     gpuBytes += texture.bytes();
                  }

                  List<CharacterRenderer.Layer> list = List.copyOf(layers);
                  CharacterRenderer.CharacterLook look = new CharacterRenderer.CharacterLook(appearance, tier, list, list, composed.keys(), gpuBytes, false);
                  READY.get(0).get(tier).put(appearance, look);
                  return look;
               } catch (Exception var13) {
                  FAILED.get(0).get(tier).add(appearance);
                  fail("preparing " + variant + " " + appearance, var13);
                  return null;
               }
            }
         } else {
            FAILED.get(layout).get(tier).add(appearance);
            return null;
         }
      }
   }

   private static boolean hasArms(PlayerModel model) {
      return !model.rightArm.isEmpty() || !model.leftArm.isEmpty();
   }

   private static CharacterRenderer.Layer layer(
      String id,
      String key,
      PlayerModel model,
      CharacterGpuTextures.Gpu gpu,
      boolean overhead,
      int slot,
      @Nullable CharacterEmblems.Plane plane,
      List<CharacterGpuTextures.Gpu> levels
   ) {
      return new CharacterRenderer.Layer(id, key, model, gpu, slot, hasArms(model), plane, levels, overhead, null);
   }

   private static List<CharacterRenderer.Layer> splitLayers(String variant, CloverLookComposer.Texture texture, String key, boolean overhead) throws IOException {
      CharacterGpuTextures.Gpu gpu = CharacterGpuTextures.get(key, texture);
      CharacterGpuTextures.Gpu scriptGlow = "outfit".equals(texture.id()) && key.contains("outfit_warden.png") ? wardenScriptGlow(key, texture) : null;
      if (texture.mips().isEmpty()) {
         PlayerModel model = CharacterModels.get(variant, texture.geo());
         return List.of(new CharacterRenderer.Layer(texture.id(), key, model, gpu, -1, hasArms(model), null, List.of(), overhead, scriptGlow));
      } else {
         List<CharacterGpuTextures.Gpu> levels = CharacterGpuTextures.levels(key, texture);
         List<CharacterRenderer.Layer> layers = new ArrayList<>();

         for (CharacterEmblems.Plane plane : CharacterEmblems.models(variant, texture)) {
            layers.add(layer(texture.id(), key, plane.model(), gpu, overhead, -1, plane, levels));
         }

         return layers;
      }
   }

   @Nullable
   private static CharacterGpuTextures.Gpu wardenScriptGlow(String key, CloverLookComposer.Texture outfit) {
      int[] src = outfit.argb();
      int[] mask = new int[src.length];
      int lit = 0;

      for (int i = 0; i < src.length; i++) {
         int c = src[i];
         int a = c >>> 24;
         int r = c >> 16 & 0xFF;
         int g = c >> 8 & 0xFF;
         int b = c & 0xFF;
         if (a > 25 && b > 217 && g > 209 && r > 184) {
            mask[i] = -1;
            lit++;
         }
      }

      return lit == 0
         ? null
         : CharacterGpuTextures.derived(
            key, "warden_script", new CloverLookComposer.Texture(outfit.id() + "_script", outfit.geo(), outfit.width(), outfit.height(), mask, List.of())
         );
   }

   @Nullable
   private static CharacterRenderer.CharacterLook preparePacked(
      String variant, AppearanceTextures.ComposedLook composed, CloverAppearance appearance, int tier, boolean overhead
   ) {
      List<CloverLookComposer.Texture> textures = composed.textures();
      int count = 3;
      if (textures.size() < count) {
         return null;
      } else {
         List<CloverLookComposer.Texture> base = textures.subList(0, count);
         if (base.get(0).id().equals("body") && base.get(1).id().equals("hair") && base.get(2).id().equals("outfit")) {
            String set = variant + "|" + base.stream().map(CloverLookComposer.Texture::geo).toList();
            if (NOT_PACKABLE.contains(set)) {
               return null;
            } else {
               try {
                  CharacterModels.PackedModels models = CharacterModels.packed(variant, base);
                  List<String> keys = composed.keys().subList(0, count);
                  String key = "packed|" + String.join("#", keys);
                  CharacterGpuTextures.Gpu gpu = CharacterGpuTextures.getPacked(key, keys, base, models.page());
                  List<CharacterRenderer.Layer> opaque = new ArrayList<>();
                  List<CharacterRenderer.Layer> translucent = new ArrayList<>();
                  PlayerModel merged = models.merged();
                  opaque.add(layer("packed", key, merged, gpu, overhead, -1, null, List.of()));

                  for (int i = 0; i < count; i++) {
                     PlayerModel model = models.layers().get(i);
                     translucent.add(layer(base.get(i).id(), key, model, gpu, overhead, i, null, List.of()));
                  }

                  long bytes = gpu.bytes();

                  for (int i = count; i < textures.size(); i++) {
                     CloverLookComposer.Texture texture = textures.get(i);
                     String extraKey = composed.keys().get(i);
                     List<CharacterRenderer.Layer> extra = splitLayers(variant, texture, extraKey, overhead);
                     opaque.addAll(extra);
                     translucent.addAll(extra);
                     bytes += texture.bytes();
                  }

                  return new CharacterRenderer.CharacterLook(appearance, tier, List.copyOf(opaque), List.copyOf(translucent), composed.keys(), bytes, true);
               } catch (IllegalArgumentException var22) {
                  if (NOT_PACKABLE.add(set)) {
                     BlockClover.LOGGER.warn("Character renderer: {} draws one texture per layer ({})", set, var22.getMessage());
                  }

                  return null;
               } catch (Exception var23) {
                  if (NOT_PACKABLE.add(set)) {
                     fail("packing " + set, var23);
                  }

                  return null;
               }
            }
         } else {
            return null;
         }
      }
   }

   public static boolean submitBody(
      SubmitNodeCollector collector,
      Model<?> sourceModel,
      RenderType skinType,
      Object stateObject,
      PoseStack poseStack,
      int light,
      int overlay,
      int tint,
      int outlineColor,
      CameraRenderState camera
   ) {
      if (stateObject instanceof AvatarRenderState state && CharacterRenderMode.get().draws) {
         CharacterRenderer.CharacterLook look = (CharacterRenderer.CharacterLook)state.getRenderData(LOOK);
         if (look == null && !(sourceModel instanceof PlayerModel)) {
            return false;
         } else {
            finishContext(state);
            Float fade = (Float)state.getRenderData(FADE);
            boolean fading = fade != null && !state.isInvisible;
            if (fading) {
               tint = ARGB.multiplyAlpha(tint, fade);
            }

            boolean visible = !state.isInvisible && !fading;
            boolean transparent = fading || !visible && !state.isInvisibleToPlayer;
            boolean glowing = state.appearsGlowing();
            boolean roadBody = (Boolean)state.getRenderDataOrDefault(ROAD_CAST_BODY, false);
            List<CharacterRenderer.Layer> layers = look != null && !roadBody ? (transparent ? look.translucentLayers() : look.layers()) : List.of();
            boolean outlined = visible && look != null && !portrait(state) && CharacterOutline.wanted();
            CharacterOutlineBounds outlineBounds = outlined ? CharacterOutline.record() : null;
            boolean submitDepth = outlined && !CharacterOutline.disabled() && CharacterOutline.submitsDepth();
            ComboOneMotion.Pose combo = (ComboOneMotion.Pose)state.getRenderData(COMBO_ONE);
            float tension = (Float)state.getRenderDataOrDefault(STRAIN, 0.0F);
            int skinStep = (Integer)state.getRenderDataOrDefault(GROUPED_SKIN, 1);
            if (skinStep > 0 && CharacterOutline.renderingShadowPass()) {
               skinStep = Math.max(skinStep, 4);
            }

            ComboOneModel.Draw draw = new ComboOneModel.Draw(combo, false, skinStep, 0, tension, state.isSpectator, state, outlineBounds);
            int fitMask = (ClientMarsEffects.tucked(state.id) ? 1 : 0) | ClientLuckEffects.tuckMask(state.id);
            boolean armored = (fitMask & 1) != 0;
            poseStack.pushPose();
            poseStack.translate(0.0F, 1.501F, 0.0F);
            poseStack.scale(-1.0F, -1.0F, 1.0F);

            try {
               if (look == null && !roadBody) {
                  submitLayer(
                     collector, CharacterModels.skin((PlayerModel)sourceModel, state), draw, poseStack, skinType, null, light, overlay, tint, outlineColor
                  );
               }

               boolean wardenMask = look != null && "warden_mask".equals(look.appearance().headpiece());

               for (CharacterRenderer.Layer layer : layers) {
                  if (!wardenMask || !"hair".equals(layer.id()) && !"hairTies".equals(layer.id()) && !"browLocks".equals(layer.id())) {
                     CharacterGpuTextures.Gpu gpu = layer.plane() == null
                        ? layer.gpu()
                        : layer.levels().get(CharacterEmblems.level(layer.plane(), layer.levels().size(), state, poseStack, camera));
                     RenderType type = transparent ? layer.translucent(gpu) : (visible ? layer.cutout(gpu) : (glowing ? gpu.outline() : null));
                     RenderType depth = submitDepth ? layer.outlineSurface(gpu) : null;
                     int layerLight = wardenMask && "headpieceEmblem".equals(layer.id()) ? 15728880 : light;
                     AstaStrainLayers.Models strain = tension > 0.0F ? AstaStrainLayers.get(look, tierVariants()[look.tier()], layer) : null;
                     ComboOneModel ordinary = strain != null
                        ? strain.ordinary()
                        : (fitMask != 0 ? CharacterModels.tucked(layer.model(), fitMask) : CharacterModels.combo(layer.model()));
                     submitLayer(collector, ordinary, draw, poseStack, type, depth, layerLight, overlay, tint, outlineColor);
                     if (visible && layer.scriptGlow() != null && !CharacterOutline.renderingShadowPass()) {
                        int phaseTint = WardenPresentation.phaseScriptArgb(state);
                        poseStack.pushPose();
                        poseStack.translate(0.0F, 1.0F, 0.0F);
                        poseStack.scale(1.003F, 1.0005F, 1.003F);
                        poseStack.translate(0.0F, -1.0F, 0.0F);
                        collector.order(1)
                           .submitModel(
                              ordinary, draw, poseStack, RenderTypes.entityTranslucent(layer.scriptGlow().id()), 15728880, overlay, phaseTint, null, 0, null
                           );
                        poseStack.popPose();
                     }

                     if (strain != null) {
                        CharacterGpuTextures.Gpu pigment = strain.pigment();
                        RenderType strained = transparent
                           ? layer.translucent(pigment)
                           : (visible ? layer.cutout(pigment) : (glowing ? pigment.outline() : null));
                        submitLayer(
                           collector,
                           strain.swollen(),
                           draw,
                           poseStack,
                           strained,
                           submitDepth ? layer.outlineSurface(pigment) : null,
                           light,
                           overlay,
                           tint,
                           outlineColor
                        );
                        if (type != null) {
                           strainBodies++;
                        }
                     }
                  }
               }

               if (armored && !layers.isEmpty()) {
                  armoredBodies++;
               }

               String garment = (String)state.getRenderData(ROAD_WARDROBE);
               if (garment != null && (visible || transparent || glowing)) {
                  Identifier atlas = BlockClover.id("character/road/" + garment + ".png");
                  RenderType typex = transparent
                     ? RenderTypes.entityTranslucentCullItemTarget(atlas)
                     : (visible ? RenderTypes.entityCutoutCull(atlas) : RenderTypes.outline(atlas));

                  try {
                     ComboOneModel model = CharacterModels.combo(CharacterModels.get("road", garment + ".geo.json"));
                     submitLayer(
                        collector, model, draw, poseStack, typex, submitDepth ? CharacterOutline.depthType(atlas) : null, light, overlay, tint, outlineColor
                     );
                  } catch (IOException var42) {
                     throw new IllegalStateException("Cannot read road wardrobe " + garment, var42);
                  }
               }

               if (!portrait(state) && !CharacterOutline.renderingShadowPass()) {
                  CharacterHeadBounds.capture(state, look, poseStack, draw.pose());
                  CloverModeBones.captureBody(state, camera.pos, poseStack, draw.pose());
                  ClientEatingPose.captureHand(state, camera.pos, poseStack, draw.pose());
               }

               if (visible && !state.isSpectator && !CharacterOutline.renderingShadowPass()) {
                  CloverBookFloatRenderer.belt(state, poseStack, draw.pose(), collector, light, camera);
               }

               if (visible && tension > 0.0F) {
                  CloverAstaStrainAura.capture(state, poseStack, draw.pose(), tension);
               }

               String clip = (String)state.getRenderData(SWORD_LOCOMOTION);
               BiConsumer<Integer, String> weaponObserver = fighterWeaponObserver != null && !portrait(state) && !CharacterOutline.renderingShadowPass()
                  ? fighterWeaponObserver
                  : null;
               boolean roadWeapon = (visible || transparent)
                  && RoadFighterPresentation.submit(state, draw.pose(), poseStack, collector, light, overlay, weaponObserver);
               if (visible) {
                  WitchPresentation.props(state, draw.pose(), poseStack, collector, light, overlay);
               }

               if (visible) {
                  WardenPresentation.props(state, draw.pose(), poseStack, collector, camera, overlay);
               }

               if (!roadWeapon
                  && (visible || transparent)
                  && draw.pose().swordShown()
                  && (clip == null || !clip.startsWith("ue_melee_") && !MeleeComboChain.isClip(clip) && !clip.startsWith("ue_npc_"))) {
                  submitComboSword(draw.pose(), poseStack, collector, light, overlay);
                  if (weaponObserver != null) {
                     weaponObserver.accept(state.id, "demon_slayer_sword");
                  }

                  worldSwordSubmits++;
                  if (visible) {
                     ComboOneTrailRenderer.capture(state, camera, poseStack, draw.pose());
                  }
               }

               if (clip == null) {
                  comboBodies++;
               } else if (Minecraft.getInstance().player != null && state.id == Minecraft.getInstance().player.getId() && !portrait(state)) {
                  bodyClip = clip;
                  locomotionBodies++;
               }
            } finally {
               poseStack.popPose();
            }

            if ((swordDrawObserver != null || avatarDrawObserver != null) && !portrait(state)) {
               Minecraft mc = Minecraft.getInstance();
               if (mc.level != null) {
                  double at = (double)mc.level.getGameTime() + state.partialTick;
                  String clipx = (String)state.getRenderData(SWORD_LOCOMOTION);
                  if (avatarDrawObserver != null) {
                     avatarDrawObserver.accept(state.id, at, state.bodyRot, clipx, combo, state.partialTick, new Vec3(state.x, state.y, state.z));
                  }

                  if (swordDrawObserver != null && mc.player != null && state.id == mc.player.getId()) {
                     swordDrawObserver.accept(at, state.bodyRot, clipx, combo, state.partialTick);
                  }
               }
            }

            if (submittedLookObserver != null && look != null && !portrait(state) && !CharacterOutline.renderingShadowPass()) {
               submittedLookObserver.accept(state.id, look.appearance());
            }

            bodySubmits++;
            return true;
         }
      } else {
         return false;
      }
   }

   private static <T> void submitLayer(
      SubmitNodeCollector collector,
      Model<T> model,
      T state,
      PoseStack stack,
      @Nullable RenderType type,
      @Nullable RenderType depth,
      int light,
      int overlay,
      int tint,
      int outlineColor
   ) {
      if (type != null) {
         collector.submitModel(model, state, stack, type, light, overlay, tint, null, outlineColor, null);
      }

      if (depth != null) {
         collector.submitModel(model, state, stack, depth, light, overlay, tint, null, 0, null);
      }
   }

   public static boolean submitArticulatedHands(
      AbstractClientPlayer player, ComboOneMotion.Pose pose, @Nullable String clip, PoseStack stack, SubmitNodeCollector collector, int light, int hand
   ) {
      if (!CharacterRenderMode.get().draws) {
         return false;
      } else {
         double now = (double)player.level().getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
         float tension = AstaStrainSurface.amount(player, now);
         CharacterRenderer.CharacterLook look = worn(player.getId(), lookOf(player), 0, !(tension > 0.0F) && CharacterRenderPath.get().packed ? 1 : 0);
         ComboOneModel.Draw draw = new ComboOneModel.Draw(pose, true, 0, hand, tension);
         int fitMask = (ClientMarsEffects.tucked(player.getId()) ? 1 : 0) | ClientLuckEffects.tuckMask(player.getId());
         boolean gloved = ClientLuckEffects.glovesCoverArms(player.getId());
         if (!player.isInvisible() && !gloved && look == null) {
            PlayerModel model = (PlayerModel)Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player).getModel();
            ComboOneModel skin = CharacterModels.skin(
               model, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE), player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE)
            );
            collector.submitModel(
               skin, draw, stack, RenderTypes.entityCutoutCull(player.getSkin().body().texturePath()), light, OverlayTexture.NO_OVERLAY, -1, null, 0, null
            );
         } else if (!player.isInvisible() && !gloved && look != null) {
            for (CharacterRenderer.Layer layer : look.layers()) {
               if (layer.arms()) {
                  AstaStrainLayers.Models strain = tension > 0.0F ? AstaStrainLayers.get(look, tierVariants()[look.tier()], layer) : null;
                  ComboOneModel ordinary = strain != null ? strain.ordinary() : CharacterModels.tucked(layer.model(), fitMask);
                  collector.submitModel(ordinary, draw, stack, layer.cutout(layer.gpu()), light, OverlayTexture.NO_OVERLAY, -1, null, 0, null);
                  if (strain != null) {
                     collector.submitModel(strain.swollen(), draw, stack, layer.cutout(strain.pigment()), light, OverlayTexture.NO_OVERLAY, -1, null, 0, null);
                     strainHands++;
                  }
               }
            }
         }

         if (pose.swordShown() && (clip == null || !clip.startsWith("ue_melee_") && !MeleeComboChain.isClip(clip) && !clip.startsWith("ue_npc_"))) {
            submitComboSword(pose, stack, collector, light, OverlayTexture.NO_OVERLAY);
         }

         if (clip == null) {
            comboFirstPerson++;
         } else {
            handClip = clip;
            locomotionHands++;
         }

         if (!player.isInvisible()
            && !CharacterOutline.renderingShadowPass()
            && Minecraft.getInstance().getCameraEntity() == player
            && Minecraft.getInstance().options.getCameraType().isFirstPerson()
            && ComboOneFirstPerson.needsSleeveCapture(player)) {
            if (hand >= 0) {
               CloverModeBones.captureSleeve(stack, pose, true, now);
               Matrix4fc wrist = CloverModeBones.firstPersonArm(HumanoidArm.RIGHT, now);
               if (wrist != null) {
                  CloverMoveVfxRenderer.onRightSleeveSubmitted(collector, wrist);
               }
            }

            if (hand <= 0) {
               CloverModeBones.captureSleeve(stack, pose, false, now);
               Matrix4fc wrist = CloverModeBones.firstPersonArm(HumanoidArm.LEFT, now);
               if (wrist != null) {
                  CloverMoveVfxRenderer.onLeftSleeveSubmitted(collector, wrist);
               }
            }
         }

         if (sleeveDrawObserver != null) {
            sleeveDrawObserver.accept(clip == null ? "ue_great_sword_s2_combo_attack_01_all" : clip, pose, hand);
         }

         return true;
      }
   }

   private static void submitComboSword(ComboOneMotion.Pose pose, PoseStack stack, SubmitNodeCollector collector, int light, int overlay) {
      stack.pushPose();

      try {
         stack.scale(0.0625F, 0.0625F, 0.0625F);
         stack.mulPose(pose.swordMatrix(new Matrix4f()));
         CloverDemonSlayerModel.submit(stack, collector, light, overlay);
      } finally {
         stack.popPose();
      }
   }

   public static boolean visitStoryPortrait(CloverAppearance appearance, CharacterRenderer.StoryLayer visitor) {
      CharacterRenderer.CharacterLook look = drawable(appearance, 0, CharacterRenderPath.get().packed ? 1 : 0);
      if (look == null) {
         return false;
      } else {
         for (CharacterRenderer.Layer layer : look.layers()) {
            visitor.accept(layer.model(), layer.gpu().id(), layer.overhead());
         }

         return true;
      }
   }

   public static boolean visitAnonymousBody(CharacterRenderer.StoryLayer visitor) {
      CharacterRenderer.CharacterLook look = drawable(ClientAppearances.defaults(), 0, 0);
      if (look == null) {
         return false;
      } else {
         for (CharacterRenderer.Layer layer : look.layers()) {
            if ("body".equals(layer.id())) {
               visitor.accept(layer.model(), layer.gpu().id(), layer.overhead());
               return true;
            }
         }

         return false;
      }
   }

   public static boolean drawEcho(
      CloverAppearance appearance, ComboOneMotion.Pose pose, PoseStack stack, float tension, Function<Identifier, VertexConsumer> sheet
   ) {
      CharacterRenderer.CharacterLook look = drawable(appearance, 0, !(tension > 0.0F) && CharacterRenderPath.get().packed ? 1 : 0);
      if (look == null) {
         return false;
      } else {
         ComboOneModel.Draw draw = new ComboOneModel.Draw(pose, false, 0, 0, tension);

         for (CharacterRenderer.Layer layer : look.layers()) {
            AstaStrainLayers.Models strain = tension > 0.0F ? AstaStrainLayers.get(look, tierVariants()[look.tier()], layer) : null;
            if (strain == null && tension > 0.0F && AstaStrainLayers.pending(layer.key())) {
               return false;
            }

            ComboOneModel ordinary = strain == null ? CharacterModels.combo(layer.model()) : strain.ordinary();
            ordinary.setupAnim(draw);
            ordinary.root().render(stack, sheet.apply(layer.gpu().id()), 0, 0, -1);
            if (strain != null) {
               strain.swollen().setupAnim(draw);
               strain.swollen().root().render(stack, sheet.apply(strain.pigment().id()), 0, 0, -1);
            }
         }

         return true;
      }
   }

   public static void drawArticulated(PlayerModel model, ComboOneMotion.Pose pose, PoseStack stack, VertexConsumer out) {
      ComboOneModel combo = CharacterModels.combo(model);
      combo.setupAnim(new ComboOneModel.Draw(pose, false));
      combo.root().render(stack, out, 0, 0, -1);
   }

   private static void onRenderArm(RenderArmEvent<?> event) {
      if (CharacterRenderMode.get().draws && event.getAvatar() instanceof AbstractClientPlayer player) {
         try {
            if (ComboOneFirstPerson.drawAtArm(event, player)) {
               event.setCanceled(true);
               armSubmits++;
            }
         } catch (RuntimeException var3) {
            fail("drawing the first-person arm", var3);
         }
      }
   }

   private static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Pre event) {
      int generation = AppearanceTextures.generation();
      if (generation != seenGeneration) {
         seenGeneration = generation;
         READY.forEach(layoutx -> layoutx.forEach(Map::clear));
         FAILED.forEach(layoutx -> layoutx.forEach(Set::clear));
         NOT_PACKABLE.clear();
         SELECTED.clear();
         DRAWN.clear();
         CharacterEmblems.clear();
         AstaStrainLayers.clear();
         WORN.reloaded();
         CharacterGpuTextures.retireAll();
      }

      if (WORN.takeChanged()) {
         CharacterGpuTextures.collectRetired(WORN.values());
      }

      Set<String> released = WORN.releases(AppearanceTextures::hasTexture);
      if (!released.isEmpty()) {
         for (List<Map<CloverAppearance, CharacterRenderer.CharacterLook>> layout : READY) {
            for (Map<CloverAppearance, CharacterRenderer.CharacterLook> tier : layout) {
               tier.values().removeIf(look -> look.uses(released));
            }
         }

         AstaStrainLayers.release(released);
         CharacterGpuTextures.release(released);
      }
   }

   private static void fail(String what, Exception exception) {
      failures++;
      if (failures <= 5) {
         BlockClover.LOGGER.error("Character renderer: failed {}", what, exception);
      }
   }

   public static boolean request(CloverAppearance appearance) {
      return CharacterRenderMode.get().draws && ready(appearance, 0, CharacterRenderPath.get().packed ? 1 : 0) != null;
   }

   public static boolean isReady(CloverAppearance appearance) {
      return isReady(appearance, 0);
   }

   public static boolean isReady(CloverAppearance appearance, int tier) {
      tierVariants();
      List<Map<CloverAppearance, CharacterRenderer.CharacterLook>> layout = READY.get(CharacterRenderPath.get().packed ? 1 : 0);
      return tier >= 0 && tier < layout.size() && layout.get(tier).containsKey(appearance);
   }

   @Nullable
   public static Boolean isPacked(CloverAppearance appearance, int tier) {
      tierVariants();
      List<Map<CloverAppearance, CharacterRenderer.CharacterLook>> layout = READY.get(CharacterRenderPath.get().packed ? 1 : 0);
      CharacterRenderer.CharacterLook look = tier >= 0 && tier < layout.size() ? layout.get(tier).get(appearance) : null;
      return look == null ? null : look.packed();
   }

   public static int selectedTier(int entityId) {
      return SELECTED.get(entityId);
   }

   public static int drawnTier(int entityId) {
      return DRAWN.get(entityId);
   }

   public static double cloakTip(int entityId) {
      return CloakStates.tip(entityId);
   }

   public static long tierChanges() {
      return tierChanges;
   }

   public static double[] switchDistances() {
      return (double[])switches.clone();
   }

   public static CharacterRenderer.Stats stats() {
      int ready = 0;

      for (List<Map<CloverAppearance, CharacterRenderer.CharacterLook>> layout : READY) {
         for (Map<CloverAppearance, CharacterRenderer.CharacterLook> tier : layout) {
            ready += tier.size();
         }
      }

      return new CharacterRenderer.Stats(
         ready,
         CharacterModels.size(),
         CharacterGpuTextures.count(),
         CharacterGpuTextures.bytes(),
         bodySubmits,
         armSubmits,
         failures,
         CharacterOutline.passes(),
         CharacterOutline.disabled(),
         CharacterGpuTextures.packedCount(),
         CharacterGpuTextures.packedBytes(),
         CharacterOutline.batchedDepthDraws()
      );
   }

   static {
      SELECTED.defaultReturnValue(-1);
      DRAWN.defaultReturnValue(-1);
   }

   public interface AvatarDrawObserver {
      void accept(int var1, double var2, float var4, @Nullable String var5, @Nullable ComboOneMotion.Pose var6, float var7, Vec3 var8);
   }

   public record CharacterLook(
      CloverAppearance appearance,
      int tier,
      List<CharacterRenderer.Layer> layers,
      List<CharacterRenderer.Layer> translucentLayers,
      List<String> sources,
      long gpuBytes,
      boolean packed
   ) {
      @Nullable
      CloakMotion.Fit cloak() {
         for (int i = 0; i < this.layers.size(); i++) {
            if (this.layers.get(i).model() instanceof CloakModel model && model.fit() != null) {
               return model.fit();
            }
         }

         return null;
      }

      boolean uses(Set<String> keys) {
         for (String source : this.sources) {
            if (keys.contains(source)) {
               return true;
            }
         }

         return false;
      }
   }

   private record HeldPose(ComboOneMotion.Pose bones, @Nullable double[] cloth, float yaw, float age) {
   }

   record Layer(
      String id,
      String key,
      PlayerModel model,
      CharacterGpuTextures.Gpu gpu,
      int slot,
      boolean arms,
      @Nullable CharacterEmblems.Plane plane,
      List<CharacterGpuTextures.Gpu> levels,
      boolean overhead,
      @Nullable CharacterGpuTextures.Gpu scriptGlow
   ) {
      private boolean ownLight() {
         return this.overhead && !CharacterOutline.packInUse() && PortraitLighting.available();
      }

      RenderType cutout(CharacterGpuTextures.Gpu gpu) {
         return this.ownLight() ? PortraitLighting.cutout(gpu) : gpu.cutout();
      }

      RenderType outlineSurface(CharacterGpuTextures.Gpu gpu) {
         return this.ownLight() ? CharacterOutline.surfaceType(gpu.id(), true) : gpu.depth();
      }

      RenderType translucent(CharacterGpuTextures.Gpu gpu) {
         return this.ownLight() ? PortraitLighting.translucent(gpu, this.slot) : (this.slot < 0 ? gpu.translucent() : gpu.layerTranslucent().get(this.slot));
      }
   }

   public record LocomotionDraws(String bodyClip, long bodies, String handClip, long hands) {
   }

   public interface SleeveDrawObserver {
      void accept(String var1, ComboOneMotion.Pose var2, int var3);
   }

   public record Stats(
      int readyLooks,
      int models,
      int gpuTextures,
      long gpuBytes,
      long bodySubmits,
      long armSubmits,
      int failures,
      long outlinePasses,
      boolean outlineOff,
      int packedTextures,
      long packedBytes,
      long batchedDepthDraws
   ) {
   }

   @FunctionalInterface
   public interface StoryLayer {
      void accept(PlayerModel var1, Identifier var2, boolean var3);
   }

   public interface SwordDrawObserver {
      void accept(double var1, float var3, @Nullable String var4, @Nullable ComboOneMotion.Pose var5, float var6);
   }
}
