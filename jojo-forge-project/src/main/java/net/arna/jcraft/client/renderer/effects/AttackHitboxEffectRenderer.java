package net.arna.jcraft.client.renderer.effects;

import com.google.common.collect.EvictingQueue;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.longs.LongLongPair;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class AttackHitboxEffectRenderer {
   private static final Object $LOCK = new Object[0];
   private static final Queue<Pair<LongLongPair, AABB>> hitboxes = EvictingQueue.create(8);
   private static final List<Pair<LongLongPair, AABB>> highPriorityBoxes = new ArrayList<>();

   public static void init() {
   }

   public static void addHitboxes(Iterable<AABB> boxes) {
      for (AABB box : boxes) {
         addHitbox(box);
      }
   }

   public static void addHitboxes(AABB[] boxes) {
      for (AABB box : boxes) {
         addHitbox(box);
      }
   }

   public static void addHitbox(AABB box) {
      addHitbox(box, 2500L, false);
   }

   public static void addHitbox(AABB box, long duration, boolean highPriority) {
      synchronized ($LOCK) {
         (highPriority ? highPriorityBoxes : hitboxes).add(Pair.of(LongLongPair.of(Util.getEpochMillis(), duration), box));
      }
   }

   public static void render(PoseStack matrices, Vec3 camPos, LevelRenderer worldRenderer, MultiBufferSource consumerProvider) {
      synchronized ($LOCK) {
         if (Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            RenderSystem.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA);
            matrices.pushPose();
            renderBoxes(consumerProvider, matrices, camPos, hitboxes);
            renderBoxes(consumerProvider, matrices, camPos, highPriorityBoxes);
            matrices.popPose();
         }
      }
   }

   private static void renderBoxes(MultiBufferSource consumerProvider, PoseStack matrices, Vec3 camPos, Collection<Pair<LongLongPair, AABB>> boxes) {
      Iterator<Pair<LongLongPair, AABB>> iterator = boxes.iterator();

      while (iterator.hasNext()) {
         Pair<LongLongPair, AABB> pair = iterator.next();
         renderBox(consumerProvider, (AABB)pair.right(), matrices, camPos);
         if (Util.getEpochMillis() - ((LongLongPair)pair.left()).leftLong() > ((LongLongPair)pair.left()).rightLong()) {
            iterator.remove();
         }
      }
   }

   private static void renderBox(MultiBufferSource consumerProvider, AABB box, PoseStack matrices, Vec3 camPos) {
      Tesselator tess = Tesselator.getInstance();
      BufferBuilder quadsVc = tess.getBuilder();
      quadsVc.begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      RenderSystem.setShader(GameRenderer::getPositionColorShader);
      RenderSystem.enableBlend();
      RenderSystem.enableCull();
      RenderSystem.enableDepthTest();
      RenderSystem.depthMask(false);
      int c = 1425997824;
      float minX = (float)(box.minX - camPos.x);
      float minY = (float)(box.minY - camPos.y);
      float minZ = (float)(box.minZ - camPos.z);
      float maxX = (float)(box.maxX - camPos.x);
      float maxY = (float)(box.maxY - camPos.y);
      float maxZ = (float)(box.maxZ - camPos.z);
      Matrix4f m = matrices.last().pose();
      quadsVc.vertex(m, minX, maxY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, maxY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, maxY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, maxY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, minY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, minY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, minY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, minY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, minY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, maxY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, maxY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, minY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, minY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, maxY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, maxY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, minY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, minY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, minY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, maxX, maxY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, maxY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, minY, minZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, minY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, maxY, maxZ).color(1425997824).endVertex();
      quadsVc.vertex(m, minX, maxY, minZ).color(1425997824).endVertex();
      tess.end();
      RenderSystem.disableBlend();
      RenderSystem.depthMask(true);
      RenderSystem.disableDepthTest();
      VertexConsumer linesVc = Objects.requireNonNull(consumerProvider).getBuffer(RenderType.LINES);
      AABB newBox = new AABB((double)minX, (double)minY, (double)minZ, (double)maxX, (double)maxY, (double)maxZ);
      LevelRenderer.renderLineBox(matrices, linesVc, newBox, 1.0F, 0.0F, 0.0F, 1.0F);
   }

   private AttackHitboxEffectRenderer() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
