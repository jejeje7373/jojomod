package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.magic.ClientCasterRide;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMagnaDash;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.HitShapes;
import com.blockclover.combat.TellShape;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverModeClock;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverSampledPaths;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.motion.NoelleNestSplash;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.network.ModeStatePayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillTrees;
import com.blockclover.worldevent.WitchFlight;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class CloverMoveVfxRenderer implements CloverVfxSource.Sink {
   public static final int MAX_LIVE = 2048;
   public static final int MAX_QUADS = 32768;
   public static final double FP_NEAR = 3.0;
   private static final int NEAR_FADE = 8;
   private static final double BONES_FRESH = 1.0;
   private static final CloverModeClock.Kind[] KINDS = new CloverModeClock.Kind[]{
      CloverModeClock.Kind.ONSET, CloverModeClock.Kind.HELD, CloverModeClock.Kind.END
   };
   private static final int FOLLOW = 3;
   private static final int BOOK = 4;
   private static final int FP_FLOATS = 20;
   public static final double THIN_FROM = 48.0;
   private static final int FLOATS_PER_VERTEX = CloverVfxPipelines.VERTEX_BYTES / 4;
   private static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 4;
   private static final double DEG = Math.PI / 180.0;
   private static final double[] CORNER_X = new double[]{-0.5, 0.5, 0.5, -0.5};
   private static final double[] CORNER_Y = new double[]{0.5, 0.5, -0.5, -0.5};
   static final CloverMoveVfxRenderer INSTANCE = new CloverMoveVfxRenderer();
   private static final long SHEET_UPLOAD_BUDGET_NANOS = 1200000L;
   private final Map<String, CloverVfxMove> moves = new HashMap<>();
   private final Map<String, CloverMoveDef> defs = new HashMap<>();
   private final Map<String, List<List<String>>> moveLayerSkills = new HashMap<>();
   private final Map<String, Set<String>> gatedSkillNodesByBook = new HashMap<>();
   private final Map<String, Integer> worldSkillQuads = new HashMap<>();
   private final Map<String, Integer> handSkillQuads = new HashMap<>();
   private long handSkillQuadsFrame = Long.MIN_VALUE;
   private final Map<CloverVfxMove.Tex, CloverMoveVfxRenderer.Bucket> buckets = new IdentityHashMap<>();
   @Nullable
   private CloverMoveVfxRenderer.Bucket heathOutline;
   private final List<CloverMoveVfxRenderer.Bucket> order = new ArrayList<>();
   private final List<CloverMoveVfxRenderer.Bucket> touched = new ArrayList<>();
   private List<Identifier> sheetIds = List.of();
   private final Set<Identifier> uploadedSheets = ConcurrentHashMap.newKeySet();
   @Nullable
   private CloverMoveVfxRenderer.SheetWarmup sheetWarmup;
   private final Map<CloverVfxMove, GpuTexture> palettes = new IdentityHashMap<>();
   private final Map<CloverVfxMove, GpuTextureView> paletteViews = new IdentityHashMap<>();
   private final CloverVfxGround ground = new CloverVfxGround();
   private final CloverVfxGround terrain = new CloverVfxGround(false, true);
   private final CloverVfxGround waterGround = new CloverVfxGround(true);
   private final CloverVfxGlow glow = new CloverVfxGlow();
   @Nullable
   private MappableRingBuffer vertices;
   private int vertexCapacityQuads;
   @Nullable
   private MappableRingBuffer viewProj;
   private static final int MAX_CUTS = 8;
   private static final int VFX_UNIFORM_BYTES = 896;
   private final Set<Long> drawnSkillLayers = new HashSet<>();
   private final Set<CloverMoveVfxRenderer.CueDraw> auditCueDraws = "skill_two_player".equals(System.getProperty("blockclover.clientAuditScenario"))
      ? new HashSet<>()
      : null;
   private long duplicateCueDraws;
   private final CloverSkillCueRenderer skillCues = new CloverSkillCueRenderer();
   private final float[] cuts = new float[64];
   private int cutCount;
   private int cutSlot;
   private boolean cutModelsOnly;
   @Nullable
   private CloverVfxLook castLook;
   private double pixelScale = 1.0;
   private final float[] smokeDoors = new float[128];
   private int doorCount;
   private int doorSlot;
   private boolean sheetsWarm;
   private boolean disabled;
   @Nullable
   private CloverActiveCasts.Cast cast;
   private final Matrix4d labToCam = new Matrix4d();
   private final Matrix4d labRot = new Matrix4d();
   private double effectScale = 1.0;
   private final Matrix4d holder = new Matrix4d();
   private final Vector3d p = new Vector3d();
   private final Vector3d r = new Vector3d();
   private final Vector3d u = new Vector3d();
   private final Vector3d t = new Vector3d();
   private final Vector3d camRight = new Vector3d();
   private final Vector3d camUp = new Vector3d();
   private final Vector3d camForward = new Vector3d();
   private double projY = 1.0;
   private final double[] corners = new double[12];
   private final double[] st = new double[8];
   private final Matrix4f matrix = new Matrix4f();
   private boolean firstPersonCamera;
   private boolean firstPerson;
   private boolean isCaster;
   private boolean inRecipientEyes;
   private boolean inSkillCue;
   private double cueGroundBase;
   @Nullable
   private String currentCueKind;
   @Nullable
   private SkillBuild currentCastBuild;
   private double castTick;
   private double hintRecipientEyeFade;
   private boolean hintInRecipientEyes;
   private final Matrix4f wornScratch = new Matrix4f();
   private double keep;
   private int live;
   private int liveCap;
   private int totalQuads;
   private double flash;
   private double flashScale;
   private int flashViewerId;
   private long flashGameTime;
   private final Vector3d flashEye = new Vector3d();
   private final Vector3d camera = new Vector3d();
   @Nullable
   private CloverMoveVfxRenderer.Bucket modelBucket;
   private boolean drapeWater;
   private boolean drapeCells;
   private final double[] cellXyz = new double[12];
   private final double[] cellUv = new double[8];
   private final double[] drapeAt = new double[3];
   private static final int DRAPE_RESAMPLE_TICKS = 20;
   private final Map<CloverMoveVfxRenderer.DrapeKey, CloverMoveVfxRenderer.Drape> drapes = new HashMap<>();
   private int drapeLayer;
   private int drapeFace;
   private final float[] look = new float[13];
   private final CloverVfxModels.QuadSink modelSink = this::modelQuad;
   private final Map<Integer, CloverMoveVfxRenderer.ModeRun> runs = new HashMap<>();
   private final List<Integer> modeIds = new ArrayList<>();
   private final List<CloverMoveVfxRenderer.Bucket> drawOrder = new ArrayList<>();
   private final List<CloverMoveVfxRenderer.Bucket> blended = new ArrayList<>();
   private final Matrix4d partMatrix = new Matrix4d();
   @Nullable
   private CloverModeBones.Bones bones;
   private boolean inMode;
   private boolean wornHidden;
   private final Map<Integer, CloverActiveCasts.Cast> landings = new HashMap<>();
   private final List<CloverMoveVfxRenderer.HandLayer> handLayers = new ArrayList<>();
   private final List<CloverMoveVfxRenderer.HandLayer> offhandLayers = new ArrayList<>();
   private long handStamp = Long.MIN_VALUE;
   private long offhandStamp = Long.MIN_VALUE;
   private boolean handDrawnThisPass;
   private boolean offhandDrawnThisPass;
   private boolean fpDrawnThisPass;
   private final List<CloverMoveVfxRenderer.FpHaloBatch> fpHaloBatches = new ArrayList<>();
   private long fpHaloPassFrame = Long.MIN_VALUE;
   private int fpMaskTotalQuads;
   private boolean fpCollectHalo;
   private double fpHaloDistSum;
   private int fpHaloDistCount;
   @Nullable
   private CloverMoveDef.Halo fpActiveHalo;
   private long fpActiveHaloStamp = Long.MIN_VALUE;
   @Nullable
   private GpuBuffer uploadedFpVb;
   @Nullable
   private GpuBuffer uploadedFpUbo;
   private final Map<Identifier, Integer> submittedHandQuads = new HashMap<>();
   private long submittedHandQuadsFrame = Long.MIN_VALUE;
   private boolean glowing;
   private boolean glowCap;
   private boolean castGlowCap;
   private double dim;
   private double dimIntensity;
   private double dimNear;
   private double dimFar;
   private double dimX;
   private double dimY;
   private double dimZ;
   private boolean awakeningLight;
   @Nullable
   private CloverMoveDef.Halo halo;
   private double haloX;
   private double haloY;
   private double haloZ;
   private int haloCount;
   private long frameCount;
   @Nullable
   private CloverVfxMove.Layer fpLayer;
   @Nullable
   private CloverVfxMove.Tex fpTex;
   @Nullable
   private String fpMoveId;
   private int fpLayerIndex = -1;
   @Nullable
   private String fpCueKind;
   @Nullable
   private SkillBuild fpBuild;
   private int fpFrame;
   private final double[] fpRot = new double[3];
   private double fpScale;
   @Nullable
   private String fpClip;
   private double fpClipTime;
   private long fpStamp = Long.MIN_VALUE;
   private boolean fpFarFaces;
   private long submittedOffhandFrame = Long.MIN_VALUE;
   private int submittedOffhandQuads;
   @Nullable
   private CloverVfxMove.Tex submittedOffhandSheet;
   private float[] fpData = new float[320];
   private int fpQuads;
   @Nullable
   private CloverMoveDef.Halo fpHalo;
   private final float[] fpLook = new float[13];
   private float[] fpMask = new float[FLOATS_PER_QUAD * 16];
   private double fpHaloDistance = 0.6;
   private final Matrix4f handView = new Matrix4f();
   private final Matrix4f handViewProj = new Matrix4f();
   private final Vector3f handPoint = new Vector3f();
   private static final Matrix4fc HAND_DEPTH_BIAS = new Matrix4f().translation(0.0F, 0.0F, 2.0E-5F);
   @Nullable
   private MappableRingBuffer fpMaskVertices;
   @Nullable
   private MappableRingBuffer fpMaskMatrix;
   private int fpMaskCapacity;
   private final CloverVfxModels.QuadSink fpSink = this::fpQuad;
   private final Map<Identifier, RenderType> fpTypes = new HashMap<>();
   private final PoseStack fpStack = new PoseStack();
   private boolean pack;
   private static boolean qaHidden;
   private static boolean qaExactTick;
   private long handEvents;
   private long handSubmits;
   private static final Comparator<CloverMoveVfxRenderer.Bucket> FAR_FIRST = (a, b) -> Double.compare(b.depth, a.depth);
   private int nextModelFrame;
   private double modelFrameMix;

   public static double groundAt(double x, double z, double hintY) {
      return INSTANCE.waterGround.at(x, z, hintY);
   }

   public static double terrainAt(double x, double z, double hintY) {
      return INSTANCE.terrain.at(x, z, hintY);
   }

   public static double solidGroundAt(double x, double z, double hintY) {
      return INSTANCE.ground.at(x, z, hintY);
   }

   public static CloverMagnaScorchPayload magnaImpactForAudit() {
      return CloverMagnaProjectileSource.lastAuditImpact;
   }

   public static long duplicateCueDrawsForAudit() {
      return INSTANCE.duplicateCueDraws;
   }

   public static boolean sheetsWarmForAudit() {
      return INSTANCE.sheetsWarm;
   }

   public static void qaExactTick(boolean enabled) {
      qaExactTick = enabled;
   }

   private static float vfxPartial(float partial) {
      return qaExactTick ? 0.0F : partial;
   }

   private CloverMoveVfxRenderer() {
   }

   public static boolean needsFirstPersonSleeve() {
      return INSTANCE.skillCues.needsFirstPersonSleeve();
   }

   public static void beginHandPass() {
      INSTANCE.handDrawnThisPass = false;
      INSTANCE.offhandDrawnThisPass = false;
      INSTANCE.fpDrawnThisPass = false;
      if (INSTANCE.fpHaloPassFrame != INSTANCE.frameCount) {
         INSTANCE.fpHaloPassFrame = INSTANCE.frameCount;
         INSTANCE.fpHaloBatches.clear();
         INSTANCE.fpMaskTotalQuads = 0;
         INSTANCE.fpHaloDistSum = 0.0;
         INSTANCE.fpHaloDistCount = 0;
      }
   }

   static void clearSkillCues() {
      INSTANCE.skillCues.clear();
   }

   @Nullable
   public static CloverVfxMove move(String id) {
      return INSTANCE.moves.get(id);
   }

   @Nullable
   public static CloverMoveDef def(String id) {
      return INSTANCE.defs.get(id);
   }

   void reload(final ResourceManager manager) {
      CloverActiveCasts.clear();
      this.free();
      this.releaseSheets();
      this.moves.clear();
      this.defs.clear();
      this.moveLayerSkills.clear();
      this.gatedSkillNodesByBook.clear();
      this.buckets.clear();

      for (Entry<Identifier, Resource> e : manager.listResources("moves", id -> id.getPath().endsWith(".json")).entrySet()) {
         Identifier id = e.getKey();
         if ("blockclover".equals(id.getNamespace())) {
            try {
               final JsonObject json = read(e.getValue());
               String moveId = json.get("id").getAsString();
               if (moveId.startsWith("sekke_") || moveId.startsWith("mars_")) {
                  CloverSampledPaths.preload(moveId);
               }

               CloverMoveDef def = CloverMoveDef.parse(json);
               CloverVfxMove move = CloverVfxMove.parse(
                  json,
                  new CloverVfxMove.Files() {
                     {
                        Objects.requireNonNull(CloverMoveVfxRenderer.this);
                     }

                     @Nullable
                     @Override
                     public JsonObject geo(String file) {
                        JsonObject poly = CloverMoveVfxRenderer.readOptional(
                           manager, BlockClover.id("vfx_models/moves/" + CloverVfxMove.folder(json, file) + "/" + file)
                        );
                        return poly != null
                           ? poly
                           : CloverMoveVfxRenderer.readOptional(
                              manager, BlockClover.id("geckolib/models/moves/" + CloverVfxMove.folder(json, file) + "/" + file)
                           );
                     }

                     @Nullable
                     @Override
                     public JsonObject animation(String file) {
                        return CloverMoveVfxRenderer.readOptional(
                           manager, BlockClover.id("geckolib/animations/moves/" + CloverVfxMove.folder(json, file) + "/" + file)
                        );
                     }
                  }
               );
               this.moves.put(moveId, move);
               this.defs.put(moveId, def);
               String activeMoveNode = SkillTrees.nodeOfMove(moveId);
               List<List<String>> perLayer = new ArrayList<>(def.layers().size());

               for (CloverMoveDef.Layer l : def.layers()) {
                  if ("bookAura".equals(l.kind())) {
                     perLayer.add(List.of());
                  } else {
                     LinkedHashSet<String> ids = new LinkedHashSet<>(l.skill());
                     if (l.hiltCheck() != null && !l.hiltCheck().isEmpty()) {
                        ids.add(l.hiltCheck());
                     }

                     if (ids.isEmpty() && activeMoveNode != null) {
                        ids.add(activeMoveNode);
                     }

                     List<String> list = ids.isEmpty() ? List.of() : List.copyOf(ids);
                     perLayer.add(list);
                     if (!list.isEmpty()) {
                        this.gatedSkillNodesByBook.computeIfAbsent(def.book(), ignored -> new HashSet<>()).addAll(list);
                     }
                  }
               }

               this.moveLayerSkills.put(moveId, perLayer);

               for (CloverVfxMove.Tex tex : move.textures()) {
                  this.buckets.put(tex, new CloverMoveVfxRenderer.Bucket(move, tex));
               }
            } catch (IOException | RuntimeException var15) {
               BlockClover.LOGGER.error("Move VFX: could not read {}", id, var15);
            }
         }
      }

      this.order.clear();
      this.order.addAll(this.buckets.values());
      this.touched.clear();
      LinkedHashSet<Identifier> distinctSheets = new LinkedHashSet<>(this.order.size());

      for (CloverMoveVfxRenderer.Bucket b : this.order) {
         distinctSheets.add(b.tex.sheet());
      }

      this.sheetIds = List.copyOf(distinctSheets);
      LinkedHashSet<String> takeIds = new LinkedHashSet<>();

      for (CloverMoveDef def : this.defs.values()) {
         CloverUnrealMove.Spec unreal = def.unreal();
         if (unreal != null) {
            for (CloverUnrealMove.Clip clip : unreal.clips()) {
               takeIds.add(clip.id());
            }

            if (unreal.left() != null) {
               for (CloverUnrealMove.Clip clip : unreal.left()) {
                  takeIds.add(clip.id());
               }
            }

            if ("magna_cinder_step".equals(def.id())) {
               takeIds.addAll(ClientMagnaDash.TAKES);
            }
         }
      }

      if (!takeIds.isEmpty()) {
         List<String> toPreload = List.copyOf(takeIds);
         Util.backgroundExecutor().execute(() -> {
            for (String takeId : toPreload) {
               try {
                  CloverUnrealMove.Take.of(takeId);
               } catch (RuntimeException var4x) {
               }
            }
         });
      }

      this.skillCues.reload(this.defs, this.moves);
      BlockClover.LOGGER.info("Move VFX: {} moves, {} texture sheets", this.moves.size(), this.order.size());
   }

   private static JsonObject read(Resource resource) throws IOException {
      JsonObject var2;
      try (Reader reader = resource.openAsReader()) {
         var2 = JsonParser.parseReader(reader).getAsJsonObject();
      }

      return var2;
   }

   @Nullable
   private static JsonObject readOptional(ResourceManager manager, Identifier id) {
      try {
         Optional<Resource> resource = manager.getResource(id);
         return resource.isPresent() ? read(resource.get()) : null;
      } catch (IOException | RuntimeException var3) {
         BlockClover.LOGGER.warn("Move VFX: could not read {}", id, var3);
         return null;
      }
   }

   static int safeEntityId(@Nullable Entity entity) {
      if (entity == null) {
         return Integer.MIN_VALUE;
      } else {
         try {
            return entity.getId();
         } catch (IllegalStateException var2) {
            return Integer.MIN_VALUE;
         }
      }
   }

   void onAfterLevel(AfterLevel event) {
      this.flash = 0.0;
      this.dim = 0.0;
      this.frameCount++;
      if (!this.drapes.isEmpty()) {
         this.drapes.values().removeIf(d -> d.seenFrame < this.frameCount - 1L);
      }

      this.pack = CharacterOutline.shaderPackInUse();
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (!this.disabled && level != null && !this.sheetsWarm) {
         this.pumpWarmSheets(mc);
      }

      if (mc.player != null) {
         CloverMagnaEffects.observe(mc.player);
      }

      if (mc.player != null) {
         CloverNoelleEffects.observe(mc.player);
      }

      Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);
      int localId = safeEntityId(viewer);
      double partialNow = vfxPartial(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
      if (level != null) {
         ClientLuckEffects.reconcile(level, level.getGameTime() + partialNow);
         ClientMarsEffects.reconcile(level, CloverEffectClock.now());
      }

      boolean hasSkillCues = !this.disabled && level != null && this.skillCues.observe(level, level.getGameTime() + partialNow, localId);
      if (!this.disabled
         && level != null
         && (
            hasSkillCues
               || !CloverActiveCasts.isEmpty()
               || !CloverSlamLandings.active().isEmpty()
               || CloverMarsWorldVisuals.active()
               || CloverLuckWorldVisuals.active()
               || CloverMagnaEffects.active()
               || CloverNoelleEffects.active()
               || CloverClashEffects.active()
               || CloverReturnedSpellEffects.active()
               || CloverPhaseArenas.active()
               || !ClientModes.isEmpty()
               || !ClientCombos.isEmpty()
         )) {
         try {
            long gameTime = level.getGameTime();
            CloverSlamLandings.sweep(gameTime);
            CloverActiveCasts.sweep(gameTime);
            CloverActiveCasts.follow();
            CameraRenderState cam = event.getLevelRenderState().cameraRenderState;
            this.camera.set(cam.pos.x, cam.pos.y, cam.pos.z);
            Matrix4fc view = event.getModelViewMatrix();
            this.camRight.set(view.m00(), view.m10(), view.m20());
            this.camUp.set(view.m01(), view.m11(), view.m21());
            this.camForward.set(-view.m02(), -view.m12(), -view.m22());
            this.projY = Math.abs(cam.projectionMatrix.m11());
            double partial = partialNow;

            double setting = switch ((ParticleStatus)mc.options.particles().get()) {
               case ALL -> 1.0;
               case DECREASED -> 0.5;
               case MINIMAL -> 0.25;
               default -> throw new MatchException(null, null);
            };
            this.liveCap = (int)(2048.0 * setting);
            this.flashScale = CloverScreenFlash.scale();
            this.flashViewerId = safeEntityId(mc.player);
            this.flashGameTime = gameTime;
            if (mc.player == null) {
               this.flashEye.set(this.camera);
            } else {
               Vec3 eye = mc.player.getEyePosition((float)partialNow);
               this.flashEye.set(eye.x, eye.y, eye.z);
            }

            this.firstPersonCamera = mc.options.getCameraType().isFirstPerson() && viewer != null;
            this.resetBuckets();
            this.live = 0;
            this.totalQuads = 0;
            this.worldSkillQuads.clear();
            this.doorCount = 0;
            this.cutCount = 0;
            this.drawnSkillLayers.clear();
            if (this.auditCueDraws != null) {
               this.auditCueDraws.clear();
            }

            this.glowing = false;
            this.glowCap = false;
            this.halo = null;
            this.haloX = this.haloY = this.haloZ = 0.0;
            this.haloCount = 0;
            this.ground.beginFrame(level);
            this.terrain.beginFrame(level);
            this.waterGround.beginFrame(level);

            for (CloverActiveCasts.Cast c : CloverActiveCasts.all()) {
               double tick = c.tick(gameTime, partial);
               if (!(tick < 0.0)) {
                  this.isCaster = c.entityId() == localId;
                  this.firstPerson = this.firstPersonCamera && this.isCaster;
                  this.inRecipientEyes = struckTarget(c, localId, mc);
                  this.castTick = tick;
                  if (c.source() instanceof CloverHeathSource heath) {
                     c = heath.place(c, level, (float)partial);
                  }

                  if (c.source() instanceof CloverNoelleEffects.Surface water) {
                     c = water.placed(c, level, tick, (float)partial);
                     if (c == null) {
                        continue;
                     }
                  }

                  CloverSwordAbility sword = CloverSwordAbility.of(c.move().id());
                  if (sword != null) {
                     this.inMode = true;
                     this.bones = posed(c.entityId(), gameTime + partial);
                     if (!sword.kind().equals("slam")) {
                        c = this.landed(c, sword, tick, level);
                     }
                  }

                  this.begin(c, setting);
                  c.source().evaluate(tick, this);
                  if (c.source() instanceof CloverHeathSource heath) {
                     heath.warnings(tick, this);
                  }

                  if (c.source() instanceof CloverDashContacts dash) {
                     int before = this.live;
                     dash.drawContacts(c, tick, this);
                     CloverDashContacts.submitted(this.live - before);
                  }

                  this.inMode = false;
                  this.bones = null;
               }
            }

            for (CloverSlamLandings.Landing landing : CloverSlamLandings.active()) {
               CloverActiveCasts.Cast cx = landing.cast();
               this.isCaster = cx.entityId() == localId;
               this.firstPerson = this.firstPersonCamera && this.isCaster;
               this.inRecipientEyes = false;
               this.castTick = landing.moveTick(gameTime + partial);
               this.begin(cx, setting);
               cx.source().evaluate(this.castTick, this);
            }

            CloverMarsWorldVisuals.draw(level, CloverEffectClock.now(), (effect, tick) -> {
               this.isCaster = effect.entityId() == localId;
               this.firstPerson = this.firstPersonCamera && this.isCaster;
               this.inRecipientEyes = false;
               this.castTick = tick;
               boolean armor = effect.move().id().equals("mars_nemean_armor");
               this.inMode = this.firstPerson && armor;
               this.bones = armor ? posed(effect.entityId(), gameTime + partial) : null;
               this.begin(effect, setting);
               effect.source().evaluate(tick, this);
               this.inMode = false;
               this.bones = null;
            });
            CloverLuckWorldVisuals.draw(level, gameTime + partial, (effect, tick) -> {
               this.isCaster = effect.entityId() == localId;
               this.firstPerson = this.firstPersonCamera && this.isCaster;
               this.inRecipientEyes = false;
               this.castTick = tick;
               String mid = effect.move().id();
               boolean equip = mid.equals("luck_thunder_god_gloves") || mid.equals("luck_thunder_god_boots");
               this.inMode = equip;
               this.bones = equip ? posed(effect.entityId(), gameTime + partial) : null;
               this.begin(effect, setting);
               effect.source().evaluate(tick, this);
               this.inMode = false;
               this.bones = null;
            });
            CloverMagnaEffects.draw(level, gameTime, partial, (effect, age) -> {
               this.isCaster = effect.entityId() == localId;
               this.firstPerson = this.firstPersonCamera && this.isCaster;
               this.inRecipientEyes = false;
               this.castTick = age;
               this.begin(effect, setting);
               effect.source().evaluate(age, this);
            });
            CloverNoelleEffects.draw(level, gameTime, partial, (effect, age) -> {
               this.isCaster = effect.entityId() == localId;
               this.firstPerson = this.firstPersonCamera && this.isCaster;
               this.inRecipientEyes = false;
               this.castTick = age;
               this.begin(effect, setting);
               effect.source().evaluate(age, this);
            });
            CloverClashEffects.draw(gameTime, partial, (effect, age) -> {
               this.isCaster = false;
               this.firstPerson = false;
               this.inRecipientEyes = false;
               this.castTick = age;
               this.begin(effect, setting);
               effect.source().evaluate(age, this);
            });
            CloverReturnedSpellEffects.draw(gameTime, partial, (effect, age) -> {
               this.isCaster = false;
               this.firstPerson = false;
               this.inRecipientEyes = false;
               this.castTick = age;
               this.begin(effect, setting);
               effect.source().evaluate(age, this);
            });
            this.modes(gameTime + partial, setting, this.firstPersonCamera, localId);
            CloverPhaseArenas.draw(gameTime + partial, this.camera, effect -> {
               this.isCaster = false;
               this.firstPerson = false;
               this.inRecipientEyes = false;
               this.castTick = 0.0;
               this.begin(effect, setting);
               effect.source().evaluate(0.0, this);
            }, this::dim);
            this.combos(gameTime + partial, setting, this.firstPersonCamera, localId);
            if (hasSkillCues) {
               this.skillCues
                  .draw(
                     level,
                     gameTime + partial,
                     (float)partial,
                     this.firstPersonCamera,
                     localId,
                     this.camera,
                     this.camRight,
                     this.camUp,
                     this.camForward,
                     Math.max(0, this.liveCap - this.live),
                     (casterId, move, layerIndex) -> this.drawnSkillLayers.contains(skillLayerKey(casterId, move.id(), layerIndex)),
                     (casterId, move, layer, span, state, recipientEyes, nowTicks) -> {
                        this.isCaster = casterId == localId;
                        this.firstPerson = this.firstPersonCamera && this.isCaster;
                        this.inRecipientEyes = recipientEyes;
                        if (this.auditCueDraws != null && state.count() > 0) {
                           CloverMoveVfxRenderer.CueDraw draw = new CloverMoveVfxRenderer.CueDraw(
                              casterId, move.id(), layer.index(), span.cue().id(), span.cue().kind(), span.cue().from()
                           );
                           if (!this.auditCueDraws.add(draw) || this.drawnSkillLayers.contains(skillLayerKey(casterId, move.id(), layer.index()))) {
                              this.duplicateCueDraws++;
                           }
                        }

                        this.inSkillCue = true;
                        this.castTick = nowTicks - span.since();
                        this.bones = posed(span.cue().id(), nowTicks);
                        Vec3 refPos = span.cue().pos();
                        boolean cueFixed = "true".equalsIgnoreCase(span.cue().text("fixed", "")) || "1".equals(span.cue().text("fixed", ""));
                        Entity cueSubject = cueFixed ? null : level.getEntity(span.cue().id());
                        if (cueSubject != null) {
                           refPos = cueSubject.getPosition((float)partial);
                        } else if (refPos.lengthSqr() < 1.0E-6) {
                           Entity casterEnt = level.getEntity(casterId);
                           refPos = casterEnt != null ? casterEnt.getPosition((float)partial) : new Vec3(this.camera.x, this.camera.y, this.camera.z);
                        }

                        this.currentCueKind = span.cue().kind();
                        this.currentCastBuild = ClientSkills.ofPlayer(casterId);
                        this.beginSkillCue(
                           new CloverActiveCasts.Cast(casterId, move, null, span.since(), 0.0, 0.0, 0.0, 180.0F), setting, refPos.x, refPos.y, refPos.z
                        );
                        this.viewerHint(
                           CloverNoelleEffects.skillEyeFade(
                              move.id(), layer.id(), span.cue(), casterId, localId, this.firstPersonCamera, state.recipientEyeFade()
                           ),
                           recipientEyes
                        );
                        CloverMoveCoreVfxSource.walkOne(state, layer.index(), this);
                        this.hintRecipientEyeFade = 0.0;
                        this.hintInRecipientEyes = false;
                        this.inSkillCue = false;
                        this.inRecipientEyes = false;
                        this.currentCueKind = null;
                        this.currentCastBuild = null;
                        this.bones = null;
                        return state.count();
                     }
                  );
            }

            this.cast = null;
            this.bones = null;
            this.inMode = false;
            this.inSkillCue = false;
            this.inRecipientEyes = false;
            this.currentCueKind = null;
            this.currentCastBuild = null;
            this.hintRecipientEyeFade = 0.0;
            this.hintInRecipientEyes = false;
            CloverScreenFlash.setWeight(this.flash);
            if (qaHidden) {
               this.glow.idleFrame();
               return;
            }

            if (this.dim > 0.0) {
               CloverVfxHalo.INSTANCE.dim(this.dimIntensity, this.dimNear, this.dimFar, new Vec3(this.dimX, this.dimY, this.dimZ), this.awakeningLight);
            }

            if (this.fpActiveHalo != null && this.fpActiveHaloStamp == this.frameCount && !this.pack) {
               RenderTarget main = mc.gameRenderer.mainRenderTarget();
               this.handView.set(view);
               this.handViewProj
                  .setPerspective(
                     cam.hudFov * (float) (Math.PI / 180.0),
                     (float)main.width / Math.max(1, main.height),
                     100.0F,
                     0.05F,
                     RenderSystem.getDevice().getDeviceInfo().isZZeroToOne()
                  )
                  .mul(view)
                  .mulLocal(HAND_DEPTH_BIAS);
               if (this.haloCount == 0) {
                  CloverVfxHalo.INSTANCE.begin(this.fpActiveHalo, 1.0 / Math.tan(cam.hudFov * (Math.PI / 180.0) / 2.0), this.fpHaloDistance);
               }
            }

            if (this.totalQuads != 0) {
               this.draw(mc, cam, view);
               return;
            }

            this.glow.idleFrame();
         } catch (RuntimeException var27) {
            this.disabled = true;
            this.cast = null;
            CloverScreenFlash.setWeight(0.0);
            BlockClover.LOGGER.error("Move VFX: drawing failed; move effects are off for this session", var27);
            return;
         } finally {
            this.ground.release();
            this.terrain.release();
            this.waterGround.release();
         }
      } else {
         CloverScreenFlash.setWeight(0.0);
         this.glow.idleFrame();
         this.resetBuckets();
         this.totalQuads = 0;
         this.live = 0;
         this.worldSkillQuads.clear();
         if (!this.runs.isEmpty()) {
            this.runs.clear();
         }
      }
   }

   private void begin(CloverActiveCasts.Cast c, double setting) {
      this.cast = c;
      CloverMoveDef capDef = this.defs.get(c.move().id());
      this.castGlowCap = capDef != null && capDef.halo() != null && capDef.halo().cap();
      if (!this.inSkillCue) {
         this.currentCueKind = null;
         this.currentCastBuild = resolveCastBuild(c);
      }

      this.heathOutline = null;
      this.doorSlot = 0;
      double angle = (180.0 - c.yaw()) * (Math.PI / 180.0);
      this.labRot.identity().rotateY(angle);
      this.labToCam.translation(c.x() - this.camera.x, c.groundY() - this.camera.y, c.z() - this.camera.z).rotateY(angle);
      this.castLook = c.source() instanceof CloverVfxLook l ? l : null;
      this.effectScale = this.castLook == null ? 1.0 : this.castLook.scale();
      this.pixelScale = c.source() instanceof CloverNoelleEffects.Surface ? this.effectScale : 1.0;
      if (this.effectScale != 1.0) {
         double[] pivot = this.castLook.pivot();
         if (pivot != null) {
            this.labToCam.translate(pivot[0], pivot[1], pivot[2]);
         }

         this.labToCam.scale(this.effectScale);
         if (pivot != null) {
            this.labToCam.translate(-pivot[0], -pivot[1], -pivot[2]);
         }

         this.labRot.scale(this.effectScale);
      }

      float[] cut = this.castLook == null ? null : this.castLook.cut();
      this.cutSlot = 0;
      if (cut != null && this.cutCount < 8) {
         int o = 8 * this.cutCount;
         System.arraycopy(cut, 0, this.cuts, o, 8);
         if (cut[7] == -1.0F) {
            this.cuts[o + 3] = this.cuts[o + 3] + (float)(cut[0] * this.camera.x + cut[1] * this.camera.y + cut[2] * this.camera.z);
         } else if (cut[7] == -2.0F) {
            this.cuts[o] = this.cuts[o] - (float)this.camera.x;
            this.cuts[o + 1] = this.cuts[o + 1] - (float)this.camera.z;
            this.cuts[o + 2] = this.cuts[o + 2] - (float)this.camera.x;
            this.cuts[o + 3] = this.cuts[o + 3] - (float)this.camera.z;
         } else {
            this.cuts[o] = this.cuts[o] - (float)this.camera.x;
            this.cuts[o + 1] = this.cuts[o + 1] - (float)this.camera.y;
            this.cuts[o + 2] = this.cuts[o + 2] - (float)this.camera.z;
         }

         this.cutModelsOnly = cut[7] > 0.0F;
         this.cutSlot = ++this.cutCount;
      }

      double distance = Math.sqrt((c.x() - this.camera.x) * (c.x() - this.camera.x) + (c.z() - this.camera.z) * (c.z() - this.camera.z));
      this.keep = setting * Math.max(0.25, Math.min(1.0, 48.0 / Math.max(1.0E-6, distance)));
   }

   private void beginSkillCue(CloverActiveCasts.Cast c, double setting, double refX, double refY, double refZ) {
      this.begin(c, setting);
      this.cueGroundBase = refY;
      double distance = Math.hypot(refX - this.camera.x, refZ - this.camera.z);
      this.keep = setting * Math.max(0.25, Math.min(1.0, 48.0 / Math.max(1.0E-6, distance)));
   }

   @Nullable
   private static SkillBuild resolveCastBuild(CloverActiveCasts.Cast c) {
      if (!ClientSkills.enabled()) {
         return SkillBuild.EMPTY;
      } else {
         SkillBuild snap = ClientSkills.ofCast(c.entityId(), CloverSkills.castId(c.startTick()));
         return snap.book().isEmpty() ? ClientSkills.ofPlayer(c.entityId()) : snap;
      }
   }

   private void modes(double now, double setting, boolean firstPersonCamera, int localId) {
      Map<Integer, ClientModes.Mode> all = ClientModes.all();
      if (all.isEmpty()) {
         if (!this.runs.isEmpty()) {
            this.runs.clear();
         }
      } else {
         this.modeIds.clear();
         this.modeIds.addAll(all.keySet());
         if (this.runs.size() > this.modeIds.size()) {
            this.runs.keySet().retainAll(all.keySet());
         }

         this.inMode = true;

         for (Integer id : this.modeIds) {
            ClientModes.Mode mode = ClientModes.get(id, now);
            if (mode == null
               || !mode.state().moveId().equals("mimosa_princess_healing_flower_robe")
               || CloverActiveCasts.get(id, mode.state().startTick(), mode.state().moveId()) == null) {
               CloverMoveVfxRenderer.ModeRun run = mode == null ? null : this.run(id, mode);
               if (run == null) {
                  this.runs.remove(id);
               } else {
                  boolean spirit = "yuno_spirit_dive".equals(mode.state().moveId());
                  ClientLevel level = Minecraft.getInstance().level;
                  this.bones = posed(id, now);
                  if (spirit && (this.bones == null || this.bones.at() != now) && level != null && level.getEntity(id) instanceof LivingEntity caster) {
                     this.bones = CloverModeBones.spirit(caster, now);
                  }

                  this.isCaster = id == localId;
                  this.firstPerson = firstPersonCamera && this.isCaster;
                  this.inRecipientEyes = false;
                  boolean swordOut = ClientCombos.swordOut(id, now)
                     || Minecraft.getInstance().level != null
                        && Minecraft.getInstance().level.getEntity(id) instanceof AbstractClientPlayer p
                        && ClientSwordLocomotion.owns(p)
                     || FighterPoses.ownsSword(id);
                  boolean ended = !Double.isNaN(mode.e(now));

                  for (CloverModeClock.Kind kind : KINDS) {
                     double tick = mode.tick(kind, now);
                     if (!Double.isNaN(tick)) {
                        boolean endSpace = kind == CloverModeClock.Kind.END || ended && kind == CloverModeClock.Kind.HELD;
                        this.wornHidden = !spirit && swordOut && kind == CloverModeClock.Kind.HELD;
                        this.begin(endSpace ? run.end() : run.onset(), setting);
                        CloverCastRig rig = endSpace ? run.endRig() : run.onsetRig();
                        rig.beginFrame();
                        CloverMoveCoreVfxSource.walk(CloverMoveCore.evaluate(run.def(), tick, rig, run.motion(), run.only().get(kind.ordinal())).layers(), this);
                        if (kind == CloverModeClock.Kind.ONSET && run.bookDrawn()) {
                           CloverCastRig bookRig = this.follow(run.state().origin(), run.state().groundY(), run.onset(), run, id, now, setting, true);
                           bookRig.beginFrame();
                           CloverMoveCoreVfxSource.walk(CloverMoveCore.evaluate(run.def(), tick, bookRig, run.motion(), run.only().get(4)).layers(), this);
                        }

                        if (kind == CloverModeClock.Kind.END) {
                           CloverCastRig followRig = spirit
                              ? run.endRig()
                              : this.follow(run.state().endOrigin(), run.state().endGroundY(), run.end(), run, id, now, setting, run.bookDrawn());
                           if (followRig != null) {
                              followRig.beginFrame();
                              CloverMoveCoreVfxSource.walk(CloverMoveCore.evaluate(run.def(), tick, followRig, run.motion(), run.only().get(3)).layers(), this);
                           }
                        }
                     }
                  }
               }
            }
         }

         this.wornHidden = false;
      }
   }

   @Nullable
   private static CloverModeBones.Bones posed(int id, double now) {
      CloverModeBones.Bones posed = CloverModeBones.get(id);
      return posed != null && Math.abs(posed.at() - now) <= 1.0 ? posed : null;
   }

   private CloverActiveCasts.Cast landed(CloverActiveCasts.Cast c, CloverSwordAbility sword, double tick, ClientLevel level) {
      CloverActiveCasts.Cast at = this.landings.get(c.entityId());
      if (at != null && at.startTick() != c.startTick()) {
         this.landings.remove(c.entityId());
         at = null;
      }

      if (tick < sword.arrival()) {
         return c;
      } else {
         if (at == null) {
            Entity e = level.getEntity(c.entityId());
            if (e == null) {
               return c;
            }

            CastStartPayload cast = ClientCasts.current(c.entityId(), c.startTick(), c.move().id());
            double range = cast == null ? sword.distance() : cast.aim().subtract(cast.origin()).horizontalDistance();
            double[] travel = sword.travel(sword.arrival(), range, cast == null ? 1 : CloverSwordAbility.side(cast.seed()));
            double yaw = c.yaw() * (Math.PI / 180.0);
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            at = new CloverActiveCasts.Cast(
               c.entityId(),
               c.move(),
               c.source(),
               c.startTick(),
               e.getX() + cos * travel[0] - sin * travel[2],
               e.getY(),
               e.getZ() + sin * travel[0] + cos * travel[2],
               c.yaw()
            );
            if (this.landings.size() > 32) {
               this.landings.clear();
            }

            this.landings.put(c.entityId(), at);
         }

         return at;
      }
   }

   private void combos(double now, double setting, boolean firstPersonCamera, int localId) {
      for (Entry<Integer, List<ClientCombos.Run>> e : ClientCombos.all().entrySet()) {
         int id = e.getKey();
         this.bones = posed(id, now);
         this.isCaster = id == localId;
         this.firstPerson = firstPersonCamera && this.isCaster;
         this.inRecipientEyes = false;

         for (ClientCombos.Run run : e.getValue()) {
            CloverVfxMove move = run.step.fx() == null ? null : this.moves.get(run.step.fx());
            CloverMoveDef def = move == null ? null : this.defs.get(run.step.fx());
            if (def != null) {
               this.inMode = true;
               this.wornHidden = run != e.getValue().getLast() || run.over(now);
               this.begin(
                  new CloverActiveCasts.Cast(
                     id, move, null, run.start.startTick(), run.start.origin().x, run.start.origin().y, run.start.origin().z, run.start.yaw()
                  ),
                  setting
               );
               CloverMoveCoreVfxSource.walk(CloverMoveCore.evaluate(def, run.local(now), run.rig, CloverMoveMotion.NONE).layers(), this);
            }
         }
      }

      this.wornHidden = false;
   }

   @Nullable
   private CloverMoveVfxRenderer.ModeRun run(Integer id, ClientModes.Mode mode) {
      CloverMoveVfxRenderer.ModeRun run = this.runs.get(id);
      ModeStatePayload s = mode.state();
      if (run != null && run.state() == s) {
         return run;
      } else {
         CloverVfxMove move = this.moves.get(s.moveId());
         CloverMoveDef def = mode.def();
         CloverCastRig onsetRig = move == null ? null : CloverCastRig.of(space(s, def, s.origin(), s.yaw(), s.groundY()));
         CloverCastRig endRig = onsetRig == null ? null : CloverCastRig.of(space(s, def, s.endOrigin(), s.endYaw(), s.endGroundY()));
         if (endRig == null) {
            return null;
         } else {
            List<Predicate<CloverMoveDef.Layer>> only = new ArrayList<>();

            for (CloverModeClock.Kind kind : CloverModeClock.Kind.values()) {
               only.add(
                  l -> CloverModeClock.kindOf(l, def.mode()) == kind
                     && (kind != CloverModeClock.Kind.END || !onCaster(l))
                     && (kind != CloverModeClock.Kind.ONSET || !onBook(l))
               );
            }

            only.add(l -> CloverModeClock.kindOf(l, def.mode()) == CloverModeClock.Kind.END && onCaster(l));
            only.add(l -> CloverModeClock.kindOf(l, def.mode()) == CloverModeClock.Kind.ONSET && onBook(l));
            run = new CloverMoveVfxRenderer.ModeRun(
               s,
               def,
               CloverMoveMotion.forMove(def),
               new CloverActiveCasts.Cast(s.entityId(), move, null, s.startTick(), s.origin().x, s.groundY(), s.origin().z, s.yaw()),
               new CloverActiveCasts.Cast(s.entityId(), move, null, s.startTick(), s.endOrigin().x, s.endGroundY(), s.endOrigin().z, s.endYaw()),
               onsetRig,
               endRig,
               only,
               def.layers().stream().anyMatch(l -> CloverModeClock.kindOf(l, def.mode()) == CloverModeClock.Kind.ONSET && onBook(l))
            );
            this.runs.put(id, run);
            return run;
         }
      }
   }

   static boolean onBook(CloverMoveDef.Layer l) {
      String a = l.anchor();
      return a != null && (a.equals("book") || a.equals("book_rim") || a.equals("sword") || a.equals("path:slide") || a.equals("path:steelEdge"));
   }

   static boolean onCaster(CloverMoveDef.Layer l) {
      String a = l.anchor();
      return a != null && !a.equals("world") && !a.startsWith("target");
   }

   private CloverCastRig follow(
      Vec3 origin, double ground, CloverActiveCasts.Cast space, CloverMoveVfxRenderer.ModeRun run, int id, double now, double setting, boolean bodyYaw
   ) {
      Minecraft mc = Minecraft.getInstance();
      Entity e = mc.level == null ? null : mc.level.getEntity(id);
      if (e == null) {
         this.begin(space, setting);
         return space == run.end() ? run.endRig() : run.onsetRig();
      } else {
         ModeStatePayload s = run.state();
         float partial = (float)(now - Math.floor(now));
         Vec3 at = e.getPosition(partial);
         if (e instanceof LivingEntity rider) {
            at = at.add(ClientCasterRide.offset(rider, partial));
         }

         float yaw = bodyYaw && e instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot) : e.getYRot(partial);
         double groundY = ground + (at.y - origin.y);
         this.begin(new CloverActiveCasts.Cast(space.entityId(), space.move(), null, space.startTick(), at.x, groundY, at.z, yaw), setting);
         return CloverCastRig.of(space(s, run.def(), at, yaw, groundY));
      }
   }

   private static CastStartPayload space(ModeStatePayload s, CloverMoveDef def, Vec3 origin, float yaw, double groundY) {
      double rad = yaw * (Math.PI / 180.0);
      double distance = Math.max(1.0, def.targetDistance());
      return new CastStartPayload(
         s.entityId(),
         s.moveId(),
         s.startTick(),
         origin,
         yaw,
         0.0F,
         new Vec3(origin.x - Math.sin(rad) * distance, origin.y, origin.z + Math.cos(rad) * distance),
         groundY,
         s.seed()
      );
   }

   private void pumpWarmSheets(Minecraft mc) {
      if (this.sheetIds.isEmpty()) {
         this.sheetsWarm = true;
      } else {
         if (this.sheetWarmup == null) {
            this.sheetWarmup = new CloverMoveVfxRenderer.SheetWarmup(mc.getResourceManager(), this.sheetIds, this.uploadedSheets);
         }

         long deadline = System.nanoTime() + 1200000L;
         TextureManager manager = mc.getTextureManager();

         CloverMoveVfxRenderer.DecodedSheet item;
         while ((item = this.sheetWarmup.ready.poll()) != null) {
            if (this.uploadedSheets.add(item.id())) {
               SimpleTexture tex = new SimpleTexture(item.id());
               tex.apply(item.contents());
               manager.register(item.id(), tex);
            } else {
               item.contents().close();
            }

            if (System.nanoTime() >= deadline) {
               break;
            }
         }

         if (this.sheetWarmup.done && this.sheetWarmup.ready.isEmpty()) {
            this.sheetsWarm = true;
            this.sheetWarmup = null;
         }
      }
   }

   private void ensureSheetReady(Minecraft mc, Identifier sheet) {
      if (!this.sheetsWarm && this.uploadedSheets.add(sheet)) {
         mc.getTextureManager().getTexture(sheet);
      }
   }

   private void touch(CloverMoveVfxRenderer.Bucket b) {
      if (!b.dirty) {
         b.dirty = true;
         this.touched.add(b);
      }
   }

   private void resetBuckets() {
      int i = 0;

      for (int n = this.touched.size(); i < n; i++) {
         CloverMoveVfxRenderer.Bucket b = this.touched.get(i);
         b.quads = 0;
         b.depth = 0.0;
         b.dirty = false;
      }

      this.touched.clear();
   }

   private void draw(Minecraft mc, CameraRenderState cam, Matrix4fc view) {
      RenderTarget main = mc.gameRenderer.mainRenderTarget();
      if (main.getColorTextureView() != null && main.getDepthTextureView() != null) {
         this.drawOrder.clear();
         this.blended.clear();
         int i = 0;

         for (int n = this.touched.size(); i < n; i++) {
            CloverMoveVfxRenderer.Bucket b = this.touched.get(i);
            if (b.quads > 0) {
               (b.tex.blend() == 0 ? this.drawOrder : this.blended).add(b);
            }
         }

         this.blended.sort(FAR_FIRST);
         this.drawOrder.addAll(this.blended);
         if (this.vertices == null || this.vertexCapacityQuads < this.totalQuads) {
            if (this.vertices != null) {
               this.vertices.close();
            }

            this.vertexCapacityQuads = Math.min(32768, Math.max(2048, Integer.highestOneBit(Math.max(1, this.totalQuads - 1)) << 1));
            this.vertices = new MappableRingBuffer(() -> "Block Clover move VFX vertices", 34, this.vertexCapacityQuads * FLOATS_PER_QUAD * 4);
         }

         if (this.viewProj == null) {
            this.viewProj = new MappableRingBuffer(() -> "Block Clover move VFX matrix", 130, 896);
         }

         GpuBuffer vb = this.vertices.currentBuffer();
         MappedView mapped = vb.map(false, true);

         try {
            FloatBuffer floats = mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer();
            int quad = 0;

            for (CloverMoveVfxRenderer.Bucket b : this.drawOrder) {
               b.first = quad;
               if (b.quads > 0) {
                  floats.position(quad * FLOATS_PER_QUAD);
                  floats.put(b.data, 0, b.quads * FLOATS_PER_QUAD);
               }

               quad += b.quads;
            }
         } catch (Throwable var18) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var15) {
                  var18.addSuppressed(var15);
               }
            }

            throw var18;
         }

         if (mapped != null) {
            mapped.close();
         }

         for (CloverMoveVfxRenderer.Bucket b : this.drawOrder) {
            this.palette(b.move);
            this.ensureSheetReady(mc, b.tex.sheet());
         }

         mapped = this.viewProj.currentBuffer().map(false, true);

         try {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(this.matrix.set(CloverBookViewProjection.worldProjection()).mul(view));
            FloatBuffer uboData = mapped.data().duplicate().order(ByteOrder.nativeOrder()).clear().asFloatBuffer();
            if (this.cutCount > 0) {
               uboData.position(148);
               uboData.put(this.cuts, 0, this.cutCount * 8);
            }

            if (this.doorCount > 0) {
               uboData.position(16);
               uboData.put(this.smokeDoors, 0, this.doorCount * 4);
               CloverLotusKit.Page dome = CloverLotusKit.page("lotus_degenerate_kings_smoke_prison");
               uboData.position(144);
               uboData.put((float)dome.inner()).put((float)dome.breachWidth() / 2.0F).put((float)dome.breachHeight()).put(0.0F);
            }

            uboData.position(212);
            uboData.put((float)this.camRight.x).put((float)this.camRight.y).put((float)this.camRight.z).put(0.0F);
            uboData.put((float)this.camUp.x).put((float)this.camUp.y).put((float)this.camUp.z).put(0.0F);
            uboData.put((float)this.camForward.x).put((float)this.camForward.y).put((float)this.camForward.z).put(0.0F);
         } catch (Throwable var17) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var14) {
                  var17.addSuppressed(var14);
               }
            }

            throw var17;
         }

         if (mapped != null) {
            mapped.close();
         }

         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         GpuBuffer indexBuffer = indices.getBuffer(this.totalQuads * 6);
         GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
         GpuBuffer ubo = this.viewProj.currentBuffer();
         RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Block Clover move VFX", main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty());

         try {
            this.batches(pass, false, ubo, vb, indexBuffer, indices, nearest);
         } catch (Throwable var16) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var13) {
                  var16.addSuppressed(var13);
               }
            }

            throw var16;
         }

         if (pass != null) {
            pass.close();
         }

         if (this.haloCount > 0
            && CloverVfxHalo.INSTANCE
               .begin(
                  this.halo,
                  cam.projectionMatrix.m11(),
                  Math.sqrt(this.haloX * this.haloX + this.haloY * this.haloY + this.haloZ * this.haloZ) / this.haloCount
               )) {
            CloverVfxHalo.INSTANCE.coverage(passx -> this.coverage(passx, ubo, vb, indexBuffer, indices, nearest));
         }

         if (this.glowing) {
            this.glow.draw(main, passx -> this.batches(passx, true, ubo, vb, indexBuffer, indices, nearest), this.glowCap);
         } else {
            this.glow.idleFrame();
         }

         this.vertices.rotate();
         this.viewProj.rotate();
      }
   }

   private void batches(
      RenderPass pass, boolean glowMask, GpuBuffer ubo, GpuBuffer vb, GpuBuffer indexBuffer, AutoStorageIndexBuffer indices, GpuSampler nearest
   ) {
      RenderPipeline bound = null;
      Minecraft mc = Minecraft.getInstance();

      for (CloverMoveVfxRenderer.Bucket b : this.drawOrder) {
         int blend = b.tex.blend();
         RenderPipeline pipeline = glowMask
            ? CloverVfxPipelines.FX_GLOW
            : (blend == 0 ? CloverVfxPipelines.FX : (blend == 1 ? CloverVfxPipelines.FX_BLEND : CloverVfxPipelines.FX_ADD));
         if (glowMask && blend != 0) {
            if (!b.tex.translucentGlow()) {
               continue;
            }

            pipeline = CloverVfxPipelines.FX_GLOW_BLEND;
         }

         if (pipeline != bound) {
            bound = pipeline;
            pass.setPipeline(pipeline);
            pass.setUniform("CloverVfx", ubo);
            pass.setVertexBuffer(0, vb.slice());
            pass.setIndexBuffer(indexBuffer, indices.type());
         }

         pass.bindTexture("VfxSheet", mc.getTextureManager().getTexture(b.tex.sheet()).getTextureView(), nearest);
         pass.bindTexture("VfxPalette", this.palette(b.move), nearest);
         pass.drawIndexed(b.quads * 6, 1, 0, b.first * 4, 0);
      }
   }

   private void coverage(RenderPass pass, GpuBuffer ubo, GpuBuffer vb, GpuBuffer indexBuffer, AutoStorageIndexBuffer indices, GpuSampler nearest) {
      RenderPipeline bound = null;
      Minecraft mc = Minecraft.getInstance();

      for (CloverMoveVfxRenderer.Bucket b : this.drawOrder) {
         int blend = b.tex.blend();
         RenderPipeline pipeline = blend == 0 ? CloverVfxHalo.MASK : (blend == 1 ? CloverVfxHalo.MASK_BLEND : CloverVfxHalo.MASK_ADD);
         if (pipeline != bound) {
            bound = pipeline;
            pass.setPipeline(pipeline);
            pass.setUniform("CloverVfx", ubo);
            pass.setVertexBuffer(0, vb.slice());
            pass.setIndexBuffer(indexBuffer, indices.type());
         }

         pass.bindTexture("VfxSheet", mc.getTextureManager().getTexture(b.tex.sheet()).getTextureView(), nearest);
         pass.drawIndexed(b.quads * 6, 1, 0, b.first * 4, 0);
      }
   }

   private GpuTextureView palette(CloverVfxMove move) {
      GpuTextureView view = this.paletteViews.get(move);
      if (view == null) {
         GpuDevice device = RenderSystem.getDevice();
         GpuTexture texture = device.createTexture(() -> "Block Clover move palette " + move.id(), 5, GpuFormat.RGBA8_UNORM, 6, move.paletteRowCount(), 1, 1);
         byte[] rgba = move.paletteRgba();
         ByteBuffer data = MemoryUtil.memAlloc(rgba.length);

         try {
            data.put(rgba).flip();
            device.createCommandEncoder().writeToTexture(texture, data, 0, 0, 0, 0, 6, move.paletteRowCount());
         } finally {
            MemoryUtil.memFree(data);
         }

         view = device.createTextureView(texture);
         this.palettes.put(move, texture);
         this.paletteViews.put(move, view);
      }

      return view;
   }

   void free() {
      if (this.vertices != null) {
         this.vertices.close();
         this.vertices = null;
      }

      this.vertexCapacityQuads = 0;
      if (this.viewProj != null) {
         this.viewProj.close();
         this.viewProj = null;
      }

      this.paletteViews.values().forEach(GpuTextureView::close);
      this.palettes.values().forEach(GpuTexture::close);
      this.paletteViews.clear();
      this.palettes.clear();
      this.glow.free();
      CloverVfxHalo.INSTANCE.free();
      this.ground.release();
      this.terrain.release();
      this.waterGround.release();
      this.runs.clear();
      this.landings.clear();
      this.handLayers.clear();
      this.offhandLayers.clear();
      this.worldSkillQuads.clear();
      this.handSkillQuads.clear();
      this.handSkillQuadsFrame = Long.MIN_VALUE;
      this.skillCues.clear();
      this.fpTypes.clear();
      this.fpLayer = null;
      this.fpMoveId = null;
      this.fpLayerIndex = -1;
      this.fpCueKind = null;
      this.fpBuild = null;
      this.fpHalo = null;
      this.fpActiveHalo = null;
      this.fpActiveHaloStamp = Long.MIN_VALUE;
      this.handDrawnThisPass = false;
      this.offhandDrawnThisPass = false;
      this.fpDrawnThisPass = false;
      this.fpHaloBatches.clear();
      this.fpMaskTotalQuads = 0;
      this.fpCollectHalo = false;
      this.fpHaloDistSum = 0.0;
      this.fpHaloDistCount = 0;
      this.fpHaloPassFrame = Long.MIN_VALUE;
      this.uploadedFpVb = null;
      this.uploadedFpUbo = null;
      this.submittedHandQuads.clear();
      this.submittedHandQuadsFrame = Long.MIN_VALUE;
      if (this.fpMaskVertices != null) {
         this.fpMaskVertices.close();
         this.fpMaskVertices = null;
      }

      if (this.fpMaskMatrix != null) {
         this.fpMaskMatrix.close();
         this.fpMaskMatrix = null;
      }

      this.fpMaskCapacity = 0;
      this.bones = null;
      CloverScreenFlash.setWeight(0.0);
   }

   void releaseSheets() {
      if (this.sheetWarmup != null) {
         this.sheetWarmup.cancel();
         this.sheetWarmup = null;
      }

      if (this.sheetsWarm || !this.uploadedSheets.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         TextureManager manager = mc.getTextureManager();

         for (Identifier id : this.uploadedSheets) {
            manager.release(id);
         }

         this.uploadedSheets.clear();
         this.sheetsWarm = false;
      }
   }

   private static long skillLayerKey(int casterId, String moveId, int layerIndex) {
      return (long)casterId << 32 ^ moveId.hashCode() * 31L + layerIndex & 4294967295L;
   }

   private void markCustomSkillLayer(int layer) {
      if (!this.inSkillCue && this.cast != null) {
         CloverMoveDef def = this.defs.get(this.cast.move().id());
         if (def != null && layer >= 0 && layer < def.layers().size() && def.layers().get(layer).isSkillCueLayer()) {
            this.drawnSkillLayers.add(skillLayerKey(this.cast.entityId(), this.cast.move().id(), layer));
         }
      }
   }

   private boolean hidden(CloverVfxMove.Layer layer) {
      if (this.cast != null && this.cast.source() instanceof VeilOfNightSource) {
         return this.firstPerson ? layer.hideFirstPerson() : layer.hideThirdPerson();
      } else if (this.isCaster ? !layer.hideCaster() : !layer.hideOthers()) {
         return this.firstPerson ? layer.hideFirstPerson() : layer.hideThirdPerson();
      } else {
         return true;
      }
   }

   @Nullable
   private CloverMoveVfxRenderer.Bucket bucket(CloverVfxMove.Layer layer) {
      return layer.slot() >= 0 && !this.hidden(layer) ? this.buckets.get(this.cast.move().textures().get(layer.slot())) : null;
   }

   private Vector3d toCam(double x, double y, double z) {
      return this.labToCam.transformPosition(this.p.set(x, y, z));
   }

   private double groundShift(double camX, double camY, double camZ) {
      if (!this.inSkillCue && (this.castLook == null || !this.castLook.inAir())) {
         double g = this.cast.source() instanceof CloverNoelleEffects.Surface
            ? this.waterGround.at(camX + this.camera.x, camZ + this.camera.z, camY + this.camera.y)
            : this.ground.at(camX + this.camera.x, camZ + this.camera.z, camY + this.camera.y);
         double base = this.inSkillCue
            ? this.cueGroundBase
            : (
               this.cast.source() instanceof CloverMagnaProjectileSource projectile
                  ? projectile.groundBase(this.cast.groundY())
                  : (
                     this.cast.source() instanceof CloverLotusSource lotus
                        ? lotus.groundBase(this.cast.groundY())
                        : (
                           this.cast.source() instanceof CloverMimosaSource mimosa
                              ? mimosa.groundBase(this.cast.groundY())
                              : (this.cast.source() instanceof CloverMarsSource mars ? mars.groundBase(this.cast.groundY()) : this.cast.groundY())
                        )
                  )
            );
         return Double.isNaN(g) ? Double.NaN : g - base;
      } else {
         return 0.0;
      }
   }

   private void setLook(
      CloverVfxMove.Tex tex,
      int frame,
      @Nullable String palA,
      @Nullable String palB,
      double mix,
      int shift,
      double dissolve,
      int seed,
      int rot,
      double revealed
   ) {
      int height = tex.frameH();
      int rows = Math.max(1, (int)Math.round(height * revealed));
      this.look[0] = tex.originX(frame);
      this.look[1] = tex.originY(frame) + height - rows;
      this.look[2] = tex.frameW();
      this.look[3] = rows;
      this.look[4] = this.cast.move().paletteRow(palA);
      this.look[5] = this.cast.move().paletteRow(palB);
      this.look[6] = (float)mix;
      this.look[7] = shift;
      this.look[8] = (float)dissolve;
      this.look[9] = seed;
      this.look[10] = rot;
      this.look[11] = tex.color() ? (float)tex.glowLuma() : -1.0F;
      this.look[12] = tex.color() ? (float)tex.halo() : this.cast.move().glowFrom() + 0.5F * (float)tex.halo();
      if (this.cast.source() instanceof CloverNoelleEffects.Surface water) {
         this.look[8] = (float)Math.min(1.0, dissolve + 0.22 * water.wear());
         if (water.drown() && tex.color()) {
            this.look[7] = -102.0F;
         }
      }

      if (this.castLook != null) {
         this.look[8] = (float)Math.min(1.0, this.look[8] + this.castLook.fade());
         if (tex.color()) {
            this.look[10] = this.look[10] + (this.castLook.tint() << 10);
         }

         if (!this.cutModelsOnly) {
            this.look[10] = this.look[10] + (this.cutSlot << 12);
         }
      }
   }

   private void emit(CloverMoveVfxRenderer.Bucket b, double[] xyz, double[] uv) {
      if (this.totalQuads < 32768) {
         int need = (b.quads + 1) * FLOATS_PER_QUAD;
         if (b.data.length < need) {
            b.data = Arrays.copyOf(b.data, Math.max(need, b.data.length * 2));
         }

         float[] d = b.data;
         int o = b.quads * FLOATS_PER_QUAD;

         for (int c = 0; c < 4; c++) {
            d[o++] = (float)xyz[c * 3];
            d[o++] = (float)xyz[c * 3 + 1];
            d[o++] = (float)xyz[c * 3 + 2];
            d[o++] = (float)uv[c * 2];
            d[o++] = (float)uv[c * 2 + 1];
            System.arraycopy(this.look, 0, d, o, 13);
            o += 13;
         }

         b.quads++;
         this.touch(b);
         this.totalQuads++;
         if (b.tex.glows()) {
            this.glowing = true;
            this.glowCap = this.glowCap | this.castGlowCap;
         }
      }
   }

   void iceEdge(double x0, double z0, double x1, double z1) {
      this.iceEdge(x0, z0, x1, z1, 1);
   }

   void iceEdge(double x0, double z0, double x1, double z1, int frame) {
      if (this.heathOutline == null) {
         for (CloverVfxMove.Tex tex : this.cast.move().textures()) {
            if (tex.sheet().getPath().endsWith("/mote.png")) {
               this.heathOutline = this.buckets.get(tex);
               break;
            }
         }
      }

      CloverMoveVfxRenderer.Bucket bucket = this.heathOutline;
      double dx = x1 - x0;
      double dz = z1 - z0;
      double length = Math.hypot(dx, dz);
      if (!(length < 1.0E-6) && bucket != null) {
         int steps = Math.max(1, (int)Math.ceil(length * 2.0));
         double nx = -dz * 0.028 / length;
         double nz = dx * 0.028 / length;
         double uv = frame >= 3 ? 0.75 : 0.25;
         this.setLook(bucket.tex, frame, null, null, 0.0, 0, 0.0, 0, 0, 1.0);

         for (int i = 0; i < steps; i++) {
            boolean ok = true;

            for (int k = 0; k < 4; k++) {
               double u = (double)(i + (k != 1 && k != 2 ? 0 : 1)) / steps;
               double side = k < 2 ? -1.0 : 1.0;
               Vector3d pt = this.toCam(x0 + dx * u + side * nx, 0.0, z0 + dz * u + side * nz);
               double y = this.terrain.at(pt.x + this.camera.x, pt.z + this.camera.z, this.cast.groundY());
               if (!Double.isFinite(y)) {
                  ok = false;
                  break;
               }

               this.corners[3 * k] = pt.x;
               this.corners[3 * k + 1] = y + 0.035 - this.camera.y;
               this.corners[3 * k + 2] = pt.z;
               this.st[2 * k] = uv;
               this.st[2 * k + 1] = uv;
            }

            if (ok) {
               this.emit(bucket, this.corners, this.st);
            }
         }
      }
   }

   private void plane(CloverMoveVfxRenderer.Bucket b, double x0, double x1, double y0, double y1, double lift) {
      for (int c = 0; c < 4; c++) {
         double cx = CORNER_X[c] < 0.0 ? x0 : x1;
         double cy = CORNER_Y[c] > 0.0 ? y1 : y0;
         this.corners[c * 3] = this.p.x + this.r.x * cx + this.u.x * cy;
         this.corners[c * 3 + 1] = this.p.y + this.r.y * cx + this.u.y * cy + lift;
         this.corners[c * 3 + 2] = this.p.z + this.r.z * cx + this.u.z * cy;
         this.st[c * 2] = cx + 0.5;
         this.st[c * 2 + 1] = 0.5 - cy;
      }

      this.emit(b, this.corners, this.st);
   }

   private static double smoothstep(double edge0, double edge1, double x) {
      if (edge1 <= edge0) {
         return x >= edge1 ? 1.0 : 0.0;
      } else {
         double t = Math.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
         return t * t * (3.0 - 2.0 * t);
      }
   }

   private double effectiveEyeFade(CloverVfxMove.Layer layer, double camX, double camZ) {
      if (layer.keepNearEye()) {
         return 0.0;
      } else {
         double base = this.cast.move().eyeFade();
         double impact = layer.impactFade() > 0.0 ? layer.impactFade() : this.cast.move().impactFade();
         if (!(impact <= 0.0) && !this.inSkillCue) {
            double impactBeat = this.cast.move().impactBeat();
            if (this.firstPerson && Double.isFinite(impactBeat) && layer.start() >= impactBeat) {
               double inside = smoothstep(0.0, 1.0, 2.0 - Math.hypot(camX, camZ) / impact);
               return Math.max(base, impact * (1.0 + 1.5 * inside));
            } else {
               return !this.isCaster && this.firstPersonCamera ? Math.max(base, impact) : base;
            }
         } else {
            return base;
         }
      }
   }

   private static boolean struckTarget(CloverActiveCasts.Cast c, int localId, Minecraft mc) {
      if (mc.player != null && c.entityId() != localId && "witch_thread_snare".equals(c.move().id())) {
         CastStartPayload at = ClientCasts.current(c.entityId(), c.startTick(), c.move().id());
         return at != null && TellShape.circle(at.aim(), WitchFlight.THREAD_RADIUS).hits(mc.player.getBoundingBox());
      } else {
         return false;
      }
   }

   private double activeRecipientFade(CloverVfxMove.Layer layer) {
      boolean defenderEye = this.hintInRecipientEyes || this.inRecipientEyes || !this.isCaster && this.firstPersonCamera;
      if (!defenderEye) {
         return 0.0;
      } else {
         return this.hintRecipientEyeFade > 0.0 ? this.hintRecipientEyeFade : layer.recipientEyeFade();
      }
   }

   private double sightlineRange(CloverMoveDef.DefenderSightline ds) {
      return ds.afterImpact() && Double.isFinite(this.cast.move().impactBeat())
         ? ds.range() * smoothstep(0.0, 2.0, this.castTick - this.cast.move().impactBeat())
         : ds.range();
   }

   private double sightlineDissolve(CloverVfxMove.Layer layer, double widthBlocks, double distance, double dissolve) {
      CloverMoveDef.DefenderSightline ds = layer.defenderSightline();
      if (ds == null) {
         return dissolve;
      } else {
         boolean defenderEye = !ds.afterLift() && !ds.afterRelease()
            ? this.hintInRecipientEyes || this.inRecipientEyes || !this.isCaster && this.firstPersonCamera
            : this.hintInRecipientEyes || this.inRecipientEyes;
         if (!defenderEye) {
            return dissolve;
         } else {
            double range = this.sightlineRange(ds);
            if (range > 0.0 && !(distance >= range)) {
               double eyeX = this.p.dot(this.camRight);
               double eyeY = this.p.dot(this.camUp);
               double eyeZ = -this.p.dot(this.camForward);
               double lateral = ds.height() > 0.0 ? Math.hypot(eyeX, eyeY * ds.width() / ds.height()) : Math.abs(eyeX);
               double edge = lateral - 0.5 * widthBlocks + eyeZ * ds.width();
               if (ds.height() > 0.0) {
                  double flank = smoothstep(0.0, Math.max(0.18, -0.45 * eyeZ), edge);
                  double reach = range * (1.0 - 0.58 * flank);
                  if (reach > 0.0) {
                     dissolve = Math.max(dissolve, 1.0 - smoothstep(0.72 * reach, reach, distance));
                  }
               } else {
                  dissolve = Math.max(dissolve, 1.0 - smoothstep(0.0, 0.24, edge));
               }

               return dissolve;
            } else {
               return dissolve;
            }
         }
      }
   }

   private double near(CloverVfxMove.Layer layer, boolean cameraFacing, double fade) {
      double distance = this.p.length();
      if (layer.cullNear() > 0.0 && distance < layer.cullNear()) {
         return 0.0;
      } else {
         double near = this.firstPerson && cameraFacing ? Math.min(1.0, Math.max(1.0E-6, distance / 3.0)) : 1.0;
         return fade > 0.0 && cameraFacing ? Math.min(near, distance / (2.0 * fade)) : near;
      }
   }

   private double eyeDissolve(double dissolve, double fade) {
      return fade > 0.0 ? Math.max(dissolve, 1.0 - Math.clamp((this.p.length() - 0.35 * fade) / (0.65 * fade), 0.0, 1.0)) : dissolve;
   }

   private void toward(CloverVfxMove.Layer layer) {
      if (layer.toward() != 0.0) {
         double len = this.p.length();
         if (len > 1.0E-9) {
            this.p.mul(1.0 - layer.toward() / len);
         }
      }
   }

   @Override
   public void particle(
      int layer,
      double x,
      double y,
      double z,
      int sizePx,
      int frame,
      @Nullable String palA,
      @Nullable String palB,
      double mix,
      int shift,
      double dissolve,
      int seed,
      int rot,
      @Nullable double[] span
   ) {
      CloverVfxMove.Layer l = this.cast.move().layers().get(layer);
      this.markCustomSkillLayer(layer);
      CloverMoveVfxRenderer.Bucket b = this.bucket(l);
      if (b != null && !((seed & 65535) >= this.keep * 65536.0) && this.live < this.liveCap) {
         this.toCam(x, y, z);
         if (l.ground()) {
            double shiftY = this.groundShift(this.p.x, this.p.y, this.p.z);
            if (!Double.isNaN(shiftY)) {
               this.p.y += shiftY;
            } else if (this.cast.source() instanceof CloverNoelleEffects.Surface) {
               return;
            }
         }

         boolean round = span == null;
         double dist = this.p.length();
         double fade = this.effectiveEyeFade(l, this.p.x, this.p.z);
         double recFade = round ? this.activeRecipientFade(l) : 0.0;
         double recScale = 1.0;
         if (recFade > 0.0 && dist < recFade) {
            double weight = smoothstep(0.45 * recFade, recFade, dist);
            if (weight <= 0.0) {
               return;
            }

            recScale = weight;
            dissolve = Math.max(dissolve, 1.0 - weight);
         }

         if (round) {
            dissolve = this.eyeDissolve(dissolve, fade);
         }

         if (!(dissolve >= 1.0)) {
            double near = this.near(l, round, fade) * recScale;
            if (!(near <= 0.0)) {
               double w = this.cast.move().pxToBlocks(l, sizePx) * near * this.pixelScale;
               if (round) {
                  dissolve = this.sightlineDissolve(l, w, dist, dissolve);
                  if (dissolve >= 1.0) {
                     return;
                  }
               }

               this.live++;
               this.r.set(this.camRight).mul(w);
               this.u.set(this.camUp).mul(w);
               if (span != null) {
                  this.labRot.transformDirection(this.u.set(span[0], span[1], span[2]));
                  if (this.u.lengthSquared() < 1.0E-10) {
                     return;
                  }

                  this.t.set(this.p).negate().normalize();
                  this.u.cross(this.t, this.r);
                  if (this.r.lengthSquared() < 1.0E-10) {
                     this.u.cross(this.camUp, this.r);
                  }

                  if (this.r.lengthSquared() < 1.0E-10) {
                     this.u.cross(this.camRight, this.r);
                  }

                  this.r.normalize().mul(w);
               }

               this.toward(l);
               this.setLook(b.tex, frame, palA, palB, mix, shift, dissolve, seed, rot, 1.0);
               int beforeQuads = this.totalQuads;
               this.plane(b, -0.5, 0.5, -0.5, 0.5, 0.0);
               int added = this.totalQuads - beforeQuads;
               if (added > 0) {
                  this.creditSkillQuads(this.worldSkillQuads, this.cast.move().id(), layer, added, this.currentCueKind, this.currentCastBuild);
               }
            }
         }
      }
   }

   @Override
   public void sprite(
      int layer,
      double x,
      double y,
      double z,
      int widthPx,
      int heightPx,
      int frame,
      @Nullable String palA,
      @Nullable String palB,
      double mix,
      int shift,
      double dissolve,
      boolean hasSpan,
      double spanX,
      double spanY,
      double spanZ,
      double revealed
   ) {
      CloverVfxMove.Layer l = this.cast.move().layers().get(layer);
      this.markCustomSkillLayer(layer);
      CloverMoveVfxRenderer.Bucket b = this.bucket(l);
      if (b != null) {
         String face = l.face();
         this.toCam(x, y, z);
         boolean round = "camera".equals(face) && !hasSpan;
         double dist = this.p.length();
         double fade = this.effectiveEyeFade(l, this.p.x, this.p.z);
         double recFade = round ? this.activeRecipientFade(l) : 0.0;
         double recScale = 1.0;
         if (recFade > 0.0 && dist < recFade) {
            double weight = smoothstep(0.45 * recFade, recFade, dist);
            if (weight <= 0.0) {
               return;
            }

            recScale = weight;
            dissolve = Math.max(dissolve, 1.0 - weight);
         }

         if (round) {
            dissolve = this.eyeDissolve(dissolve, fade);
         }

         if (!(dissolve >= 1.0)) {
            double near = this.near(l, round, fade) * recScale;
            if (!(near <= 0.0)) {
               double w = this.cast.move().pxToBlocks(l, widthPx) * near * this.effectScale;
               double h = this.cast.move().pxToBlocks(l, heightPx) * near * this.effectScale;
               if (round) {
                  dissolve = this.sightlineDissolve(l, w, dist, dissolve);
                  if (dissolve >= 1.0) {
                     return;
                  }
               }

               if ("camera".equals(face)) {
                  this.r.set(this.camRight).mul(w);
                  this.u.set(this.camUp).mul(h);
               } else {
                  this.labRot.transformDirection(this.r.set(w, 0.0, 0.0));
                  this.labRot.transformDirection("up".equals(face) ? this.u.set(0.0, 0.0, -h) : this.u.set(0.0, h, 0.0));
               }

               if (hasSpan) {
                  this.labRot.transformDirection(this.u.set(spanX, spanY, spanZ));
                  if (this.u.lengthSquared() < 1.0E-10) {
                     return;
                  }

                  if ("up".equals(face)) {
                     this.t.set(0.0, 1.0, 0.0);
                  } else {
                     this.t.set(this.p).negate().normalize();
                  }

                  this.u.cross(this.t, this.r);
                  if (this.r.lengthSquared() < 1.0E-10) {
                     this.u.cross(this.camUp, this.r);
                  }

                  if (this.r.lengthSquared() < 1.0E-10) {
                     this.u.cross(this.camRight, this.r);
                  }

                  this.r.normalize().mul(w);
               }

               this.toward(l);
               this.setLook(b.tex, frame, palA, palB, mix, shift, dissolve, l.seed() & 65535, 0, revealed);
               int beforeQuads = this.totalQuads;

               try {
                  if (hasSpan && "up".equals(face) && this.cast.source() instanceof CloverHeathSource heath && heath.folded(layer)) {
                     List<double[]> cells = heath.foldCells(layer, new double[]{x, y, z}, new double[]{spanX, spanY, spanZ}, w, l.offset()[1]);
                     if (cells != null) {
                        for (double[] cell : cells) {
                           for (int k = 0; k < 4; k++) {
                              this.toCam(cell[3 * k], cell[3 * k + 1], cell[3 * k + 2]);
                              this.corners[3 * k] = this.p.x;
                              this.corners[3 * k + 1] = this.p.y;
                              this.corners[3 * k + 2] = this.p.z;
                              this.st[2 * k] = cell[12 + 2 * k];
                              this.st[2 * k + 1] = cell[13 + 2 * k];
                           }

                           this.emit(b, this.corners, this.st);
                        }

                        return;
                     }
                  }

                  boolean marsAirMark = this.cast.source() instanceof CloverMarsSource mars && mars.airborneTell(l.id());
                  if (this.inSkillCue
                     || marsAirMark
                     || !l.ground()
                     || !"up".equals(face)
                     || hasSpan && !(this.cast.source() instanceof CloverMimosaSource mimosa && mimosa.truthWash(l.id()))) {
                     double lift = 0.0;
                     if (l.ground() && !marsAirMark) {
                        double shiftY = this.groundShift(this.p.x, this.p.y, this.p.z);
                        lift = Double.isNaN(shiftY) ? 0.0 : shiftY;
                     }

                     this.plane(b, -0.5, 0.5, -0.5, 0.5, lift);
                  } else {
                     this.drape(b, w, hasSpan ? this.u.length() : h);
                  }
               } finally {
                  int added = this.totalQuads - beforeQuads;
                  if (added > 0) {
                     this.creditSkillQuads(this.worldSkillQuads, this.cast.move().id(), layer, added, this.currentCueKind, this.currentCastBuild);
                  }
               }
            }
         }
      }
   }

   private void drape(CloverMoveVfxRenderer.Bucket b, double w, double h) {
      int nx = Math.max(1, Math.min(32, (int)Math.ceil(w * 2.0)));
      int ny = Math.max(1, Math.min(32, (int)Math.ceil(h * 2.0)));

      for (int i = 0; i < nx; i++) {
         double x0 = -0.5 + (double)i / nx;
         double x1 = -0.5 + (double)(i + 1) / nx;
         double cx = (x0 + x1) * 0.5;

         for (int j = 0; j < ny; j++) {
            double y0 = -0.5 + (double)j / ny;
            double y1 = -0.5 + (double)(j + 1) / ny;
            double cy = (y0 + y1) * 0.5;
            double x = this.p.x + this.r.x * cx + this.u.x * cy;
            double z = this.p.z + this.r.z * cx + this.u.z * cy;
            double shiftY = this.groundShift(x, this.p.y + this.r.y * cx + this.u.y * cy, z);
            if (!Double.isNaN(shiftY)) {
               this.plane(b, x0, x1, y0, y1, shiftY);
            }
         }
      }
   }

   @Override
   public void frameBlend(int next, double amount) {
      this.nextModelFrame = next;
      this.modelFrameMix = amount;
   }

   @Override
   public void viewerHint(double recipientEyeFade, boolean inRecipientEyes) {
      this.hintRecipientEyeFade = recipientEyeFade;
      this.hintInRecipientEyes = inRecipientEyes;
   }

   @Override
   public void recipientEyeFadeHint(double recipientEyeFade) {
      if (recipientEyeFade > this.hintRecipientEyeFade) {
         this.hintRecipientEyeFade = recipientEyeFade;
      }
   }

   @Override
   public void model(
      int layer,
      double x,
      double y,
      double z,
      double rotX,
      double rotY,
      double rotZ,
      boolean hasFacing,
      double yaw,
      double pitch,
      double roll,
      double scale,
      @Nullable String clip,
      double clipTime,
      int frame,
      @Nullable String palA,
      @Nullable String palB,
      double mix,
      int shift,
      double dissolve
   ) {
      double surfaceMix = this.modelFrameMix;
      int nextFrame = this.nextModelFrame;
      this.modelFrameMix = 0.0;
      double savedHintFade = this.hintRecipientEyeFade;
      boolean savedHintEye = this.hintInRecipientEyes;
      this.hintRecipientEyeFade = 0.0;
      this.hintInRecipientEyes = false;
      CloverVfxMove.Layer l = this.cast.move().layers().get(layer);
      this.markCustomSkillLayer(layer);
      CloverMoveVfxRenderer.Bucket b = this.bucket(l);
      if (b != null && l.model() != null) {
         double growthTick = clipTime * 20.0;
         if (l.growth() != null && growthTick < l.growth().end) {
            b = this.buckets.get(this.cast.move().textures().get(l.growth().slot));
            if (b == null) {
               return;
            }

            frame = (int)Math.floor(growthTick);
            nextFrame = frame + 1;
            surfaceMix = growthTick - frame;
         }

         if (this.cast.source() instanceof CloverLotusSource lotus && lotus.fixedPatch(l.id())) {
            clipTime = (105.0 - this.defs.get(this.cast.move().id()).layers().get(layer).start()) / 20.0;
            frame = 0;
            nextFrame = 0;
            surfaceMix = 0.0;
         }

         if ((this.inMode || l.overArm() || this.inSkillCue) && CloverModeBones.isBodyAnchor(l.worn())) {
            int beforeQuads = this.totalQuads;
            this.worn(layer, l, b, rotX, rotY, rotZ, scale, clip, clipTime, frame, palA, palB, mix, shift, dissolve);
            int added = this.totalQuads - beforeQuads;
            if (added > 0) {
               this.creditSkillQuads(this.worldSkillQuads, this.cast.move().id(), layer, added, this.currentCueKind, this.currentCastBuild);
            }
         } else {
            this.holder.set(this.labToCam);
            boolean waterGround = l.ground()
               && (
                  this.cast.source() instanceof CloverNoelleEffects.Surface
                     || this.cast.source() instanceof CloverMimosaSource mimosa && mimosa.terrainRoots(l.id())
               );
            this.toCam(x, y, z);
            boolean marsAirModel = this.cast.source() instanceof CloverMarsSource mars && mars.airborneTell(l.id());
            if (l.ground() && !waterGround && !marsAirModel && !(this.cast.source() instanceof CloverHeathSource heath && heath.crawling())) {
               double shiftY = this.groundShift(this.p.x, this.p.y, this.p.z);
               if (!Double.isNaN(shiftY)) {
                  this.holder.translateLocal(0.0, shiftY, 0.0);
               }
            }

            this.holder.translate(x, y, z);
            if (hasFacing) {
               this.holder.rotateY(yaw * (Math.PI / 180.0)).rotateX(pitch * (Math.PI / 180.0)).rotateZ(roll * (Math.PI / 180.0));
            }

            this.holder.rotateZ(rotZ * (Math.PI / 180.0)).rotateY(rotY * (Math.PI / 180.0)).rotateX(rotX * (Math.PI / 180.0)).scale(scale / 16.0);
            double cullNearSq = !(l.cullNear() > 0.0) || !(l.cullNearWithin() <= 0.0) && !(Math.hypot(this.p.x, this.p.z) < l.cullNearWithin())
               ? 0.0
               : l.cullNear() * l.cullNear();
            if (!(cullNearSq > 0.0) || this.cutSlot == 0 && this.cutCount < 8 || !(this.p.lengthSquared() < cullNearSq)) {
               double eyeFadeDist = Math.max(this.effectiveEyeFade(l, this.p.x, this.p.z), this.tornadoBandEyeFade(l));
               this.setLook(
                  b.tex,
                  frame,
                  palA,
                  palB,
                  mix,
                  shift,
                  dissolve,
                  l.seed() & 65535,
                  (b.tex.back() ? 8 : 0) | Math.clamp(Math.round(16.0 * eyeFadeDist), 0, 255) << 16,
                  1.0
               );
               LivingEntity screenedCaster = this.cast.source() instanceof CloverLotusSource lotus ? lotus.stalkCaster(l.id()) : null;
               CloverMoveDef.SkillClip stalkClip = screenedCaster == null ? null : this.defs.get(this.cast.move().id()).layers().get(layer).skillClip();
               if (this.cutSlot == 0 && screenedCaster != null && stalkClip != null && stalkClip.recipientEyeFade() > 0.0 && this.cutCount < 8) {
                  Vec3 feet = screenedCaster.getPosition(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
                  int o = 8 * this.cutCount;
                  this.cuts[o] = (float)(feet.x - this.camera.x);
                  this.cuts[o + 1] = (float)(feet.y - this.camera.y);
                  this.cuts[o + 2] = (float)(feet.z - this.camera.z);
                  this.cuts[o + 3] = (float)stalkClip.recipientEyeFade();
                  this.cuts[o + 4] = screenedCaster.getBbWidth();
                  this.cuts[o + 5] = screenedCaster.getBbHeight();
                  this.cuts[o + 6] = (float)this.cast.move().pxToBlocks(l, 1.0);
                  this.cuts[o + 7] = -4.0F;
                  this.look[10] = this.look[10] + (++this.cutCount << 12);
               } else if (this.cutSlot == 0) {
                  boolean defenderEye = savedHintEye || this.inRecipientEyes || !this.isCaster && this.firstPersonCamera;
                  double recFade = defenderEye ? (savedHintFade > 0.0 ? savedHintFade : l.recipientEyeFade()) : 0.0;
                  double sWidth = 0.0;
                  double sRange = 0.0;
                  double sHeight = 0.0;
                  CloverMoveDef.DefenderSightline ds = l.defenderSightline();
                  boolean dsEye = ds != null && (!ds.afterLift() && !ds.afterRelease() ? defenderEye : savedHintEye || this.inRecipientEyes);
                  if (dsEye) {
                     double separation = Math.hypot(this.p.x, this.p.z);
                     double amount = ds.hasOutside() ? smoothstep(ds.outside(), ds.outside() + 0.5, separation) : 1.0;
                     if (amount > 0.0) {
                        sWidth = ds.width() * amount;
                        sRange = this.sightlineRange(ds);
                        sHeight = ds.height() * amount;
                     }
                  }

                  if (recFade > 0.0 || sRange > 0.0 || cullNearSq > 0.0) {
                     float fRec = (float)recFade;
                     float fW = (float)sWidth;
                     float fR = (float)sRange;
                     float fH = (float)sHeight;
                     float fCull = (float)cullNearSq;
                     int eyeCutSlot = 0;

                     for (int k = 0; k < this.cutCount; k++) {
                        int o = 8 * k;
                        if (this.cuts[o + 7] == -3.0F
                           && this.cuts[o] == fRec
                           && this.cuts[o + 1] == fW
                           && this.cuts[o + 2] == fR
                           && this.cuts[o + 3] == fH
                           && this.cuts[o + 4] == fCull) {
                           eyeCutSlot = k + 1;
                           break;
                        }
                     }

                     if (eyeCutSlot == 0 && this.cutCount < 8) {
                        int o = 8 * this.cutCount;
                        this.cuts[o] = fRec;
                        this.cuts[o + 1] = fW;
                        this.cuts[o + 2] = fR;
                        this.cuts[o + 3] = fH;
                        this.cuts[o + 4] = fCull;
                        this.cuts[o + 5] = 0.0F;
                        this.cuts[o + 6] = 0.0F;
                        this.cuts[o + 7] = -3.0F;
                        eyeCutSlot = ++this.cutCount;
                     }

                     if (eyeCutSlot > 0) {
                        this.look[10] = this.look[10] + (eyeCutSlot << 12);
                     }
                  }
               }

               if (this.cast.source() instanceof CloverLotusSource lotusx && lotusx.doors() != 0 && lotusx.center() != null) {
                  if (this.doorSlot == 0 && this.doorCount < 32) {
                     int offset = 4 * this.doorCount;
                     Vec3 center = lotusx.center();
                     this.smokeDoors[offset] = (float)(center.x - this.camera.x);
                     this.smokeDoors[offset + 1] = (float)(center.y - this.camera.y);
                     this.smokeDoors[offset + 2] = (float)(center.z - this.camera.z);
                     this.smokeDoors[offset + 3] = lotusx.doors();
                     this.doorSlot = ++this.doorCount;
                  }

                  this.look[10] = this.look[10] + (this.doorSlot << 4);
               }

               if (this.cutModelsOnly) {
                  this.look[10] = this.look[10] + (this.cutSlot << 12);
               }

               if (surfaceMix > 0.0 && b.tex.color()) {
                  this.look[4] = b.tex.originX(nextFrame);
                  this.look[5] = b.tex.originY(nextFrame);
                  this.look[6] = (float)surfaceMix;
                  this.look[7] = this.look[7] == -102.0F ? -101.0F : -100.0F;
               }

               this.drapeWater = waterGround;
               this.drapeCells = l.id().equals("tell") && this.cast.move().id().startsWith("witch_");
               this.drapeLayer = layer;
               this.drapeFace = 0;
               if (l.recipientMaxScreenPx() > 0.0 && (savedHintEye || this.inRecipientEyes || !this.isCaster && this.firstPersonCamera)) {
                  CloverVfxModels.thinK = l.recipientMaxScreenPx() / (720.0 * this.projY);
                  CloverVfxModels.thinX = this.camForward.x;
                  CloverVfxModels.thinY = this.camForward.y;
                  CloverVfxModels.thinZ = this.camForward.z;
               }

               int beforeQuads = this.totalQuads;

               try {
                  this.drawModel(l, b, clip, clipTime, frame, nextFrame, surfaceMix);
               } finally {
                  CloverVfxModels.thinK = 0.0;
                  this.drapeWater = false;
                  this.drapeCells = false;
                  int added = this.totalQuads - beforeQuads;
                  if (added > 0) {
                     this.creditSkillQuads(this.worldSkillQuads, this.cast.move().id(), layer, added, this.currentCueKind, this.currentCastBuild);
                  }
               }
            }
         }
      }
   }

   private double tornadoBandEyeFade(CloverVfxMove.Layer layer) {
      if (this.firstPersonCamera && !this.isCaster && "yuno_towering_tornado".equals(this.cast.move().id())) {
         boolean wide = "yw_wide_tornado".equals(layer.id()) || "yw_wide_gale".equals(layer.id());
         if (!wide && !"tornado".equals(layer.id()) && !"gale".equals(layer.id())) {
            return 0.0;
         } else {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getCameraEntity() instanceof LivingEntity viewer && !viewer.isSpectator()) {
               Entity caster = viewer.level().getEntity(this.cast.entityId());
               if (caster != null && caster.isAlliedTo(viewer)) {
                  return 0.0;
               } else {
                  double width = wide && this.currentCastBuild != null ? this.currentCastBuild.maxParam("tornado_geometry", "radius_pct", 100.0) / 100.0 : 1.0;
                  Vec3 foot = new Vec3(this.camera.x + this.p.x, this.camera.y + this.p.y, this.camera.z + this.p.z);
                  double height = 7.5;
                  double radius = width * 1.32;
                  return !HitShapes.column(foot, radius, width * 0.45, width * 0.9, height, height, viewer.getBoundingBox()) ? 0.0 : 2.5 * radius;
               }
            } else {
               return 0.0;
            }
         }
      } else {
         return 0.0;
      }
   }

   private void drawModel(CloverVfxMove.Layer l, CloverMoveVfxRenderer.Bucket b, @Nullable String clip, double clipTime) {
      this.drawModel(l, b, clip, clipTime, 0, 0, 0.0);
   }

   private void drawModel(
      CloverVfxMove.Layer l, CloverMoveVfxRenderer.Bucket b, @Nullable String clip, double clipTime, int frame, int nextFrame, double surfaceMix
   ) {
      b.depth = Math.max(b.depth, this.holder.m30() * this.holder.m30() + this.holder.m31() * this.holder.m31() + this.holder.m32() * this.holder.m32());
      this.touch(b);
      if (b.tex.halo() > 0.0) {
         CloverMoveDef def = this.defs.get(this.cast.move().id());
         if (def != null && def.halo() != null) {
            this.halo = def.halo();
            this.haloX = this.haloX + this.holder.m30();
            this.haloY = this.haloY + this.holder.m31();
            this.haloZ = this.haloZ + this.holder.m32();
            this.haloCount++;
         }
      }

      this.modelBucket = b;
      if (l.growth() != null && clipTime * 20.0 < l.growth().end) {
         l.growth().draw(clipTime * 20.0, this.holder, this.modelSink);
      } else if (l.morph()) {
         l.model().drawMorph(frame, nextFrame, surfaceMix, this.holder, this.modelSink, b.tex.back());
      } else if (this.cast.source() instanceof CloverMimosaSource mimosa && mimosa.overlay != null) {
         l.model().draw(clip, clipTime, this.holder, this.modelSink, b.tex.back(), mimosa.overlay, mimosa.overlayTime, mimosa.mixOverlay);
      } else if (CloverHeathFoldQa.record && this.cast.source() instanceof CloverHeathSource && CloverHeathFoldQa.watched(l.id())) {
         HashMap<Integer, double[]> low = new HashMap<>();
         l.model().draw(clip, clipTime, this.holder, (xyz, st) -> {
            this.modelSink.quad(xyz, st);
            double[] atx = low.computeIfAbsent(CloverVfxModels.drawingBone, k -> new double[]{0.0, Double.POSITIVE_INFINITY, 0.0, Double.NEGATIVE_INFINITY});

            for (int c = 0; c < 4; c++) {
               if (xyz[3 * c + 1] < atx[1]) {
                  atx[0] = xyz[3 * c];
                  atx[1] = xyz[3 * c + 1];
                  atx[2] = xyz[3 * c + 2];
               }

               atx[3] = Math.max(atx[3], xyz[3 * c + 1]);
            }
         }, b.tex.back());
         ArrayList<double[]> world = new ArrayList<>();

         for (Entry<Integer, double[]> e : low.entrySet()) {
            double[] at = e.getValue();
            double[] o = l.model()
               .drawnOrigin(!l.model().root(e.getKey()) && !l.model().root(l.model().parent(e.getKey())) ? l.model().parent(e.getKey()) : e.getKey());
            world.add(
               new double[]{
                  at[0] + this.camera.x,
                  at[1] + this.camera.y,
                  at[2] + this.camera.z,
                  at[3] + this.camera.y,
                  o[0] + this.camera.x,
                  o[1] + this.camera.y,
                  o[2] + this.camera.z
               }
            );
         }

         CloverHeathFoldQa.pieces.put(l.id(), world);
      } else {
         l.model().draw(clip, clipTime, this.holder, this.modelSink, b.tex.back());
      }

      this.modelBucket = null;
   }

   private void worn(
      int layerIndex,
      CloverVfxMove.Layer l,
      CloverMoveVfxRenderer.Bucket b,
      double rotX,
      double rotY,
      double rotZ,
      double scale,
      @Nullable String clip,
      double clipTime,
      int frame,
      @Nullable String palA,
      @Nullable String palB,
      double mix,
      int shift,
      double dissolve
   ) {
      if (!this.wornHidden) {
         boolean onFirstPersonArm = this.firstPerson || this.inRecipientEyes && l.onlyRecipientEyes() && l.overArm();
         boolean warmLocalHand = !onFirstPersonArm
            && this.cast.entityId() == this.flashViewerId
            && l.overArm()
            && ("hand".equals(l.worn()) || "offhand".equals(l.worn()));
         if (onFirstPersonArm || warmLocalHand) {
            CloverMoveDef.Halo layerHalo = null;
            float[] layerHaloLook = null;
            if (b.tex.halo() > 0.0) {
               CloverMoveDef def = this.defs.get(this.cast.move().id());
               layerHalo = def == null ? null : def.halo();
               if (layerHalo != null) {
                  this.setLook(b.tex, frame, palA, palB, mix, shift, dissolve, l.seed() & 65535, 0, 1.0);
                  layerHaloLook = (float[])this.look.clone();
               }
            }

            String upper = CloverMoveCore.rigName(l.worn());
            if ("hand".equals(l.worn()) || "right_upper_arm".equals(upper)) {
               if (this.handStamp != this.frameCount) {
                  this.handStamp = this.frameCount;
                  this.handLayers.clear();
               }

               this.handLayers
                  .add(
                     new CloverMoveVfxRenderer.HandLayer(
                        l,
                        b.tex,
                        frame,
                        rotX,
                        rotY,
                        rotZ,
                        scale,
                        clip,
                        clipTime,
                        this.cast.move().id(),
                        layerIndex,
                        this.currentCueKind,
                        this.currentCastBuild,
                        layerHalo,
                        layerHaloLook
                     )
                  );
               if (layerHalo != null) {
                  this.fpActiveHalo = layerHalo;
                  this.fpActiveHaloStamp = this.frameCount;
               }
            }

            if ("offhand".equals(l.worn()) || "left_upper_arm".equals(upper)) {
               if (!this.inSkillCue && !l.overArm()) {
                  if (onFirstPersonArm && !"left_upper_arm".equals(upper)) {
                     this.fpLayer = l;
                     this.fpTex = b.tex;
                     this.fpMoveId = this.cast.move().id();
                     this.fpLayerIndex = layerIndex;
                     this.fpCueKind = this.currentCueKind;
                     this.fpBuild = this.currentCastBuild;
                     this.fpFrame = frame;
                     this.fpRot[0] = rotX;
                     this.fpRot[1] = rotY;
                     this.fpRot[2] = rotZ;
                     this.fpScale = scale;
                     this.fpClip = clip;
                     this.fpClipTime = clipTime;
                     this.fpStamp = this.frameCount;
                     this.fpFarFaces = !(this.cast.source() instanceof CloverMarsSource) && !(this.cast.source() instanceof CloverLuckSource);
                     this.fpHalo = layerHalo;
                     if (this.fpHalo != null && layerHaloLook != null) {
                        System.arraycopy(layerHaloLook, 0, this.fpLook, 0, this.fpLook.length);
                        this.fpActiveHalo = this.fpHalo;
                        this.fpActiveHaloStamp = this.frameCount;
                     }
                  }
               } else {
                  if (this.offhandStamp != this.frameCount) {
                     this.offhandStamp = this.frameCount;
                     this.offhandLayers.clear();
                  }

                  this.offhandLayers
                     .add(
                        new CloverMoveVfxRenderer.HandLayer(
                           l,
                           b.tex,
                           frame,
                           rotX,
                           rotY,
                           rotZ,
                           scale,
                           clip,
                           clipTime,
                           this.cast.move().id(),
                           layerIndex,
                           this.currentCueKind,
                           this.currentCastBuild,
                           layerHalo,
                           layerHaloLook
                        )
                     );
                  if (layerHalo != null) {
                     this.fpActiveHalo = layerHalo;
                     this.fpActiveHaloStamp = this.frameCount;
                  }

                  if (onFirstPersonArm) {
                     return;
                  }
               }
            }

            if (onFirstPersonArm) {
               return;
            }
         }

         Matrix4fc part = this.bones == null ? null : this.bones.wornPart(l.worn(), this.wornScratch);
         if (part != null) {
            this.holder
               .translation(this.bones.x() - this.camera.x, this.bones.y() - this.camera.y, this.bones.z() - this.camera.z)
               .mul(this.partMatrix.set(part));
            wornFrame(this.holder, l, rotX, rotY, rotZ, scale);
            this.setLook(
               b.tex,
               frame,
               palA,
               palB,
               mix,
               shift,
               dissolve,
               l.seed() & 65535,
               (b.tex.back() ? 8 : 0) | Math.clamp(Math.round(16.0 * (l.keepNearEye() ? 0.0 : this.cast.move().eyeFade())), 0, 255) << 16,
               1.0
            );
            this.drawModel(l, b, clip, clipTime);
         }
      }
   }

   private static void wornFrame(Matrix4d m, CloverVfxMove.Layer l, double rotX, double rotY, double rotZ, double scale) {
      double ax = 0.0;
      double ay = 0.0;
      double az = 0.0;
      String o = l.worn();
      switch (o) {
         case "head":
            ay = 4.0;
            break;
         case "chest":
            ay = -5.0;
            az = -2.0;
            break;
         case "offhand":
            ax = -1.0;
            ay = -10.0;
            break;
         case "hand":
            ax = 1.0;
            ay = -10.0;
      }

      double[] o = l.offset();
      m.scale(-1.0, -1.0, 1.0)
         .translate(ax / 16.0 + o[0], ay / 16.0 + o[1], az / 16.0 + o[2])
         .rotateZ(rotZ * (Math.PI / 180.0))
         .rotateY(rotY * (Math.PI / 180.0))
         .rotateX(rotX * (Math.PI / 180.0))
         .scale(scale / 16.0);
   }

   void onRenderHand(RenderHandEvent event) {
      if (!qaHidden && !CharacterOutline.renderingShadowPass()) {
         this.handEvents++;
         Minecraft mc = Minecraft.getInstance();
         if (mc.getCameraEntity() == mc.player) {
            if (this.handSkillQuadsFrame != this.frameCount) {
               this.handSkillQuadsFrame = this.frameCount;
               this.handSkillQuads.clear();
            }

            this.mainHandLayers(event, mc);
            this.offhandOverArmLayers(event, mc);
            if (!this.disabled
               && this.fpLayer != null
               && this.fpTex != null
               && this.frameCount - this.fpStamp <= 1L
               && mc.level != null
               && this.fpLayer.model() != null) {
               double now = (double)mc.level.getGameTime() + vfxPartial(event.getPartialTick());
               Matrix4fc arm = CloverModeBones.firstPersonArm(HumanoidArm.LEFT, now);
               this.drawFpLayer(event.getSubmitNodeCollector(), arm);
            }
         }
      }
   }

   private void drawFpLayer(SubmitNodeCollector collector, @Nullable Matrix4fc arm) {
      if (arm != null && !this.fpDrawnThisPass && this.fpLayer != null && this.fpTex != null && this.fpLayer.model() != null) {
         this.fpDrawnThisPass = true;
         this.holder.set(arm);
         wornFrame(this.holder, this.fpLayer, this.fpRot[0], this.fpRot[1], this.fpRot[2], this.fpScale);
         this.fpQuads = 0;
         boolean collectHalo = !this.pack && this.fpHalo != null && this.fpStamp == this.frameCount && this.fpActiveHaloStamp == this.frameCount;
         int maskStart = this.fpMaskTotalQuads;
         this.fpCollectHalo = collectHalo;
         this.fpLayer.model().draw(this.fpClip, this.fpClipTime, this.holder, this.fpSink, this.fpFarFaces);
         this.fpCollectHalo = false;
         if (this.fpQuads != 0) {
            this.submitHand(collector, this.fpTex, this.fpHalo, false);
            this.recordSubmittedHandSheet(this.fpTex, this.fpQuads);
            if (this.fpMoveId != null && this.fpLayerIndex >= 0) {
               this.creditSkillQuads(this.handSkillQuads, this.fpMoveId, this.fpLayerIndex, this.fpQuads, this.fpCueKind, this.fpBuild);
            }

            this.submittedOffhandSheet = this.fpTex;
            this.submittedOffhandQuads = this.fpQuads;
            this.submittedOffhandFrame = this.frameCount;
            if (collectHalo) {
               this.addFpHaloBatch(maskStart, this.fpQuads, this.fpTex);
            }
         }
      }
   }

   private void mainHandLayers(RenderHandEvent event, Minecraft mc) {
      if (!this.disabled && mc.level != null && this.frameCount - this.handStamp <= 1L && !this.handLayers.isEmpty()) {
         double now = (double)mc.level.getGameTime() + vfxPartial(event.getPartialTick());
         Matrix4fc arm = CloverModeBones.firstPersonArm(HumanoidArm.RIGHT, now);
         this.drawMainHandLayers(event.getSubmitNodeCollector(), arm);
      }
   }

   public static void onRightSleeveSubmitted(SubmitNodeCollector collector, Matrix4fc arm) {
      if (!qaHidden && !INSTANCE.disabled && !CharacterOutline.renderingShadowPass() && INSTANCE.frameCount - INSTANCE.handStamp <= 1L) {
         INSTANCE.drawMainHandLayers(collector, arm);
      }
   }

   public static void onLeftSleeveSubmitted(SubmitNodeCollector collector, Matrix4fc arm) {
      if (!qaHidden && !INSTANCE.disabled && !CharacterOutline.renderingShadowPass()) {
         if (INSTANCE.frameCount - INSTANCE.offhandStamp <= 1L && !INSTANCE.offhandLayers.isEmpty()) {
            INSTANCE.drawOffhandLayers(collector, arm);
         }

         if (INSTANCE.frameCount - INSTANCE.fpStamp <= 1L && INSTANCE.fpLayer != null) {
            INSTANCE.drawFpLayer(collector, arm);
         }
      }
   }

   private void drawMainHandLayers(SubmitNodeCollector collector, @Nullable Matrix4fc arm) {
      if (arm != null && !this.handDrawnThisPass && !this.handLayers.isEmpty()) {
         this.handDrawnThisPass = true;
         this.drawHandLayerList(this.handLayers, collector, arm, false);
      }
   }

   private void offhandOverArmLayers(RenderHandEvent event, Minecraft mc) {
      if (!this.disabled && mc.level != null && this.frameCount - this.offhandStamp <= 1L && !this.offhandLayers.isEmpty()) {
         double now = (double)mc.level.getGameTime() + vfxPartial(event.getPartialTick());
         Matrix4fc arm = CloverModeBones.firstPersonArm(HumanoidArm.LEFT, now);
         this.drawOffhandLayers(event.getSubmitNodeCollector(), arm);
      }
   }

   private void drawOffhandLayers(SubmitNodeCollector collector, @Nullable Matrix4fc arm) {
      if (arm != null && !this.offhandDrawnThisPass && !this.offhandLayers.isEmpty()) {
         this.offhandDrawnThisPass = true;
         this.drawHandLayerList(this.offhandLayers, collector, arm, true);
      }
   }

   private void drawHandLayerList(List<CloverMoveVfxRenderer.HandLayer> layers, SubmitNodeCollector collector, Matrix4fc arm, boolean offhand) {
      if (this.handSkillQuadsFrame != this.frameCount) {
         this.handSkillQuadsFrame = this.frameCount;
         this.handSkillQuads.clear();
      }

      CloverVfxMove.Tex savedTex = this.fpTex;
      int savedFrame = this.fpFrame;
      float[] savedLook = (float[])this.fpLook.clone();

      for (CloverMoveVfxRenderer.HandLayer h : layers) {
         if ("luck_thunder_god_gloves".equals(h.moveId())) {
            LocalPlayer lp = Minecraft.getInstance().player;
            if (lp != null && !CloverLuckStatus.of(lp).gloves() && !ClientLuckEffects.wearingGloves(lp.getId())) {
               continue;
            }
         }

         boolean upper = CloverMoveCore.rigName(h.layer().worn()).endsWith("_upper_arm");
         this.holder.set(upper ? CloverModeBones.firstPersonUpperArm(offhand ? HumanoidArm.LEFT : HumanoidArm.RIGHT) : arm);
         wornFrame(this.holder, h.layer(), h.rotX(), h.rotY(), h.rotZ(), h.scale());
         this.fpTex = h.tex();
         this.fpFrame = h.frame();
         this.fpQuads = 0;
         boolean collectHalo = !this.pack && h.halo() != null && h.haloLook() != null && this.fpActiveHaloStamp == this.frameCount;
         int maskStart = this.fpMaskTotalQuads;
         if (collectHalo) {
            System.arraycopy(h.haloLook(), 0, this.fpLook, 0, this.fpLook.length);
         }

         this.fpCollectHalo = collectHalo;
         h.layer().model().draw(h.clip(), h.clipTime(), this.holder, this.fpSink, false);
         this.fpCollectHalo = false;
         this.submitHand(collector, h.tex(), h.halo(), "luck_thunder_god_gloves".equals(h.moveId()));
         if (this.fpQuads > 0) {
            this.recordSubmittedHandSheet(h.tex(), this.fpQuads);
            this.creditSkillQuads(this.handSkillQuads, h.moveId(), h.layerIndex(), this.fpQuads, h.cueKind(), h.build());
            if (offhand) {
               this.submittedOffhandSheet = h.tex();
               this.submittedOffhandQuads = this.fpQuads;
               this.submittedOffhandFrame = this.frameCount;
            }

            if (collectHalo) {
               this.addFpHaloBatch(maskStart, this.fpQuads, h.tex());
            }
         }
      }

      this.fpTex = savedTex;
      this.fpFrame = savedFrame;
      System.arraycopy(savedLook, 0, this.fpLook, 0, this.fpLook.length);
   }

   private void recordSubmittedHandSheet(CloverVfxMove.Tex tex, int quads) {
      if (this.submittedHandQuadsFrame != this.frameCount) {
         this.submittedHandQuadsFrame = this.frameCount;
         this.submittedHandQuads.clear();
      }

      this.submittedHandQuads.merge(tex.sheet(), quads, Integer::sum);
   }

   private void addFpHaloBatch(int firstQuad, int quadCount, CloverVfxMove.Tex tex) {
      if (quadCount > 0) {
         double dist = Math.sqrt(
            this.handView.transformPosition((float)this.holder.m30(), (float)this.holder.m31(), (float)this.holder.m32(), this.handPoint).lengthSquared()
         );
         if (Double.isFinite(dist) && dist > 0.05) {
            this.fpHaloDistSum += dist;
            this.fpHaloDistCount++;
         }

         this.ensureSheetReady(Minecraft.getInstance(), tex.sheet());
         this.fpHaloBatches.add(new CloverMoveVfxRenderer.FpHaloBatch(firstQuad, quadCount, tex.blend(), tex.sheet()));
         CloverVfxHalo.INSTANCE.handCoverage(this::uploadFpMask, this::drawFpMask);
      }
   }

   private void submitHand(SubmitNodeCollector collector, CloverVfxMove.Tex tex, @Nullable CloverMoveDef.Halo glow, boolean twoSided) {
      if (this.fpQuads != 0) {
         this.ensureSheetReady(Minecraft.getInstance(), tex.sheet());
         this.handSubmits++;
         int count = this.fpQuads * 20;
         float[] quads = Arrays.copyOf(this.fpData, count);
         if (!this.pack) {
            RenderType type = this.fpTypes
               .computeIfAbsent(
                  tex.sheet(),
                  sheet -> RenderType.create(
                     "blockclover_move_fp_worn", RenderSetup.builder(CloverVfxPipelines.FP_WORN).withTexture("Sampler0", sheet).createRenderSetup()
                  )
               );
            this.submitHandQuads(collector, type, quads, count, -1, false);
         } else {
            boolean halo = glow != null && tex.halo() > 0.0 && tex.blend() != 2;
            if (tex.blend() != 2) {
               this.submitHandQuads(collector, RenderTypes.entityCutout(tex.sheet()), quads, count, halo ? -6250336 : -1, twoSided);
            }

            if (tex.halo() > 0.0 || tex.blend() == 2) {
               int emissive = tex.blend() == 2 ? -1 : (halo ? packGlow(glow.tint()) : -10461088);
               this.submitHandQuads(collector, RenderTypes.eyes(tex.sheet()), quads, count, emissive, twoSided);
            }
         }
      }
   }

   private static int packGlow(int tint) {
      int out = -16777216;

      for (int shift = 0; shift <= 16; shift += 8) {
         double c = (tint >> shift & 0xFF) / 255.0;
         out |= (int)Math.round(0.63 * c * c * c * 255.0) << shift;
      }

      return out;
   }

   private void submitHandQuads(SubmitNodeCollector collector, RenderType type, float[] quads, int count, int argb, boolean twoSided) {
      collector.submitCustomGeometry(
         this.fpStack,
         type,
         (pose, buffer) -> {
            for (int q = 0; q < count; q += 20) {
               float x0 = quads[q];
               float y0 = quads[q + 1];
               float z0 = quads[q + 2];
               float ux = quads[q + 5] - x0;
               float uy = quads[q + 6] - y0;
               float uz = quads[q + 7] - z0;
               float vx = quads[q + 10] - x0;
               float vy = quads[q + 11] - y0;
               float vz = quads[q + 12] - z0;
               float nx = uy * vz - uz * vy;
               float ny = uz * vx - ux * vz;
               float nz = ux * vy - uy * vx;
               float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
               boolean back = false;
               if (!(len > 1.0E-6F)) {
                  nx = 0.0F;
                  ny = 1.0F;
                  nz = 0.0F;
               } else {
                  nx /= len;
                  ny /= len;
                  nz /= len;
                  back = twoSided && nx * (x0 + quads[q + 10]) + ny * (y0 + quads[q + 11]) + nz * (z0 + quads[q + 12]) > 0.0F;
                  if (back) {
                     nx = -nx;
                     ny = -ny;
                     nz = -nz;
                  }
               }

               for (int c = 0; c < 4; c++) {
                  int i = q + (back ? 4 - c & 3 : c) * 5;
                  buffer.addVertex(pose, quads[i], quads[i + 1], quads[i + 2])
                     .setColor(argb)
                     .setUv(quads[i + 3], quads[i + 4])
                     .setOverlay(OverlayTexture.NO_OVERLAY)
                     .setLight(15728880)
                     .setNormal(pose, nx, ny, nz);
               }
            }
         }
      );
   }

   private void uploadFpMask() {
      int total = this.fpMaskTotalQuads;
      if (total > 0 && !this.fpHaloBatches.isEmpty()) {
         if (this.fpHaloDistCount > 0) {
            this.fpHaloDistance = this.fpHaloDistSum / this.fpHaloDistCount;
         }

         if (this.fpMaskVertices == null || this.fpMaskCapacity < total) {
            if (this.fpMaskVertices != null) {
               this.fpMaskVertices.close();
            }

            this.fpMaskCapacity = Math.max(64, Integer.highestOneBit(Math.max(1, total - 1)) << 1);
            this.fpMaskVertices = new MappableRingBuffer(() -> "Block Clover move VFX hand halo", 34, this.fpMaskCapacity * FLOATS_PER_QUAD * 4);
         }

         if (this.fpMaskMatrix == null) {
            this.fpMaskMatrix = new MappableRingBuffer(() -> "Block Clover move VFX hand matrix", 130, 896);
         }

         GpuBuffer vb = this.fpMaskVertices.currentBuffer();
         GpuBuffer ubo = this.fpMaskMatrix.currentBuffer();
         MappedView mapped = vb.map(false, true);

         try {
            mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer().put(this.fpMask, 0, total * FLOATS_PER_QUAD);
         } catch (Throwable var10) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var8) {
                  var10.addSuppressed(var8);
               }
            }

            throw var10;
         }

         if (mapped != null) {
            mapped.close();
         }

         mapped = ubo.map(false, true);

         try {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(this.handViewProj);
         } catch (Throwable var9) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var7) {
                  var9.addSuppressed(var7);
               }
            }

            throw var9;
         }

         if (mapped != null) {
            mapped.close();
         }

         this.fpMaskVertices.rotate();
         this.fpMaskMatrix.rotate();
         int maxBatch = 0;

         for (CloverMoveVfxRenderer.FpHaloBatch b : this.fpHaloBatches) {
            if (b.quadCount() > maxBatch) {
               maxBatch = b.quadCount();
            }
         }

         RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(Math.max(1, maxBatch) * 6);
         this.uploadedFpVb = vb;
         this.uploadedFpUbo = ubo;
      } else {
         this.uploadedFpVb = null;
         this.uploadedFpUbo = null;
      }
   }

   private void drawFpMask(RenderPass pass) {
      GpuBuffer vb = this.uploadedFpVb;
      GpuBuffer ubo = this.uploadedFpUbo;
      if (vb != null && ubo != null && !this.fpHaloBatches.isEmpty()) {
         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         TextureManager textures = Minecraft.getInstance().getTextureManager();
         GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

         for (CloverMoveVfxRenderer.FpHaloBatch b : this.fpHaloBatches) {
            if (b.quadCount() > 0) {
               RenderPipeline pipeline = b.blend() == 0 ? CloverVfxHalo.MASK : (b.blend() == 1 ? CloverVfxHalo.MASK_BLEND : CloverVfxHalo.MASK_ADD);
               long byteOffset = (long)b.firstQuad() * FLOATS_PER_QUAD * 4L;
               long byteLen = (long)b.quadCount() * FLOATS_PER_QUAD * 4L;
               pass.setPipeline(pipeline);
               pass.setUniform("CloverVfx", ubo);
               pass.setVertexBuffer(0, vb.slice(byteOffset, byteLen));
               pass.setIndexBuffer(indices.getBuffer(b.quadCount() * 6), indices.type());
               pass.bindTexture("VfxSheet", textures.getTexture(b.sheet()).getTextureView(), nearest);
               pass.drawIndexed(b.quadCount() * 6, 1, 0, 0, 0);
            }
         }
      }
   }

   private void fpQuad(double[] xyz, double[] uv) {
      int o = this.fpQuads * 20;
      if (this.fpData.length < o + 20) {
         this.fpData = Arrays.copyOf(this.fpData, this.fpData.length * 2);
      }

      CloverVfxMove.Tex tex = this.fpTex;

      for (int c = 0; c < 4; c++) {
         this.fpData[o++] = (float)xyz[c * 3];
         this.fpData[o++] = (float)xyz[c * 3 + 1];
         this.fpData[o++] = (float)xyz[c * 3 + 2];
         this.fpData[o++] = (float)((tex.originX(this.fpFrame) + uv[c * 2] * tex.frameW()) / tex.sheetW());
         this.fpData[o++] = (float)((tex.originY(this.fpFrame) + uv[c * 2 + 1] * tex.frameH()) / tex.sheetH());
      }

      if (this.fpCollectHalo) {
         int m = this.fpMaskTotalQuads * FLOATS_PER_QUAD;
         if (this.fpMask.length < m + FLOATS_PER_QUAD) {
            this.fpMask = Arrays.copyOf(this.fpMask, Math.max(this.fpMask.length * 2, m + FLOATS_PER_QUAD));
         }

         for (int c = 0; c < 4; c++) {
            this.fpMask[m++] = (float)xyz[c * 3];
            this.fpMask[m++] = (float)xyz[c * 3 + 1];
            this.fpMask[m++] = (float)xyz[c * 3 + 2];
            this.fpMask[m++] = (float)uv[c * 2];
            this.fpMask[m++] = (float)uv[c * 2 + 1];
            System.arraycopy(this.fpLook, 0, this.fpMask, m, 13);
            m += 13;
         }

         this.fpMaskTotalQuads++;
      }

      this.fpQuads++;
   }

   void nestContact(int seed, double age, Vec3 normal, boolean skin) {
      CloverMoveVfxRenderer.Bucket bucket = this.bucket(this.cast.move().layers().get(0));
      if (bucket != null) {
         double x = this.cast.x() - this.camera.x;
         double y = this.cast.groundY() - this.camera.y;
         double z = this.cast.z() - this.camera.z;
         boolean nearPole = Math.abs(normal.y) > 0.95;
         this.holder.translation(x, y, z).rotateTowards(normal.x, normal.y, normal.z, 0.0, nearPole ? 0.0 : 1.0, nearPole ? 1.0 : 0.0);
         bucket.depth = Math.max(bucket.depth, x * x + y * y + z * z);
         this.touch(bucket);
         Arrays.fill(this.look, 0.0F);
         this.look[0] = (float)x;
         this.look[1] = (float)y;
         this.look[2] = (float)z;
         this.look[7] = -103.0F;
         double radius = CloverNoelleKit.page("noelle_sea_dragons_nest").radius();
         NoelleNestSplash.draw(seed, age, radius, skin, (a, b, c, d, tone, alpha) -> {
            this.contactVertex(0, a);
            this.contactVertex(1, b);
            this.contactVertex(2, c);
            this.contactVertex(3, d);
            this.look[4] = tone == 0 ? 0.09F : (tone == 1 ? 0.29F : 0.91F);
            this.look[5] = tone == 0 ? 0.43F : (tone == 1 ? 0.76F : 0.99F);
            this.look[6] = tone == 0 ? 0.77F : (tone == 1 ? 0.98F : 1.0F);
            this.look[8] = (float)alpha;
            this.emit(bucket, this.corners, this.st);
         });
      }
   }

   private void contactVertex(int i, NoelleNestSplash.Vertex vertex) {
      this.holder.transformPosition(this.p.set(vertex.x(), vertex.y(), vertex.z()));
      this.corners[i * 3] = this.p.x;
      this.corners[i * 3 + 1] = this.p.y;
      this.corners[i * 3 + 2] = this.p.z;
      this.st[i * 2] = vertex.edge();
      this.st[i * 2 + 1] = 0.0;
   }

   private void modelQuad(double[] xyz, double[] uv) {
      if (this.drapeCells) {
         this.drapeQuad(xyz, uv);
      } else {
         if (this.drapeWater) {
            double x = (xyz[0] + xyz[3] + xyz[6] + xyz[9]) * 0.25;
            double z = (xyz[2] + xyz[5] + xyz[8] + xyz[11]) * 0.25;
            double base = this.cast.source() instanceof CloverMimosaSource mimosa ? mimosa.groundBase(this.cast.groundY()) : this.cast.groundY();
            double shift = this.groundShift(x, base - this.camera.y, z);
            if (!Double.isFinite(shift)) {
               return;
            }

            for (int i = 0; i < 12; i += 3) {
               xyz[i + 1] = xyz[i + 1] + shift;
            }
         }

         this.emit(this.modelBucket, xyz, uv);
      }
   }

   private void drapeQuad(double[] xyz, double[] uv) {
      double ax = xyz[3] - xyz[0];
      double ay = xyz[4] - xyz[1];
      double az = xyz[5] - xyz[2];
      double bx = xyz[9] - xyz[0];
      double by = xyz[10] - xyz[1];
      double bz = xyz[11] - xyz[2];
      double la = Math.sqrt(ax * ax + ay * ay + az * az);
      double lb = Math.sqrt(bx * bx + by * by + bz * bz);
      if (!(la < 1.0E-6) && !(lb < 1.0E-6) && !(Math.abs(az * bx - ax * bz) < 0.9 * la * lb)) {
         int na = Math.clamp((long)((int)Math.ceil(la * 2.0)), 1, 32);
         int nb = Math.clamp((long)((int)Math.ceil(lb * 2.0)), 1, 32);
         CloverMoveVfxRenderer.Drape drape = this.drapes
            .computeIfAbsent(
               new CloverMoveVfxRenderer.DrapeKey(this.cast.entityId(), this.cast.startTick(), this.drapeLayer, this.drapeFace++),
               kx -> new CloverMoveVfxRenderer.Drape()
            );
         drape.seenFrame = this.frameCount;
         if (this.drapeStale(drape, xyz, na, nb)) {
            double base = this.cast.groundY() - this.camera.y;

            for (int i = 0; i < na; i++) {
               for (int j = 0; j < nb; j++) {
                  double shift = this.drapeGround(xyz, (i + 0.5) / na, (j + 0.5) / nb, base);
                  if (Double.isFinite(shift)) {
                     for (int c = 0; c < 4; c++) {
                        double h = this.drapeGround(xyz, (i + (c != 1 && c != 2 ? 0.02 : 0.98)) / na, (j + (c >= 2 ? 0.98 : 0.02)) / nb, base);
                        if (h > shift) {
                           shift = h;
                        }
                     }
                  }

                  drape.shift[i * nb + j] = shift;
               }
            }
         }

         double[] drapeShift = drape.shift;

         for (int i = 0; i < na; i++) {
            for (int j = 0; j < nb; j++) {
               double shift = drapeShift[i * nb + j];
               if (Double.isFinite(shift)) {
                  double s0 = (double)i / na;
                  double s1 = (double)(i + 1) / na;
                  double t0 = (double)j / nb;
                  double t1 = (double)(j + 1) / nb;
                  bilinear(xyz, 3, s0, t0, this.cellXyz, 0);
                  bilinear(xyz, 3, s1, t0, this.cellXyz, 3);
                  bilinear(xyz, 3, s1, t1, this.cellXyz, 6);
                  bilinear(xyz, 3, s0, t1, this.cellXyz, 9);

                  for (int k = 1; k < 12; k += 3) {
                     this.cellXyz[k] = this.cellXyz[k] + shift;
                  }

                  bilinear(uv, 2, s0, t0, this.cellUv, 0);
                  bilinear(uv, 2, s1, t0, this.cellUv, 2);
                  bilinear(uv, 2, s1, t1, this.cellUv, 4);
                  bilinear(uv, 2, s0, t1, this.cellUv, 6);
                  this.emit(this.modelBucket, this.cellXyz, this.cellUv);
                  if (i + 1 < na) {
                     this.drapeRiser(xyz, uv, s1, t0, s1, t1, shift, drapeShift[(i + 1) * nb + j]);
                  }

                  if (j + 1 < nb) {
                     this.drapeRiser(xyz, uv, s0, t1, s1, t1, shift, drapeShift[i * nb + j + 1]);
                  }
               }
            }
         }
      }
   }

   private boolean drapeStale(CloverMoveVfxRenderer.Drape drape, double[] xyz, int na, int nb) {
      boolean stale = drape.na != na || drape.nb != nb || this.flashGameTime - drape.sampledAt >= 20L || this.flashGameTime < drape.sampledAt;

      for (int k = 0; k < 12 && !stale; k++) {
         stale = Math.abs(xyz[k] + this.camera.get(k % 3) - drape.corners[k]) > 0.001;
      }

      if (stale) {
         for (int k = 0; k < 12; k++) {
            drape.corners[k] = xyz[k] + this.camera.get(k % 3);
         }

         drape.na = na;
         drape.nb = nb;
         drape.sampledAt = this.flashGameTime;
      }

      return stale;
   }

   private double drapeGround(double[] xyz, double s, double t, double base) {
      bilinear(xyz, 3, s, t, this.drapeAt, 0);
      return this.groundShift(this.drapeAt[0], base, this.drapeAt[2]);
   }

   private void drapeRiser(double[] xyz, double[] uv, double sa, double ta, double sb, double tb, double a, double b) {
      if (Double.isFinite(b) && !(Math.abs(a - b) < 1.0E-4)) {
         double hi = Math.max(a, b);
         double lo = Math.min(a, b);
         bilinear(xyz, 3, sa, ta, this.cellXyz, 0);
         bilinear(xyz, 3, sb, tb, this.cellXyz, 3);
         System.arraycopy(this.cellXyz, 3, this.cellXyz, 6, 3);
         System.arraycopy(this.cellXyz, 0, this.cellXyz, 9, 3);
         this.cellXyz[1] = this.cellXyz[1] + hi;
         this.cellXyz[4] = this.cellXyz[4] + hi;
         this.cellXyz[7] = this.cellXyz[7] + lo;
         this.cellXyz[10] = this.cellXyz[10] + lo;
         bilinear(uv, 2, sa, ta, this.cellUv, 0);
         bilinear(uv, 2, sb, tb, this.cellUv, 2);
         System.arraycopy(this.cellUv, 2, this.cellUv, 4, 2);
         System.arraycopy(this.cellUv, 0, this.cellUv, 6, 2);
         this.emit(this.modelBucket, this.cellXyz, this.cellUv);
      }
   }

   private static void bilinear(double[] q, int n, double s, double t, double[] out, int at) {
      for (int k = 0; k < n; k++) {
         double c0 = q[k];
         double c1 = q[n + k];
         double c2 = q[2 * n + k];
         double c3 = q[3 * n + k];
         out[at + k] = c0 + (c1 - c0) * s + (c3 - c0) * t + (c2 - c1 - c3 + c0) * s * t;
      }
   }

   @Override
   public void screen(int layer, double x, double y, double z, String mode, double intensity, double near, double far, double rays) {
      CloverVfxMove.Layer l = this.cast.move().layers().get(layer);
      if (!this.hidden(l)) {
         this.toCam(x, y, z);
         if ("dim".equals(mode)) {
            double k = CloverScreenFlash.screenWeight(intensity, near, far, this.p.length(), 1.0);
            if (k > 0.0) {
               this.creditSkillQuads(this.worldSkillQuads, this.cast.move().id(), layer, 1, this.currentCueKind, this.currentCastBuild);
            }

            this.dim(k, intensity, near, far, this.p.x + this.camera.x, this.p.y + this.camera.y, this.p.z + this.camera.z, this.cast.move().id());
         } else {
            double authored = CloverScreenFlash.screenWeight(intensity, near, far, this.p.length(), this.flashScale);
            boolean participant = this.cast.entityId() == this.flashViewerId
               || CloverScreenFlash.struck(this.cast.entityId(), this.cast.move().id(), this.cast.startTick(), this.flashGameTime);
            double distance = this.flashEye.distance(this.p.x + this.camera.x, this.p.y + this.camera.y, this.p.z + this.camera.z);
            double fw = CloverScreenFlash.viewerWeight(authored, participant, distance);
            if (fw > 0.0) {
               this.creditSkillQuads(this.worldSkillQuads, this.cast.move().id(), layer, 1, this.currentCueKind, this.currentCastBuild);
            }

            this.flash = Math.max(this.flash, fw);
         }
      }
   }

   private void dim(double k, double intensity, double near, double far, double x, double y, double z, String move) {
      if (k > this.dim) {
         this.dim = k;
         this.awakeningLight = "knight_awakening".equals(move);
         this.dimIntensity = intensity;
         this.dimNear = near;
         this.dimFar = far;
         this.dimX = x;
         this.dimY = y;
         this.dimZ = z;
      }
   }

   private void creditSkillQuads(Map<String, Integer> dest, String moveId, int layerIndex, int quads, @Nullable String cueKind, @Nullable SkillBuild build) {
      List<List<String>> perLayer = this.moveLayerSkills.get(moveId);
      if (perLayer != null && layerIndex >= 0 && layerIndex < perLayer.size()) {
         attributeSkillQuads(perLayer.get(layerIndex), cueKind, build, quads, dest);
      }
   }

   public static void attributeSkillQuads(List<String> layerSkills, @Nullable String cueKind, @Nullable SkillBuild build, int quads, Map<String, Integer> dest) {
      if (quads > 0 && layerSkills != null && !layerSkills.isEmpty()) {
         if (layerSkills.size() == 1) {
            dest.merge(layerSkills.getFirst(), quads, Integer::sum);
         } else if (cueKind != null && layerSkills.contains(cueKind)) {
            dest.merge(cueKind, quads, Integer::sum);
         } else {
            boolean anyActive = false;
            if (build != null && !build.isEmpty()) {
               for (String nodeId : layerSkills) {
                  if (build.active(nodeId)) {
                     dest.merge(nodeId, quads, Integer::sum);
                     anyActive = true;
                  }
               }
            }

            if (!anyActive) {
               for (String nodeIdx : layerSkills) {
                  dest.merge(nodeIdx, quads, Integer::sum);
               }
            }
         }
      }
   }

   public static int lastQuads() {
      return INSTANCE.totalQuads;
   }

   public static int lastSkillQuads(String nodeId) {
      if (nodeId != null && !nodeId.isEmpty()) {
         CloverMoveVfxRenderer r = INSTANCE;
         int world = r.worldSkillQuads.getOrDefault(nodeId, 0);
         int hand = r.frameCount - r.handSkillQuadsFrame <= 1L ? r.handSkillQuads.getOrDefault(nodeId, 0) : 0;
         return world + hand;
      } else {
         return 0;
      }
   }

   public static Map<String, Integer> lastSkillQuadsSnapshot() {
      CloverMoveVfxRenderer r = INSTANCE;
      Map<String, Integer> out = new LinkedHashMap<>(r.worldSkillQuads);
      if (r.frameCount - r.handSkillQuadsFrame <= 1L) {
         for (Entry<String, Integer> e : r.handSkillQuads.entrySet()) {
            out.merge(e.getKey(), e.getValue(), Integer::sum);
         }
      }

      return Collections.unmodifiableMap(out);
   }

   public static boolean hasGatedVisualLayers(String book, String nodeId) {
      if (nodeId != null && !nodeId.isEmpty()) {
         Set<String> set = INSTANCE.gatedSkillNodesByBook.get(book);
         return set != null && set.contains(nodeId);
      } else {
         return false;
      }
   }

   public static double lastDim() {
      return INSTANCE.dim;
   }

   public static int lastQuads(String name) {
      int n = 0;

      for (CloverMoveVfxRenderer.Bucket b : INSTANCE.order) {
         if (b.tex.sheet().getPath().endsWith(name)) {
            n += b.quads;
         }
      }

      return n;
   }

   public static int lastHandQuads(String name) {
      CloverMoveVfxRenderer r = INSTANCE;
      if (r.frameCount - r.submittedHandQuadsFrame <= 1L && !r.submittedHandQuads.isEmpty()) {
         int sum = 0;

         for (Entry<Identifier, Integer> e : r.submittedHandQuads.entrySet()) {
            if (e.getKey().getPath().endsWith(name)) {
               sum += e.getValue();
            }
         }

         if (sum > 0) {
            return sum;
         }
      }

      return r.submittedOffhandSheet != null && r.frameCount - r.submittedOffhandFrame <= 1L && r.submittedOffhandSheet.sheet().getPath().endsWith(name)
         ? r.submittedOffhandQuads
         : 0;
   }

   public static void qaHide(boolean hidden) {
      qaHidden = hidden;
   }

   public static boolean suppressed() {
      return qaHidden || INSTANCE.disabled;
   }

   public static String handStats() {
      return INSTANCE.handEvents + " hand events, " + INSTANCE.handSubmits + " submitted";
   }

   public static boolean packInUse() {
      return INSTANCE.pack;
   }

   public static int lastLive() {
      return INSTANCE.live;
   }

   public static int lastLiveCap() {
      return INSTANCE.liveCap;
   }

   public static int activeSkillCueSpans() {
      return INSTANCE.skillCues.activeSpanCount();
   }

   private static final class Bucket {
      final CloverVfxMove move;
      final CloverVfxMove.Tex tex;
      float[] data = new float[CloverMoveVfxRenderer.FLOATS_PER_QUAD * 64];
      int quads;
      int first;
      double depth;
      boolean dirty;

      Bucket(CloverVfxMove move, CloverVfxMove.Tex tex) {
         this.move = move;
         this.tex = tex;
      }
   }

   private record CueDraw(int owner, String move, int layer, int subject, String kind, long start) {
   }

   private record DecodedSheet(Identifier id, TextureContents contents) {
   }

   private static final class Drape {
      final double[] corners = new double[12];
      final double[] shift = new double[1024];
      int na;
      int nb;
      long sampledAt = Long.MIN_VALUE;
      long seenFrame;
   }

   private record DrapeKey(int entity, long start, int layer, int face) {
   }

   private record FpHaloBatch(int firstQuad, int quadCount, int blend, Identifier sheet) {
   }

   private record HandLayer(
      CloverVfxMove.Layer layer,
      CloverVfxMove.Tex tex,
      int frame,
      double rotX,
      double rotY,
      double rotZ,
      double scale,
      @Nullable String clip,
      double clipTime,
      String moveId,
      int layerIndex,
      @Nullable String cueKind,
      @Nullable SkillBuild build,
      @Nullable CloverMoveDef.Halo halo,
      @Nullable float[] haloLook
   ) {
   }

   private record ModeRun(
      ModeStatePayload state,
      CloverMoveDef def,
      CloverMoveMotion motion,
      CloverActiveCasts.Cast onset,
      CloverActiveCasts.Cast end,
      CloverCastRig onsetRig,
      CloverCastRig endRig,
      List<Predicate<CloverMoveDef.Layer>> only,
      boolean bookDrawn
   ) {
   }

   private static final class SheetWarmup {
      final ArrayBlockingQueue<CloverMoveVfxRenderer.DecodedSheet> ready = new ArrayBlockingQueue<>(8);
      final AtomicBoolean cancelled = new AtomicBoolean();
      volatile boolean done;

      SheetWarmup(ResourceManager resources, List<Identifier> ids, Set<Identifier> uploaded) {
         Util.backgroundExecutor().execute(() -> {
            try {
               for (Identifier id : ids) {
                  if (this.cancelled.get()) {
                     return;
                  }

                  if (!uploaded.contains(id)) {
                     TextureContents contents;
                     try {
                        contents = TextureContents.load(resources, id);
                     } catch (IOException var14) {
                        BlockClover.LOGGER.warn("Move VFX: missing texture {}", id, var14);
                        contents = TextureContents.createMissing();
                     }

                     if (this.cancelled.get()) {
                        contents.close();
                        return;
                     }

                     CloverMoveVfxRenderer.DecodedSheet item = new CloverMoveVfxRenderer.DecodedSheet(id, contents);
                     boolean queued = false;

                     while (!this.cancelled.get()) {
                        try {
                           if (this.ready.offer(item, 50L, TimeUnit.MILLISECONDS)) {
                              queued = true;
                              break;
                           }
                        } catch (InterruptedException var15) {
                           Thread.currentThread().interrupt();
                           break;
                        }
                     }

                     if (!queued) {
                        contents.close();
                        return;
                     }

                     if (this.cancelled.get()) {
                        this.drainAndClose();
                        return;
                     }
                  }
               }
            } finally {
               this.done = true;
               if (this.cancelled.get()) {
                  this.drainAndClose();
               }
            }
         });
      }

      void cancel() {
         this.cancelled.set(true);
         this.drainAndClose();
      }

      void drainAndClose() {
         CloverMoveVfxRenderer.DecodedSheet item;
         while ((item = this.ready.poll()) != null) {
            item.contents().close();
         }
      }
   }
}
