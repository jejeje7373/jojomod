package net.arna.jcraft.client.rendering.skybox;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import org.joml.Matrix4f;

public interface JSkyBox {
   float getAlpha();

   void render(PoseStack var1, Matrix4f var2, float var3, Camera var4, boolean var5);
}
