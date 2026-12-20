package com.blockclover.client.npc;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.WardenPresentation;
import com.blockclover.client.combat.WitchPresentation;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.encounter.ClientFightGroups.Visibility;
import com.blockclover.client.magic.ClientCasterRide;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.combat.FighterPhase;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.NpcLooks;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState.ShadowPiece;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class PersonRenderer extends LivingEntityRenderer<CloverPerson, AvatarRenderState, PlayerModel> {
   private static final float PLAYER_SCALE = 0.9375F;
   private static final long COMPOSE_MILLIS = 3000L;
   private static final ContextKey<Boolean> COMPOSING = new ContextKey(BlockClover.id("person_composing"));
   private static final Map<CloverAppearance, Long> MISSING = new HashMap<>();
   private static final Set<CloverAppearance> PLACEHOLDERS = new HashSet<>();

   PersonRenderer(Context context) {
      super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
      this.addLayer(
         new HumanoidArmorLayer(
            this, ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), part -> new PlayerModel(part, false)), context.getEquipmentRenderer()
         )
      );
      this.addLayer(new PlayerItemInHandLayer(this));
   }

   public AvatarRenderState createRenderState() {
      return new AvatarRenderState();
   }

   protected int getBlockLightLevel(CloverPerson person, BlockPos pos) {
      int light = super.getBlockLightLevel(person, pos);
      if (WardenPresentation.isWarden(person)) {
         return Math.max(light, 11);
      } else {
         FighterPhase phase = FighterPhase.of(person);
         return phase != null
               && (phase.kit().equals("hage_trial_knight") || phase.kit().equals("hage_final_knight"))
               && ClientFightGroups.visibility(person) == Visibility.FULL
            ? Math.max(light, 8 + 2 * Math.clamp((long)phase.index(), 0, 2))
            : light;
      }
   }

   public void extractRenderState(CloverPerson person, AvatarRenderState state, float partialTick) {
      super.extractRenderState(person, state, partialTick);
      HumanoidMobRenderer.extractHumanoidRenderState(person, state, partialTick, this.itemModelResolver);
      state.rightArmPose = armPose(person, HumanoidArm.RIGHT);
      state.leftArmPose = armPose(person, HumanoidArm.LEFT);
      state.id = person.getId();
      Vec3 ride = ClientCasterRide.offset(person, partialTick);
      state.x = state.x + ride.x;
      state.y = state.y + ride.y;
      state.z = state.z + ride.z;
      if (WardenPresentation.isWarden(person)) {
         float hover = WardenPresentation.hoverLift(person, partialTick);
         state.y += hover;
      }
   }

   static void modify(CloverPerson person, AvatarRenderState state) {
      CloverPlayerAnimations.extractLiving(person, state);
      float shown = PersonFade.of(person);
      if (shown < 1.0F) {
         state.setRenderData(CharacterRenderer.FADE, shown);
         state.shadowPieces.replaceAll(s -> new ShadowPiece(s.relativeX(), s.relativeY(), s.relativeZ(), s.shapeBelow(), s.alpha() * shown));
      }

      CharacterRenderer.extract(person.getId(), person.appearance(), state);
      if (!CharacterRenderMode.get().draws) {
         NpcBooks.visible(person, state.bodyRot);
      } else {
         if (state.getRenderData(CharacterRenderer.LOOK) != null) {
            MISSING.remove(person.appearance());
         } else if (Util.getMillis() - MISSING.computeIfAbsent(person.appearance(), look -> Util.getMillis()) < 3000L) {
            state.setRenderData(COMPOSING, true);
         } else {
            if (PLACEHOLDERS.add(person.appearance())) {
               BlockClover.LOGGER.warn("Person {}: look {} cannot be drawn; the commoner stands in", person.npcId(), person.appearance());
            }

            CharacterRenderer.extract(person.getId(), NpcLooks.get("commoner").appearance(), state);
         }

         if (person.npcId().equals("road_seller") || person.npcId().equals("road_scribe")) {
            state.setRenderData(CharacterRenderer.ROAD_WARDROBE, person.npcId());
         }

         String hover = person.look();
         switch (hover) {
            case "road_mage_fire":
            case "road_mage_gale":
            case "road_mage_water":
            case "portal_warden":
            case "portal_sentry":
            case "temple_watchman":
            case "temple_warden_shield":
            case "temple_warden_blade":
            case "temple_warden_spear":
            case "road_hunter":
               state.setRenderData(CharacterRenderer.ROAD_WARDROBE, person.look());
               state.setRenderData(CharacterRenderer.ROAD_CAST_BODY, true);
            default:
               PersonMotion.apply(person, state);
               WitchPresentation.extract(person, state);
               WardenPresentation.extract(person, state);
               if (WardenPresentation.isWarden(person)) {
                  float hoverx = WardenPresentation.hoverLift(person, state.partialTick);
                  state.shadowPieces.replaceAll(s -> new ShadowPiece(s.relativeX(), s.relativeY() - hover, s.relativeZ(), s.shapeBelow(), s.alpha()));
               }

               NpcBooks.visible(person, state.bodyRot);
               if (PersonMotion.enabled && state.getRenderData(CharacterRenderer.COMBO_ONE) == null) {
                  CharacterRenderer.finishContext(state);
               }

               state.setRenderData(CharacterRenderer.GROUPED_SKIN, PersonMotion.grouped ? PersonMotion.skinStep(person, state) : 0);
         }
      }
   }

   private static ArmPose armPose(CloverPerson person, HumanoidArm arm) {
      return person.getItemHeldByArm(arm).isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
   }

   protected AABB getBoundingBoxForCulling(CloverPerson person) {
      return WitchPresentation.culling(person, super.getBoundingBoxForCulling(person));
   }

   public Identifier getTextureLocation(AvatarRenderState state) {
      return state.skin.body().texturePath();
   }

   @Nullable
   protected RenderType getRenderType(AvatarRenderState state, boolean visible, boolean transparent, boolean glowing) {
      return state.getRenderData(COMPOSING) == null && !(state.getRenderDataOrDefault(CharacterRenderer.FADE, 1.0F) <= 0.0F)
         ? super.getRenderType(state, visible, transparent, glowing)
         : null;
   }

   protected boolean shouldRenderLayers(AvatarRenderState state) {
      return state.getRenderData(COMPOSING) == null
         && (Float)state.getRenderDataOrDefault(CharacterRenderer.FADE, 1.0F) > 0.0F
         && super.shouldRenderLayers(state);
   }

   protected void scale(AvatarRenderState state, PoseStack poseStack) {
      poseStack.scale(0.9375F, 0.9375F, 0.9375F);
   }

   protected boolean shouldShowName(CloverPerson person, double distance) {
      return false;
   }
}
