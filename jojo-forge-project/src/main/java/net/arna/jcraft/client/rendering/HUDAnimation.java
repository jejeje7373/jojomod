package net.arna.jcraft.client.rendering;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.phys.Vec2;

public class HUDAnimation {
   private static final Pattern FILE_NAME_PATTERN = Pattern.compile("frame(\\d*)");
   private final ResourceLocation atlas;
   private final List<HUDAnimation.Frame> frames;
   private final AtomicReference<Object> frameCount = new AtomicReference<>();

   public static HUDAnimation create(ResourceLocation atlas, ResourceLocation atlasData) {
      Optional<Resource> dataRes = Minecraft.getInstance().getResourceManager().getResource(atlasData);
      if (dataRes.isEmpty()) {
         throw new IllegalArgumentException("Atlas data not found.");
      } else {
         JsonObject data;
         try (BufferedReader reader = dataRes.get().openAsReader()) {
            data = (JsonObject)new Gson().fromJson(reader, JsonObject.class);
         } catch (IOException var11) {
            throw new IllegalArgumentException("Could not read atlas data.");
         }

         JsonArray framesData = data.getAsJsonArray("frames");
         JsonObject sizeData = data.getAsJsonObject("meta").getAsJsonObject("size");
         int atlasWidth = sizeData.get("w").getAsInt();
         int atlasHeight = sizeData.get("h").getAsInt();
         List<HUDAnimation.Frame> frames = StreamSupport.<JsonElement>stream(framesData.spliterator(), false)
            .peek(HUDAnimation::validateFrame)
            .map(frame -> HUDAnimation.Frame.parse(frame.getAsJsonObject(), atlas, atlasWidth, atlasHeight))
            .sorted(Comparator.comparingInt(HUDAnimation.Frame::getIndex))
            .toList();
         return new HUDAnimation(atlas, frames);
      }
   }

   private static void validateFrame(JsonElement frame) {
      if (!frame.isJsonObject()) {
         throw new IllegalArgumentException("Frame in atlas data is not an object");
      } else {
         JsonObject frameObj = frame.getAsJsonObject();
         if (!FILE_NAME_PATTERN.asMatchPredicate().test(frameObj.get("filename").getAsString())) {
            throw new IllegalArgumentException("Frame in atlas data has invalid filename (must be of format 'frame<i>' where <i> is a 1-based index.");
         } else if (frameObj.get("rotated").getAsBoolean()) {
            throw new IllegalArgumentException("Frames may not be rotated");
         } else if (frameObj.get("trimmed").getAsBoolean()) {
            throw new IllegalArgumentException("Frames may not be trimmed");
         }
      }
   }

   public void preload(TextureManager textureManager, Executor executor) {
      textureManager.preload(this.getAtlas(), executor);
   }

   public HUDAnimation.Frame getFrame(int i) {
      return this.frames.get(i);
   }

   public FrameCounter createFrameCounter(float framerate, boolean shouldLoop) {
      return new FrameCounter(framerate, this.getFrameCount(), shouldLoop);
   }

   public ResourceLocation getAtlas() {
      return this.atlas;
   }

