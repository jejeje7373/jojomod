package com.blockclover.client.magic.book;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.GeoQuad;
import com.geckolib.cache.model.GeoVertex;
import com.geckolib.cache.model.cuboid.GeoCube;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class CloverBookAuraLayer extends GeoRenderLayer<CloverBookFloatRenderer.BookAnimatable, Void, GeoRenderState> {
   private static final int MAX_LEAVES = 8;
   private static final DataTicket<CloverBookAuraLayer.Cast> CAST = DataTicket.create("blockclover_book_aura_cast", CloverBookAuraLayer.Cast.class);
   static final DataTicket<Boolean> CLOSED_HIP = DataTicket.create("blockclover_closed_hip_book", Boolean.class);
   private static final DataTicket<Integer> AUDIT_HOLDER = DataTicket.create("blockclover_page_audit_holder", Integer.class);
   private static final boolean AUDITING = Boolean.getBoolean("blockclover.clientAudit");
   @Nullable
   private static BiConsumer<Integer, CloverBookInk.Mesh> pageMeshObserver;
   private static final DataTicket<NpcBookBatch.Mesh> STAMPED = DataTicket.create("blockclover_npc_book_front", NpcBookBatch.Mesh.class);
   private static final Identifier SIGIL_FOIL = BlockClover.id("textures/grimoire/common_sigils_glow.png");
   private final Identifier glowMap;
   @Nullable
   private BakedGeoModel lastModel;
   private List<CloverBookAuraLayer.Surface> surfaces = List.of();
   @Nullable
   private CloverBookAuraLayer.Surface pageFace;

   CloverBookAuraLayer(GeoRenderer<CloverBookFloatRenderer.BookAnimatable, Void, GeoRenderState> renderer, Identifier glowMap) {
      super(renderer);
      this.glowMap = glowMap;
   }

   @Nullable
   static CloverBookAuraLayer.Cast sample(int entityId, String moveId, double tick, double elapsed, boolean firstPerson) {
      CloverMoveDef move = CloverMoveVfxRenderer.def(moveId);
      if (move == null) {
         return null;
      } else {
         String element = null;
         double strength = 0.0;
         boolean authored = false;

         for (CloverMoveDef.Layer layer : move.layers()) {
            if (layer.kind().equals("bookAura")) {
               authored = true;
               if (!(tick < layer.start()) && !(tick >= layer.end()) && (firstPerson ? layer.firstPerson() : layer.thirdPerson())) {
                  double amount = CloverMoveCore.round6(CloverMoveCore.sampleNum(layer.strength(), tick, 1.0));
                  if (amount > strength) {
                     strength = amount;
                     element = layer.element();
                  }
               }
            }
         }

         CloverCastTable.CastRow row = CloverCastTable.get().cast(moveId);
         String edition = !authored && row != null ? CloverBookAuraRules.edition(row.grimoire()) : null;
         if (edition != null) {
            strength = CloverBookAuraRules.editionStrength(move::beat, tick);
            if (strength > 0.0) {
               element = edition;
            }
         }

         boolean waterFoil = moveId.equals("noelle_water_shield") || moveId.equals("noelle_sea_dragons_nest");
         boolean chainFoil = row != null && "revchi".equals(row.grimoire());
         boolean foilOnly = !authored && (waterFoil || chainFoil);
         if (foilOnly) {
            strength = CloverBookFloatRenderer.Hip.ramp(tick, move.beat("glow"), move.beat("release"))
               * (1.0 - CloverBookFloatRenderer.Hip.ramp(tick, move.beat("dissipate"), move.beat("end")));
            if (strength > 0.0) {
               element = chainFoil ? "chain" : "water";
            }
         }

         return element == null
            ? null
            : new CloverBookAuraLayer.Cast(
               entityId,
               element,
               (float)strength,
               (float)elapsed,
               (float)elapsed,
               firstPerson,
               foilOnly,
               -1.0F,
               row != null && "yuno".equals(row.grimoire()) ? move.beats() : null
            );
      }
   }

   @Nullable
   static CloverBookAuraLayer.Cast overlay(@Nullable CloverBookAuraLayer.Cast mode, @Nullable CloverBookAuraLayer.Cast spell) {
      if (spell == null) {
         return mode;
      } else {
         return mode != null && mode.element().equals(spell.element())
            ? new CloverBookAuraLayer.Cast(
               mode.entityId(),
               mode.element(),
               Math.max(mode.strength(), spell.strength()),
               mode.tick(),
               spell.chargeTick(),
               mode.firstPerson(),
               mode.foilOnly() && spell.foilOnly(),
               -1.0F,
               spell.edgeBeats()
            )
            : spell;
      }
   }

   public void addRenderData(CloverBookFloatRenderer.BookAnimatable book, Void object, GeoRenderState state, float partialTick) {
      if (book.hip) {
         state.addGeckolibData(CLOSED_HIP, true);
      }

      if (book.stamped != null) {
         state.addGeckolibData(STAMPED, book.stamped);
      }

      if (book.aura != null) {
         state.addGeckolibData(CAST, book.aura);
      }

      if (AUDITING && pageMeshObserver != null) {
         state.addGeckolibData(AUDIT_HOLDER, book.entityId);
      }
   }

   static void observePageMesh(@Nullable BiConsumer<Integer, CloverBookInk.Mesh> observer) {
      if (AUDITING) {
         pageMeshObserver = observer;
      }
   }

   public void submitRenderTask(RenderPassInfo<GeoRenderState> info, SubmitNodeCollector collector) {
      if (info.willRender() && info.renderState().hasGeckolibData(STAMPED)) {
         NpcBookBatch.Mesh mesh = (NpcBookBatch.Mesh)info.getGeckolibData(STAMPED);
         info.model()
            .getBone("cover_front")
            .ifPresent(
               board -> info.renderPosed(
                  () -> {
                     PoseStack stack = info.poseStack();
                     stack.pushPose();

                     try {
                        RenderUtil.transformToBone(stack, board);
                        board.translateAwayFromPivotPoint(stack);
                        collector.submitCustomGeometry(
                           stack,
                           RenderTypes.entityCutoutCull(NpcBookBatch.ATLAS),
                           (pose, out) -> NpcBookBatch.quad(pose, out, mesh.quads()[mesh.front()], info.packedLight(), -1, 1.2E-4F)
                        );
                     } finally {
                        stack.popPose();
                     }
                  }
               )
            );
      }

      boolean casting = info.renderState().hasGeckolibData(CAST);
      BiConsumer<Integer, CloverBookInk.Mesh> observer = pageMeshObserver;
      boolean observing = AUDITING && observer != null && info.renderState().hasGeckolibData(AUDIT_HOLDER);
      if ((casting || observing) && info.willRender() && !info.model().isMissingno()) {
         if (casting && this.lastModel != info.model()) {
            this.lastModel = info.model();
            this.surfaces = surfacesOf(this.lastModel);
            this.pageFace = this.surfaces.isEmpty() ? null : surfaceOf(this.lastModel, "pages", this.surfaces.getFirst().corners().getFirst().z);
         }

         CloverBookAuraLayer.Cast cast = casting ? (CloverBookAuraLayer.Cast)info.getGeckolibData(CAST) : null;
         info.renderPosed(
            () -> {
               CloverBookInk.Mesh foil = CloverBookInk.capture(info, this.glowMap, cast == null ? 0.0F : cast.foilAmount(), CloverBookUnlockPage.skip(info));
               CloverBookInk.Mesh detail = CloverBookUnlockPage.ink(info);
               if (cast != null && info.renderState().hasGeckolibData(STAMPED)) {
                  float[] sigil = ((NpcBookBatch.Mesh)info.getGeckolibData(STAMPED)).sigil();
                  GeoBone board = (GeoBone)info.model().getBone("cover_front").orElse(null);
                  if (sigil != null && board != null) {
                     PoseStack stack = info.poseStack();
                     stack.pushPose();

                     try {
                        RenderUtil.transformToBone(stack, board);
                        board.translateAwayFromPivotPoint(stack);
                        float[] drawn = new float[24];
                        Vector3f pos = new Vector3f();

                        for (int i = 0; i < 4; i++) {
                           int k = 3 + 5 * i;
                           int n = 6 * i;
                           stack.last()
                              .pose()
                              .transformPosition(pos.set(sigil[k] + sigil[0] * 1.4E-4F, sigil[k + 1] + sigil[1] * 1.4E-4F, sigil[k + 2] + sigil[2] * 1.4E-4F));
                           drawn[n] = pos.x;
                           drawn[n + 1] = pos.y;
                           drawn[n + 2] = pos.z;
                           drawn[n + 3] = sigil[k + 3];
                           drawn[n + 4] = sigil[k + 4];
                           drawn[n + 5] = cast.foilAmount();
                        }

                        detail = new CloverBookInk.Mesh(SIGIL_FOIL, drawn, 4, detail);
                     } finally {
                        stack.popPose();
                     }
                  }
               }

               CloverBookInk.Mesh ink = new CloverBookInk.Mesh(foil.map(), foil.data(), foil.vertices(), detail);
               if (observing) {
                  observer.accept((Integer)info.getGeckolibData(AUDIT_HOLDER), ink);
               }

               if (cast != null && !this.surfaces.isEmpty()) {
                  this.submitSurfaces(info, cast, ink);
               }
            }
         );
      }
   }

   private void submitSurfaces(RenderPassInfo<GeoRenderState> info, CloverBookAuraLayer.Cast cast, CloverBookInk.Mesh ink) {
      PoseStack stack = info.poseStack();
      List<List<Vector3f>> posed = new ArrayList<>(this.surfaces.size());
      int exposedLeaves = 0;
      List<CloverBookAuraLayer.Surface> sheets = this.surfaces;
      if (this.pageFace != null && CloverBookUnlockPage.skip(info) != null && this.surfaces.size() < 10) {
         sheets = new ArrayList<>(this.surfaces);
         sheets.add(this.pageFace);
      }

      for (int i = 0; i < sheets.size(); i++) {
         CloverBookAuraLayer.Surface surface = sheets.get(i);
         if (surface.visible() && !(surface.bone() instanceof CeremonyBookSkin sheet && !sheet.visibleAt(info.model()))) {
            stack.pushPose();

            try {
               RenderUtil.transformToBone(stack, surface.bone());
               surface.bone().translateAwayFromPivotPoint(stack);
               Matrix4f matrix = stack.last().pose();
               List<Vector3f> corners = new ArrayList<>(4);

               for (Vector3f corner : surface.corners()) {
                  Vector3f posedCorner = surface.bone() instanceof CeremonyBookSkin sheetx ? sheetx.auraCorner(info.model(), corner) : new Vector3f(corner);
                  corners.add(matrix.transformPosition(posedCorner));
               }

               posed.add(corners);
               if (surface.leafIndex() >= 0) {
                  exposedLeaves |= 1 << surface.leafIndex();
               }
            } finally {
               stack.popPose();
            }
         } else if (i < 2) {
            return;
         }
      }

      CloverBookAura.submit(
         new CloverBookAuraPose(
            cast.entityId(),
            cast.element(),
            cast.strength(),
            cast.tick(),
            cast.chargeTick(),
            cast.firstPerson(),
            cast.foilOnly(),
            posed,
            exposedLeaves,
            ink,
            cast.edgeBeats()
         )
      );
   }

   private static List<CloverBookAuraLayer.Surface> surfacesOf(BakedGeoModel model) {
      CloverBookAuraLayer.Surface back = surfaceOf(model, "cover_back");
      CloverBookAuraLayer.Surface front = surfaceOf(model, "cover_front");
      if (back != null && front != null) {
         List<CloverBookAuraLayer.Surface> result = new ArrayList<>(10);
         result.add(back);
         result.add(front);

         for (int i = 1; i <= 8; i++) {
            CloverBookAuraLayer.Surface page = surfaceOf(model, "page_flip_" + i);
            if (page != null) {
               result.add(page);
            }
         }

         return result;
      } else {
         return List.of();
      }
   }

   @Nullable
   private static CloverBookAuraLayer.Surface surfaceOf(BakedGeoModel model, String name) {
      return surfaceOf(model, name, Float.NaN);
   }

   @Nullable
   private static CloverBookAuraLayer.Surface surfaceOf(BakedGeoModel model, String name, float awayFrom) {
      GeoBone bone = (GeoBone)model.getBone(name).orElse(null);
      if (bone == null) {
         return null;
      } else {
         GeoCube[] cubes = CeremonyBookSkin.cubesOf(bone);
         if (cubes == null) {
            return null;
         } else {
            float x0 = Float.POSITIVE_INFINITY;
            float y0 = x0;
            float z0 = x0;
            float x1 = Float.NEGATIVE_INFINITY;
            float y1 = x1;
            float z1 = x1;

            for (GeoCube cube : cubes) {
               for (GeoQuad quad : cube.quads()) {
                  if (quad != null) {
                     for (GeoVertex v : quad.vertices()) {
                        x0 = Math.min(x0, v.posX());
                        x1 = Math.max(x1, v.posX());
                        y0 = Math.min(y0, v.posY());
                        y1 = Math.max(y1, v.posY());
                        z0 = Math.min(z0, v.posZ());
                        z1 = Math.max(z1, v.posZ());
                     }
                  }
               }
            }

            if (x0 < x1 && y0 < y1) {
               float hinge = Math.abs(x0) < Math.abs(x1) ? x0 : x1;
               float fore = hinge == x0 ? x1 : x0;
               float z = Float.isNaN(awayFrom) ? (z0 + z1) * 0.5F : (Math.abs(z0 - awayFrom) > Math.abs(z1 - awayFrom) ? z0 : z1);
               int leafIndex = name.startsWith("page_flip_") ? Integer.parseInt(name.substring("page_flip_".length())) - 1 : -1;
               return new CloverBookAuraLayer.Surface(
                  bone, leafIndex, List.of(new Vector3f(hinge, y1, z), new Vector3f(fore, y1, z), new Vector3f(fore, y0, z), new Vector3f(hinge, y0, z))
               );
            } else {
               return null;
            }
         }
      }
   }

   record Cast(
      int entityId,
      String element,
      float strength,
      float tick,
      float chargeTick,
      boolean firstPerson,
      boolean foilOnly,
      float foil,
      @Nullable Map<String, Double> edgeBeats
   ) {
      Cast(int entityId, String element, float strength, float tick, float chargeTick, boolean firstPerson, boolean foilOnly, float foil) {
         this(entityId, element, strength, tick, chargeTick, firstPerson, foilOnly, foil, null);
      }

      Cast(int entityId, String element, float strength, float tick, float chargeTick, boolean firstPerson, boolean foilOnly) {
         this(entityId, element, strength, tick, chargeTick, firstPerson, foilOnly, -1.0F);
      }

      float foilAmount() {
         return Math.clamp(this.foil >= 0.0F ? this.foil : this.strength * (this.foilOnly ? 1.0F : 0.97F), 0.0F, 1.0F);
      }
   }

   private record Surface(GeoBone bone, int leafIndex, List<Vector3f> corners) {
      boolean visible() {
         if (this.bone.frameSnapshot != null && this.bone.frameSnapshot.isHidden()) {
            return false;
         } else {
            for (GeoBone parent = this.bone.parent(); parent != null; parent = parent.parent()) {
               if (parent.frameSnapshot != null && parent.frameSnapshot.areChildrenHidden()) {
                  return false;
               }
            }

            return true;
         }
      }
   }
}
