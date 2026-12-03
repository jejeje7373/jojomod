package net.arna.jcraft.client.renderer.entity;

import java.util.List;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.layer.HGNetGlowLayer;
import net.arna.jcraft.common.entity.projectile.HGNetEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class HGNetRenderer extends AbstractEntityRenderer<HGNetEntity> {
   protected static final List<ResourceLocation> SKINS = IntStream.range(0, 4).mapToObj(i -> JCraft.id("textures/entity/hg_nets/" + i + ".png")).toList();
   public static final String ID = "hg_nets";

   public HGNetRenderer(@NonNull Context context) {
      super(
         AzEntityRendererConfig.<HGNetEntity>builder(entity -> JCraft.id("geo/%s.geo.json".formatted("hg_nets")), entity -> SKINS.get(entity.getSkin()))
            .setAnimatorProvider(() -> new AbstractEntityRenderer.EntityAnimator<>("hg_nets"))
            .setRenderEntry(pc -> {
               HGNetEntity entity = (HGNetEntity)pc.animatable();
               if (entity.tickCount < 5) {
                  HGNetEntity.SPAWN.sendForEntity(entity);
               } else if (entity.getState() == 3) {
                  HGNetEntity.WILT.sendForEntity(entity);
               } else if (entity.getState() == 2) {
                  HGNetEntity.CONSTRICT.sendForEntity(entity);
               } else {
                  HGNetEntity.IDLE.sendForEntity(entity);
               }

               return pc;
            })
            .addRenderLayer(new HGNetGlowLayer())
            .setShadowRadius(1.25F)
            .build(),
         context
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public boolean shouldShowName(@NonNull HGNetEntity animatable) {
      if (animatable == null) {
         throw new NullPointerException("animatable is marked non-null but is null");
      } else {
         return false;
      }
   }
}
