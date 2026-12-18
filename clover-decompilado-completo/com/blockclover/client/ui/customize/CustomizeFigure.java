package com.blockclover.client.ui.customize;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.combat.ComboOneMotion;
import com.mojang.blaze3d.platform.Lighting.Entry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.neoforged.bus.api.IEventBus;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

final class CustomizeFigure {
   private static final double PLAYER_SCALE = 0.9375;

   private CustomizeFigure() {
   }

   static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(CustomizeFigure.State.class, CustomizeFigure.Renderer::new));
   }

   static void draw(GuiGraphicsExtractor g, String id, CloverAppearance look, CustomizeView.Framing view, double seconds, int x, int y, int guiScale) {
      int x0 = Math.floorDiv(x, guiScale);
      int y0 = Math.floorDiv(y, guiScale);
      ScreenRectangle box = new ScreenRectangle(x0, y0, Math.ceilDiv(x + view.w(), guiScale) - x0, Math.ceilDiv(y + view.h(), guiScale) - y0);
      ScreenRectangle scissor = g.peekScissorStack();
      g.submitPictureInPictureRenderState(
         new CustomizeFigure.State(
            id, look, view, seconds, new Matrix3x2f().scale(1.0F / guiScale).translate(x, y), scissor, scissor == null ? box : scissor.intersection(box)
         )
      );
   }

   private static final class Renderer extends PictureInPictureRenderer<CustomizeFigure.State> {
      private int width;
      private int height;
      @Nullable
      private CloverAppearance drawn;
      @Nullable
      private CustomizeView.Framing framing;

      public Class<CustomizeFigure.State> getRenderStateClass() {
         return CustomizeFigure.State.class;
      }

      public void prepare(CustomizeFigure.State state, GuiRenderState gui, FeatureRenderDispatcher features, int guiScale) {
         this.width = state.x1();
         this.height = state.y1();
         super.prepare(state, gui, features, 1);
      }

      public boolean canBeReusedFor(CustomizeFigure.State state, int textureWidth, int textureHeight) {
         return this.width == 0 || this.width == state.x1() && this.height == state.y1();
      }

      protected boolean textureIsReadyToBlit(CustomizeFigure.State state) {
         return state.seconds < 0.0 && state.look.equals(this.drawn) && state.view.equals(this.framing);
      }

      protected float getTranslateY(int h, int guiScale) {
         return 0.0F;
      }

      protected String getTextureLabel() {
         return "character screen";
      }

      protected void renderToTexture(CustomizeFigure.State state, PoseStack stack, SubmitNodeCollector collector) {
         Minecraft mc = Minecraft.getInstance();
         this.drawn = null;
         if (mc.player != null && CharacterRenderer.request(state.look)) {
            this.drawn = state.look;
            this.framing = state.view;
            mc.gameRenderer.lighting().setupFor(Entry.ENTITY_IN_UI);
            stack.translate(0.0, (state.view.h() / 2.0 / state.view.ppb() + state.view.cy()) * 0.9375, 0.0);
            stack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            mc.getEntityRenderDispatcher().submit(figure(mc, state), new CameraRenderState(), 0.0, 0.0, 0.0, stack, collector);
         }
      }

      private static AvatarRenderState figure(Minecraft mc, CustomizeFigure.State state) {
         AvatarRenderState out = mc.getEntityRenderDispatcher().getPlayerRenderer(mc.player).createRenderState();
         out.entityType = mc.player.getType();
         out.id = -1;
         out.showCape = false;
         out.boundingBoxWidth = 0.6F;
         out.boundingBoxHeight = 1.8F;
         out.eyeHeight = 1.62F;
         out.bodyRot = 180.0F - (float)Math.toDegrees(state.view.yaw());
         double seconds = Math.max(0.0, state.seconds);
         out.ageInTicks = (float)(seconds * 20.0);
         CharacterRenderer.guiPreview(() -> {
            CharacterRenderer.extract(out.id, state.look, out);
            return out;
         });
         String idle = ComboOneMotion.meleeTake("idle");
         CharacterRenderer.poseArticulated(
            out, ComboOneMotion.sampleLocomotion(idle, seconds % ComboOneMotion.locomotionDuration(idle), true).aimHead(0.0F, 0.0F, 1.0F, 1.0F), idle
         );
         return out;
      }
   }

   record State(
      String id,
      CloverAppearance look,
      CustomizeView.Framing view,
      double seconds,
      Matrix3x2fc pose,
      @Nullable ScreenRectangle scissorArea,
      @Nullable ScreenRectangle bounds
   ) implements PictureInPictureRenderState {
      @Override
      public boolean equals(Object other) {
         return other instanceof CustomizeFigure.State state && state.id.equals(this.id);
      }

      @Override
      public int hashCode() {
         return this.id.hashCode();
      }

      public int x0() {
         return 0;
      }

      public int y0() {
         return 0;
      }

      public int x1() {
         return this.view.w();
      }

      public int y1() {
         return this.view.h();
      }

      public float scale() {
         return (float)(this.view.ppb() / 0.9375);
      }
   }
}
