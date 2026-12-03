package net.arna.jcraft.forge.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.rendering.api.PostProcessHandler;
import net.arna.jcraft.client.rendering.post.TimestopShaderPostProcessor;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   value = {Dist.CLIENT},
   modid = "jcraft",
   bus = Bus.MOD
)
public class JShaderRegistry {
   public static ShaderHolder TEST = new ShaderHolder(JCraft.id("space"), DefaultVertexFormat.POSITION_TEX, "DiffuseSampler", "DepthSampler", "OutSize", "ViewPort");
   public static ShaderHolder RREDE = new ShaderHolder(JCraft.id("rrede"), DefaultVertexFormat.NEW_ENTITY);
   public static final TimestopShaderPostProcessor ZA_WARUDO = new TimestopShaderPostProcessor();
   public static ShaderHolder TUSK_ANIME_ENERGY = new ShaderHolder(
      JCraft.id("tusk_anime_energy"), DefaultVertexFormat.POSITION_TEX, "Time", "Mode", "PrimaryColor", "SecondaryColor", "Intensity"
   );

   @SubscribeEvent
   public static void shaderRegistry(RegisterShadersEvent event) throws IOException {
      ResourceProvider resourceManager = event.getResourceProvider();
      registerShader(event, TEST.createInstance(resourceManager));
      registerShader(event, RREDE.createInstance(resourceManager));
      PostProcessHandler.addInstance(ZA_WARUDO);
      registerShader(event, TUSK_ANIME_ENERGY.createInstance(resourceManager));
   }

   public static void registerShader(RegisterShadersEvent event, JShader extendedShaderInstance) {
      event.registerShader(extendedShaderInstance, s -> {
      });
   }
}
