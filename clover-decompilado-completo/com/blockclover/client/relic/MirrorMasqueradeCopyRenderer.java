package com.blockclover.client.relic;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.party.ClientParties;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.NpcLooks;
import com.blockclover.relic.spell.MirrorMasqueradeCopyEntity;
import com.blockclover.relic.spell.MirrorMasqueradeRules;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class MirrorMasqueradeCopyRenderer extends EntityRenderer<MirrorMasqueradeCopyEntity, MirrorMasqueradeCopyRenderer.CopyState> {
   private static final float PLAYER_SCALE = 0.9375F;
   private static final String WALK_TAKE = "ue_melee_s2_walk_f_0_loop_ip";
   public static volatile boolean lastHadLook;
   public static volatile String lastDebug = "none";
   private final PlayerModel playerModel;
   private final ItemModelResolver itemModelResolver;

   public MirrorMasqueradeCopyRenderer(Context context) {
      super(context);
      this.playerModel = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false);
      this.itemModelResolver = context.getItemModelResolver();
      this.shadowRadius = 0.42F;
   }

   public MirrorMasqueradeCopyRenderer.CopyState createRenderState() {
      return new MirrorMasqueradeCopyRenderer.CopyState();
   }

   public void extractRenderState(MirrorMasqueradeCopyEntity copy, MirrorMasqueradeCopyRenderer.CopyState state, float partialTick) {
      super.extractRenderState(copy, state, partialTick);
      LivingEntity caster = copy.caster();
      if (caster != null) {
         HumanoidMobRenderer.extractHumanoidRenderState(caster, state, partialTick, this.itemModelResolver);
      }

      state.id = copy.getId();
      state.bodyRot = Mth.lerp(partialTick, copy.yRotO, copy.getYRot());
      state.yRot = 0.0F;
      state.xRot = 0.0F;
      state.isCrouching = false;
      state.showCape = false;
      state.roadWardrobe = null;
      state.roadCastBody = false;
      if (caster instanceof AbstractClientPlayer player) {
         state.skin = player.getSkin();
         state.appearance = ClientAppearances.effective(player.getUUID());
         state.casterTag = "player:" + player.getId();
      } else if (caster instanceof Avatar avatar) {
         state.appearance = ClientAppearances.effective(avatar.getUUID());
         state.casterTag = "avatar:" + avatar.getId();
      } else if (caster instanceof CloverPerson person) {
         state.appearance = person.appearance();
         state.casterTag = "person:" + person.look();
         if ("road_seller".equals(person.npcId()) || "road_scribe".equals(person.npcId())) {
            state.roadWardrobe = person.npcId();
         }

         String var8 = person.look();
         switch (var8) {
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
               state.roadWardrobe = person.look();
               state.roadCastBody = true;
         }
      } else {
         state.appearance = NpcLooks.get("commoner").appearance();
         state.casterTag = caster == null ? "null" : caster.getClass().getSimpleName();
      }

      double speed = Math.hypot(copy.getX() - copy.xo, copy.getZ() - copy.zo);
      double sec = Math.max(0.0, ((float)copy.level().getGameTime() + partialTick) / 20.0);
      String idle = ComboOneMotion.meleeTake("idle");
      String take = speed > 0.015 ? "ue_melee_s2_walk_f_0_loop_ip" : idle;
      double dur = Math.max(0.05, ComboOneMotion.locomotionDuration(take));
      ComboOneMotion.Pose pose = ComboOneMotion.sampleLocomotion(take, sec % dur, true);
      if (take.equals(idle)) {
         pose = pose.aimHead(0.0F, 0.0F, 1.0F, 1.0F);
      }

      state.clipId = take;
      state.pose = pose;
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer viewer = mc.player;
      boolean friendly = caster != null
         && viewer != null
         && (viewer == caster || ClientParties.isMember(caster.getUUID()) || CloverLotusCombat.ally(caster, viewer));
      double close = 0.0;
      if (viewer != null) {
         Vec3 vp = viewer.position();
         Vec3 cp = copy.position();
         close = MirrorMasqueradeRules.glassOutlineAlpha(new double[]{vp.x, vp.y, vp.z}, new double[]{cp.x, cp.y, cp.z});
      }

      double shimmer = 0.5 + 0.5 * Math.sin(sec * 5.2 + copy.copyIndex() * 2.1);
      double silverMix = friendly ? 0.14 + 0.06 * shimmer : close * (0.08 + 0.05 * shimmer);
      int r = (int)Math.round(255.0 * (1.0 - silverMix) + 204.0 * silverMix);
      int g = (int)Math.round(255.0 * (1.0 - silverMix) + 226.0 * silverMix);
      int b = (int)Math.round(255.0 * (1.0 - silverMix) + 248.0 * silverMix);
      state.tint = ARGB.color(255, Mth.clamp(r, 0, 255), Mth.clamp(g, 0, 255), Mth.clamp(b, 0, 255));
   }

   static void modify(MirrorMasqueradeCopyEntity copy, MirrorMasqueradeCopyRenderer.CopyState state) {
      applyCharacterData(state);
   }

   private static void applyCharacterData(MirrorMasqueradeCopyRenderer.CopyState state) {
      CharacterRenderer.extract(state.id, state.appearance, state);
      if (state.getRenderData(CharacterRenderer.LOOK) == null) {
         CharacterRenderer.request(state.appearance);
      }

      if (state.roadWardrobe != null) {
         state.setRenderData(CharacterRenderer.ROAD_WARDROBE, state.roadWardrobe);
      }

      if (state.roadCastBody) {
         state.setRenderData(CharacterRenderer.ROAD_CAST_BODY, true);
      }

      if (state.pose != null) {
         CharacterRenderer.poseArticulated(state, state.pose, state.clipId);
      }

      boolean hasLook = state.getRenderData(CharacterRenderer.LOOK) != null || state.roadCastBody;
      lastHadLook = hasLook;
      lastDebug = "caster="
         + state.casterTag
         + " look="
         + hasLook
         + " outfit="
         + (state.appearance == null ? "null" : state.appearance.outfit())
         + " hair="
         + (state.appearance == null ? "null" : state.appearance.get("hair"))
         + " clip="
         + state.clipId;
   }

   public void submit(MirrorMasqueradeCopyRenderer.CopyState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
      if (state.getRenderData(CharacterRenderer.LOOK) == null || state.getRenderData(CharacterRenderer.COMBO_ONE) == null) {
         applyCharacterData(state);
      }

      boolean hasLook = state.getRenderData(CharacterRenderer.LOOK) != null || state.roadCastBody;
      lastHadLook = hasLook;
      lastDebug = "caster="
         + state.casterTag
         + " look="
         + hasLook
         + " outfit="
         + (state.appearance == null ? "null" : state.appearance.outfit())
         + " hair="
         + (state.appearance == null ? "null" : state.appearance.get("hair"))
         + " clip="
         + state.clipId;
      poseStack.pushPose();
      poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.bodyRot));
      poseStack.scale(-0.9375F, -0.9375F, 0.9375F);
      poseStack.translate(0.0F, -1.501F, 0.0F);
      RenderType skinType = RenderTypes.entityCutout(state.skin.body().texturePath());
      boolean drawn = CharacterRenderer.submitBody(
         collector, this.playerModel, skinType, state, poseStack, state.lightCoords, OverlayTexture.NO_OVERLAY, state.tint, 0, camera
      );
      if (!drawn) {
         collector.submitModel(this.playerModel, state, poseStack, skinType, state.lightCoords, OverlayTexture.NO_OVERLAY, state.tint, null, 0, null);
      }

      poseStack.popPose();
   }

   public static final class CopyState extends AvatarRenderState {
      CloverAppearance appearance = NpcLooks.get("commoner").appearance();
      String roadWardrobe;
      boolean roadCastBody;
      ComboOneMotion.Pose pose;
      String clipId = "";
      int tint = -1;
      String casterTag = "null";
   }
}
