package com.blockclover.client.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.quest.site.DrillProp;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Vector4f;

public final class YardTargetGuide {
   private static final Identifier MARKS = BlockClover.id("textures/gui/quest/yard_faces.png");
   private static final Identifier SHADER = BlockClover.id("core/yard_face_marker");
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withLocation(BlockClover.id("pipeline/yard_face_markers"))
      .withVertexShader(SHADER)
      .withFragmentShader(SHADER)
      .withCull(false)
      .withBindGroupLayout(
         BindGroupLayout.builder().withUniform("YardMarker", UniformType.UNIFORM_BUFFER).withSampler("YardAtlas").withSampler("SceneDepth").build()
      )
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .build();
   private static final Set<DrillProp> PROPS = new LinkedHashSet<>();
   private static final List<YardTargetGuide.Sprite> SPRITES = new ArrayList<>();
   private static final Map<Integer, int[]> DRAWN = new HashMap<>();
   private static final Vector4f CLIP = new Vector4f();
   private static DynamicUniformStorage<YardTargetGuide.Sprite> uniforms;
   private static final boolean QA_PROBE = Boolean.getBoolean("blockclover.clientAudit");

   private YardTargetGuide() {
   }

   public static YardTargetGuide.State state(String kind, int spot) {
      Integer complete = QuestClientModel.view().yardFaces().get(kind);
      if (complete != null && spot >= 0 && spot < 32) {
         return (complete & 1 << spot) == 0 ? YardTargetGuide.State.REMAINING : YardTargetGuide.State.COMPLETE;
      } else {
         return YardTargetGuide.State.HIDDEN;
      }
   }

   public static Map<Integer, int[]> drawnRects() {
      return Map.copyOf(DRAWN);
   }

   public static void add(DrillProp prop) {
      if (prop.kind() == DrillProp.Kind.TARGET || prop.kind() == DrillProp.Kind.SWING || prop.kind() == DrillProp.Kind.DUMMY) {
         PROPS.add(prop);
      }
   }

   public static void remove(DrillProp prop) {
      PROPS.remove(prop);
   }

   public static void clear() {
      PROPS.clear();
      SPRITES.clear();
      DRAWN.clear();
      if (uniforms != null) {
         uniforms.close();
      }

      uniforms = null;
   }

   public static void registerPipeline(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   public static void draw(Vec3 eye, ClientLevel level, float partialTick) {
      Minecraft mc = Minecraft.getInstance();
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      if (target.getDepthTextureView() != null && target.getColorTextureView() != null) {
         CloverTexelFrame frame = QuestHud.frame();
         float texelX = 2.0F * frame.t() / frame.width();
         float texelY = -2.0F * frame.t() / frame.height();
         double time = (float)level.getGameTime() + partialTick;
         SPRITES.clear();
         DRAWN.clear();
         Entity aimed = mc.player == null ? null : CloverShoulderAim.meleeIndicatorTarget(mc.player);

         for (DrillProp prop : PROPS) {
            YardTargetGuide.State mark = state(prop.kind().id, prop.spot());
            if (mark != YardTargetGuide.State.HIDDEN && prop.level() == level && prop.shouldRender(eye.x, eye.y, eye.z)) {
               Vec3 tip = prop.markAnchor(time);
               if (QuestHud.worldToClip(tip.x, tip.y, tip.z, CLIP) && !(CLIP.w <= 0.05F) && !(Math.abs(CLIP.x) > CLIP.w) && !(Math.abs(CLIP.y) > CLIP.w)) {
                  int x = Math.round((1.0F + CLIP.x / CLIP.w) * 0.5F * frame.width() - 7 * frame.t());
                  int y = Math.round((1.0F - CLIP.y / CLIP.w) * 0.5F * frame.height() - 12 * frame.t());
                  if (prop == aimed) {
                     y -= (Math.ceilDiv(EnemyBars.aimMarkHeight(prop, eye, target.height), frame.t()) + 2) * frame.t();
                  }

                  if (QA_PROBE) {
                     DRAWN.put(prop.getId(), new int[]{x, y, 16 * frame.t(), 16 * frame.t()});
                  }

                  Vec3 front = tip.add(eye.subtract(tip).normalize().scale(0.12));
                  QuestHud.worldToClip(front.x, front.y, front.z, CLIP);
                  SPRITES.add(
                     new YardTargetGuide.Sprite(
                        -1.0F + x * texelX / frame.t(),
                        1.0F + y * texelY / frame.t(),
                        16.0F * texelX,
                        16.0F * texelY,
                        CLIP.z / CLIP.w,
                        mark == YardTargetGuide.State.COMPLETE ? 16 : 0
                     )
                  );
               }
            }
         }

         if (!SPRITES.isEmpty()) {
            if (uniforms == null) {
               uniforms = new DynamicUniformStorage("Hage yard face markers", 32, 16);
            }

            GpuBufferSlice[] slices = uniforms.writeUniforms(SPRITES.toArray(YardTargetGuide.Sprite[]::new));
            GpuTextureView atlas = mc.getTextureManager().getTexture(MARKS).getTextureView();
            GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

            try {
               RenderPass pass = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(() -> "Hage yard face markers", target.getColorTextureView(), Optional.empty());

               try {
                  pass.setPipeline(PIPELINE);
                  pass.bindTexture("YardAtlas", atlas, nearest);
                  pass.bindTexture("SceneDepth", target.getDepthTextureView(), nearest);

                  for (GpuBufferSlice slice : slices) {
                     pass.setUniform("YardMarker", slice);
                     pass.draw(6, 1, 0, 0);
                  }
               } catch (Throwable var24) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var23) {
                        var24.addSuppressed(var23);
                     }
                  }

                  throw var24;
               }

               if (pass != null) {
                  pass.close();
               }
            } finally {
               uniforms.endFrame();
            }
         }
      }
   }

   private record Sprite(float left, float top, float width, float height, float depth, int atlasX) implements DynamicUniform {
      public void write(ByteBuffer out) {
         Std140Builder.intoBuffer(out).putVec4(this.left, this.top, this.width, this.height).putVec4(this.depth, this.atlasX, 0.0F, 0.0F);
      }
   }

   public static enum State {
      HIDDEN,
      REMAINING,
      COMPLETE;
   }
}