   public List<HUDAnimation.Frame> getFrames() {
      return this.frames;
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof HUDAnimation other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.getFrameCount() != other.getFrameCount()) {
         return false;
      } else {
         Object this$atlas = this.getAtlas();
         Object other$atlas = other.getAtlas();
         if (this$atlas == null ? other$atlas == null : this$atlas.equals(other$atlas)) {
            Object this$frames = this.getFrames();
            Object other$frames = other.getFrames();
            return this$frames == null ? other$frames == null : this$frames.equals(other$frames);
         } else {
            return false;
         }
      }
   }

   protected boolean canEqual(Object other) {
      return other instanceof HUDAnimation;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + this.getFrameCount();
      Object $atlas = this.getAtlas();
      result = result * 59 + ($atlas == null ? 43 : $atlas.hashCode());
      Object $frames = this.getFrames();
      return result * 59 + ($frames == null ? 43 : $frames.hashCode());
   }

   @Override
   public String toString() {
      return "HUDAnimation(atlas=" + this.getAtlas() + ", frames=" + this.getFrames() + ", frameCount=" + this.getFrameCount() + ")";
   }

   private HUDAnimation(ResourceLocation atlas, List<HUDAnimation.Frame> frames) {
      this.atlas = atlas;
      this.frames = frames;
   }

   public int getFrameCount() {
      Object $value = this.frameCount.get();
      if ($value == null) {
         synchronized (this.frameCount) {
            $value = this.frameCount.get();
            if ($value == null) {
               int actualValue = this.frames.size();
               $value = actualValue;
               this.frameCount.set($value);
            }
         }
      }

      return (Integer)$value;
   }

   public static class Frame {
      private final ResourceLocation atlas;
      private final int index;
      private final int width;
      private final int height;
      private final int xOffset;
      private final int yOffset;
      private final Vec2 uvMin;
      private final Vec2 uvMax;

      private static HUDAnimation.Frame parse(JsonObject frame, ResourceLocation atlas, int atlasWidth, int atlasHeight) {
         JsonObject frameData = frame.getAsJsonObject("frame");
         int index = Integer.parseInt(frame.get("filename").getAsString().substring(5));
         int width = frameData.get("w").getAsInt();
         int height = frameData.get("h").getAsInt();
         int xOffset = frameData.get("x").getAsInt();
         int yOffset = frameData.get("y").getAsInt();
         float uMin = (float)xOffset / (float)atlasWidth;
         float vMin = (float)yOffset / (float)atlasHeight;
         float uMax = (float)(xOffset + width) / (float)atlasWidth;
         float vMax = (float)(yOffset + height) / (float)atlasHeight;
         return new HUDAnimation.Frame(atlas, index, width, height, xOffset, yOffset, new Vec2(uMin, vMin), new Vec2(uMax, vMax));
      }

      public void render() {
         Window window = Minecraft.getInstance().getWindow();
         RenderSystem.disableDepthTest();
         RenderSystem.depthMask(false);
         RenderSystem.defaultBlendFunc();
         RenderSystem.setShader(GameRenderer::getPositionTexShader);
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         RenderSystem.setShaderTexture(0, this.getAtlas());
         Tesselator tessellator = Tesselator.getInstance();
         BufferBuilder bufferBuilder = tessellator.getBuilder();
         bufferBuilder.begin(Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
         bufferBuilder.vertex(0.0, (double)window.getGuiScaledHeight(), -90.0).uv(this.getUvMin().x, this.getUvMax().y).endVertex();
         bufferBuilder.vertex((double)window.getGuiScaledWidth(), (double)window.getGuiScaledHeight(), -90.0)
            .uv(this.getUvMax().x, this.getUvMax().y)
            .endVertex();
         bufferBuilder.vertex((double)window.getGuiScaledWidth(), 0.0, -90.0).uv(this.getUvMax().x, this.getUvMin().y).endVertex();
         bufferBuilder.vertex(0.0, 0.0, -90.0).uv(this.getUvMin().x, this.getUvMin().y).endVertex();
         tessellator.end();
         RenderSystem.depthMask(true);
         RenderSystem.enableDepthTest();
      }

      public ResourceLocation getAtlas() {
         return this.atlas;
      }

      public int getIndex() {
         return this.index;
      }

      public int getWidth() {
         return this.width;
      }

      public int getHeight() {
         return this.height;
      }

      public int getXOffset() {
         return this.xOffset;
      }

      public int getYOffset() {
         return this.yOffset;
      }

      public Vec2 getUvMin() {
         return this.uvMin;
      }

      public Vec2 getUvMax() {
         return this.uvMax;
      }

      @Override
      public boolean equals(Object o) {
         if (o == this) {
            return true;
         } else if (!(o instanceof HUDAnimation.Frame other)) {
            return false;
         } else if (!other.canEqual(this)) {
            return false;
         } else if (this.getIndex() != other.getIndex()) {
            return false;
         } else if (this.getWidth() != other.getWidth()) {
            return false;
         } else if (this.getHeight() != other.getHeight()) {
            return false;
         } else if (this.getXOffset() != other.getXOffset()) {
            return false;
         } else if (this.getYOffset() != other.getYOffset()) {
            return false;
         } else {
            Object this$atlas = this.getAtlas();
            Object other$atlas = other.getAtlas();
            if (this$atlas == null ? other$atlas == null : this$atlas.equals(other$atlas)) {
               Object this$uvMin = this.getUvMin();
               Object other$uvMin = other.getUvMin();
               if (this$uvMin == null ? other$uvMin == null : this$uvMin.equals(other$uvMin)) {
                  Object this$uvMax = this.getUvMax();
                  Object other$uvMax = other.getUvMax();
                  return this$uvMax == null ? other$uvMax == null : this$uvMax.equals(other$uvMax);
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      }

      protected boolean canEqual(Object other) {
         return other instanceof HUDAnimation.Frame;
      }

      @Override
      public int hashCode() {
         int PRIME = 59;
         int result = 1;
         result = result * 59 + this.getIndex();
         result = result * 59 + this.getWidth();
         result = result * 59 + this.getHeight();
         result = result * 59 + this.getXOffset();
         result = result * 59 + this.getYOffset();
         Object $atlas = this.getAtlas();
         result = result * 59 + ($atlas == null ? 43 : $atlas.hashCode());
         Object $uvMin = this.getUvMin();
         result = result * 59 + ($uvMin == null ? 43 : $uvMin.hashCode());
         Object $uvMax = this.getUvMax();
         return result * 59 + ($uvMax == null ? 43 : $uvMax.hashCode());
      }

      @Override
      public String toString() {
         return "HUDAnimation.Frame(atlas="
            + this.getAtlas()
            + ", index="
            + this.getIndex()
            + ", width="
            + this.getWidth()
            + ", height="
            + this.getHeight()
            + ", xOffset="
            + this.getXOffset()
            + ", yOffset="
            + this.getYOffset()
            + ", uvMin="
            + this.getUvMin()
            + ", uvMax="
            + this.getUvMax()
            + ")";
      }

      private Frame(ResourceLocation atlas, int index, int width, int height, int xOffset, int yOffset, Vec2 uvMin, Vec2 uvMax) {
         this.atlas = atlas;
         this.index = index;
         this.width = width;
         this.height = height;
         this.xOffset = xOffset;
         this.yOffset = yOffset;
         this.uvMin = uvMin;
         this.uvMax = uvMax;
      }
   }
}
