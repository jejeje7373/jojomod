package net.arna.jcraft.client;

import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public class JClientMixinPlugin implements IMixinConfigPlugin {
   private static final String MIXIN_CLASS_PREFIX = "net.arna.jcraft.client.mixin.sodium.";
   private static final String MIXIN_CLASS_SODIUM = "net.arna.jcraft.client.mixin.sodium.sodium.SodiumWorldRendererMixin";
   private static final String MIXIN_CLASS_VANILLA = "net.arna.jcraft.client.mixin.sodium.vanilla.WorldRendererVanillaMixin";
   private static final BooleanSupplier HAS_SODIUM = createModCompatibility("sodium");

   public void onLoad(String mixinPackage) {
   }

   public String getRefMapperConfig() {
      return null;
   }

   public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
      if (mixinClassName.equals("net.arna.jcraft.client.mixin.sodium.sodium.SodiumWorldRendererMixin")) {
         return HAS_SODIUM.getAsBoolean();
      } else {
         return mixinClassName.equals("net.arna.jcraft.client.mixin.sodium.vanilla.WorldRendererVanillaMixin") ? !HAS_SODIUM.getAsBoolean() : true;
      }
   }

   public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
   }

   public List<String> getMixins() {
      return null;
   }

   public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }

   public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }

   private static BooleanSupplier createModCompatibility(String id) {
      return () -> LoadingModList.get().getModFileById(id) != null;
   }
}
