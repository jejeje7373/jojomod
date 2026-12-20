package com.blockclover.client.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.QuestSites;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers;

public final class DrillPropRenderer<R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<DrillProp, R> {
   private static final DataTicket<Float> SWING = DataTicket.create("blockclover_swing", Float.class);
   private final DrillProp.Kind kind;

   private DrillPropRenderer(Context context, DrillProp.Kind kind) {
      super(context, new DefaultedEntityGeoModel(BlockClover.id(kind.id)));
      this.kind = kind;

      this.shadowRadius = switch (kind) {
         case DUMMY -> 0.5F;
         case CROW -> 0.25F;
         case BROKEN_CART -> 0.95F;
         case TORN_HEDGE -> 0.85F;
         case GRAIN_SACK -> 0.42F;
         case WRAPPED_PARCEL -> 0.32F;
         case WHEEL_PIN, SCOUT_MAP -> 0.25F;
         default -> 0.0F;
      };
   }

   protected int getBlockLightLevel(DrillProp prop, BlockPos pos) {
      return this.kind != DrillProp.Kind.MOTE && this.kind != DrillProp.Kind.GILDING ? super.getBlockLightLevel(prop, this.lit(prop, pos)) : 15;
   }

   protected int getSkyLightLevel(DrillProp prop, BlockPos pos) {
      return super.getSkyLightLevel(prop, this.lit(prop, pos));
   }

   private BlockPos lit(DrillProp prop, BlockPos pos) {
      return this.kind == DrillProp.Kind.TARGET ? pos.relative(prop.getDirection()) : pos;
   }

   public void captureDefaultRenderState(DrillProp prop, Void relatedObject, R state, float partialTick) {
      super.captureDefaultRenderState(prop, relatedObject, state, partialTick);
      state.addGeckolibData(
         SWING, this.kind == DrillProp.Kind.SWING ? (float)DrillRules.swing((float)prop.level().getGameTime() + partialTick, prop.spot()) : 0.0F
      );
   }

   public void extractRenderState(DrillProp prop, R state, float partialTick) {
      super.extractRenderState(prop, state, partialTick);
      if (prop.carrier() instanceof LivingEntity carrier) {
         Vec3 at = carrier.getPosition(partialTick)
            .add(new Vec3(-0.42, carrier.getBbHeight() * 0.78, 0.1).yRot(-carrier.getPreciseBodyRotation(partialTick) * (float) (Math.PI / 180.0)));
         state.x = at.x;
         state.y = at.y;
         state.z = at.z;
      } else if (this.kind == DrillProp.Kind.CROW && prop.sinceHit() >= 0L) {
         double t = ((float)prop.sinceHit() + partialTick) / 40.0F;
         Vec3 away = Vec3.directionFromRotation(0.0F, prop.getYRot()).scale(16.0 * t * t + 4.0 * t);
         state.x = state.x + away.x;
         state.y += 12.0 * t;
         state.z = state.z + away.z;
      } else if (this.kind == DrillProp.Kind.MOTE) {
         state.y = state.y + 0.15 * Math.sin(((float)prop.level().getGameTime() + partialTick) * 0.08 + prop.spot());
      }
   }

   protected boolean affectedByCulling(DrillProp prop) {
      return this.kind != DrillProp.Kind.CROW
         && this.kind != DrillProp.Kind.LOG
         && this.kind != DrillProp.Kind.BROKEN_CART
         && this.kind != DrillProp.Kind.TORN_HEDGE;
   }

   protected float calculateYRot(DrillProp prop, float headYRot, float partialTick) {
      Entity carrier = prop.carrier();
      return carrier == null ? prop.getYRot() : carrier.getPreciseBodyRotation(partialTick);
   }

   protected void applyRotations(RenderPassInfo<R> info, PoseStack pose, float scale) {
      float swing = (Float)info.getOrDefaultGeckolibData(SWING, 0.0F);
      if (swing != 0.0F) {
         pose.mulPose(Axis.XP.rotation(swing));
      }

      super.applyRotations(info, pose, scale);
   }

   @EventBusSubscriber(
      modid = "blockclover",
      value = {Dist.CLIENT}
   )
   static final class Registration {
      private Registration() {
      }

      @SubscribeEvent
      static void renderers(RegisterRenderers event) {
         QuestSites.PROPS.forEach((kind, type) -> event.registerEntityRenderer((EntityType)type.get(), context -> new DrillPropRenderer(context, kind)));
      }
   }
}
