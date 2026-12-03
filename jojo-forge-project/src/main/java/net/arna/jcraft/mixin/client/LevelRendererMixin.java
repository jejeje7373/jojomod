package net.arna.jcraft.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import java.util.SortedSet;
import net.arna.jcraft.client.rendering.api.callbacks.PostWorldRenderCallback;
import net.arna.jcraft.client.rendering.skybox.SkyBoxManager;
import net.arna.jcraft.client.util.BlockBreakerClient;
import net.arna.jcraft.client.util.JClientUtils;
import net.arna.jcraft.mixin_logic.StillDepthHolder;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LevelRenderer.class})
public class LevelRendererMixin {
   @Shadow
   @Final
   private Minecraft minecraft;
   @Unique
   private Entity entity;
   @Unique
   private float tsStartPartialTick;
   @Unique
   private float tsStartRainLevel;

   @Inject(
      method = {"renderLevel"},
      slice = {@Slice(
         from = @At(
            value = "FIELD:LAST",
            opcode = 180,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;transparencyChain:Lnet/minecraft/client/renderer/PostChain;"
         )
      )},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/PostChain;process(F)V"
      ), @At(
         value = "INVOKE",
         target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V",
         ordinal = 1,
         shift = Shift.AFTER
      )}
   )
   private void hookPostWorldRender(
      PoseStack matrices,
      float tickDelta,
      long nanoTime,
      boolean renderBlockOutline,
      Camera camera,
      GameRenderer renderer,
      LightTexture lmTexManager,
      Matrix4f matrix4f,
      CallbackInfo ci
   ) {
      ((StillDepthHolder)Minecraft.getInstance().getMainRenderTarget()).jcraft$freezeDepth();
      ((PostWorldRenderCallback)PostWorldRenderCallback.EVENT.invoker()).onWorldRendered(matrices, camera, tickDelta, nanoTime);
   }

   @ModifyArg(
      method = {"renderLevel"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"
      ),
      index = 1
   )
   private float freezePrecipitationInTimestop(float partialTick) {
      if (!JClientUtils.isInTSRange(Minecraft.getInstance().cameraEntity)) {
         this.tsStartPartialTick = partialTick;
         return partialTick;
      } else {
         return this.tsStartPartialTick;
      }
   }

   @ModifyExpressionValue(
      method = {"renderSnowAndRain"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"
      )}
   )
   private float restoreRainLevelInTS(float original) {
      if (!JClientUtils.isInTSRange(Minecraft.getInstance().cameraEntity)) {
         this.tsStartRainLevel = original;
         return original;
      } else {
         return this.tsStartRainLevel;
      }
   }

   @Inject(
      method = {"tick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void cancelTickInTS(CallbackInfo ci) {
      if (JClientUtils.isInTSRange(Minecraft.getInstance().cameraEntity)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"renderSky"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void renderSky(PoseStack matrices, Matrix4f matrix4f, float tickDelta, Camera camera, boolean bl, Runnable runnable, CallbackInfo ci) {
      SkyBoxManager skyboxManager = SkyBoxManager.getInstance();
      if (skyboxManager.isEnabled() && skyboxManager.getCurrentSkybox() != null) {
         runnable.run();
         skyboxManager.renderSkyBox(matrices, matrix4f, tickDelta, camera, bl);
         ci.cancel();
      }
   }

   @ModifyArg(
      method = {"renderEntity"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
      )
   )
   private Entity jcraft$deltaTick(Entity entity) {
      this.entity = entity;
      return entity;
   }

   @ModifyArg(
      method = {"renderEntity"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
      ),
      index = 5
   )
   private float jcraft$deltaTick(float yaw) {
      return JComponentPlatformUtils.getTimeStopData(this.entity).isPresent() && JComponentPlatformUtils.getTimeStopData(this.entity).get().getTicks() > 0
         ? 0.0F
         : yaw;
   }

   @ModifyExpressionValue(
      method = {"renderLevel"},
      at = {@At(
         value = "INVOKE",
         target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;long2ObjectEntrySet()Lit/unimi/dsi/fastutil/objects/ObjectSet;"
      )}
   )
   private ObjectSet<Entry<SortedSet<BlockDestructionProgress>>> injectBlockBreakerBreakage(ObjectSet<Entry<SortedSet<BlockDestructionProgress>>> original) {
      if (BlockBreakerClient.isEmpty()) {
         return original;
      } else {
         ObjectOpenHashSet<Entry<SortedSet<BlockDestructionProgress>>> set = new ObjectOpenHashSet(original);
         set.addAll(BlockBreakerClient.getBreakStates());
         return set;
      }
   }
}
