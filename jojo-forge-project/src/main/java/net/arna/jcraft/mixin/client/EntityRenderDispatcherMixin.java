package net.arna.jcraft.mixin.client;

import java.util.HashMap;
import java.util.Map;
import net.arna.jcraft.client.renderer.entity.PlayerCloneRenderer;
import net.arna.jcraft.client.rendering.CloneSkinTracker;
import net.arna.jcraft.client.util.JClientUtils;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin({EntityRenderDispatcher.class})
public abstract class EntityRenderDispatcherMixin {
   @Unique
   private final Map<String, PlayerCloneRenderer> cloneRenderers = new HashMap<>();

   @Shadow
   public abstract <T extends Entity> EntityRenderer<? super T> getRenderer(T var1);

   @Inject(
      method = {"shouldRender"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private <E extends Entity> void jcraft$shouldRender(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
      Entity e = entity;

      while (!JClientUtils.shouldForceRender(e)) {
         if (e instanceof PlayerCloneEntity clone && !this.getRenderer(clone).shouldRender(clone, frustum, x, y, z)) {
            cir.setReturnValue(false);
            return;
         }

         if (JClientUtils.shouldNotRender(e)) {
            cir.setReturnValue(false);
            return;
         }

         e = e.getVehicle();
         if (e == null) {
            return;
         }
      }

      cir.setReturnValue(true);
   }

   @Inject(
      method = {"getRenderer"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private <T extends Entity> void getCloneRenderer(T entity, CallbackInfoReturnable<EntityRenderer<? super T>> cir) {
      if (entity instanceof PlayerCloneEntity clone) {
         cir.setReturnValue((EntityRenderer)(Object)this.cloneRenderers.getOrDefault(CloneSkinTracker.getModelFor(clone), this.cloneRenderers.get("default")));
      }
   }

   @Inject(
      method = {"onResourceManagerReload"},
      at = {@At("RETURN")},
      locals = LocalCapture.CAPTURE_FAILEXCEPTION
   )
   private void reloadCloneRenderers(ResourceManager manager, CallbackInfo ci, Context context) {
      this.cloneRenderers.clear();
      this.cloneRenderers.put("default", new PlayerCloneRenderer(context, false));
      this.cloneRenderers.put("slim", new PlayerCloneRenderer(context, true));
   }
}
