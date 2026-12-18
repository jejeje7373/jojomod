package com.blockclover.mixin;

import com.blockclover.client.character.ComboOneEquipment;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({EquipmentLayerRenderer.class})
abstract class ArticulatedArmorMixin {
   @Redirect(
      method = {"renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"
      )
   )
   private <S> void blockclover$armor(
      OrderedSubmitNodeCollector collector,
      Model<? super S> model,
      S state,
      PoseStack stack,
      RenderType type,
      int light,
      int overlay,
      int tint,
      @Nullable TextureAtlasSprite sprite,
      int outline,
      @Nullable CrumblingOverlay damage
   ) {
      if (!(model.getClass() == PlayerModel.class && state instanceof AvatarRenderState avatar)
         || !ComboOneEquipment.submitArmor(collector, (PlayerModel)model, avatar, stack, type, light, overlay, tint, sprite, outline, damage)) {
         collector.submitModel(model, state, stack, type, light, overlay, tint, sprite, outline, damage);
      }
   }
}
