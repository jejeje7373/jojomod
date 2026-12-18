package com.blockclover.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class FightAuditMixinPlugin implements IMixinConfigPlugin {
   public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
      return !mixinClassName.equals("com.blockclover.mixin.FightWireAuditMixin")
         || Boolean.getBoolean("blockclover.fightWireAudit")
         || Boolean.parseBoolean(System.getenv("CLOVER_QA_PERSONAL_FIGHTS"));
   }

   public void onLoad(String mixinPackage) {
   }

   public String getRefMapperConfig() {
      return null;
   }

   public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
   }

   public List<String> getMixins() {
      return null;
   }

   public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
   }

   public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
   }
}
