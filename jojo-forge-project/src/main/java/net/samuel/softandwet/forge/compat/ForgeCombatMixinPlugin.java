package net.samuel.softandwet.forge.compat;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class ForgeCombatMixinPlugin implements IMixinConfigPlugin {
   private static final String HOOKS = "net/samuel/softandwet/util/BubbleCombatHooks";
   private static final String ATTACKS = "net/arna/jcraft/api/Attacks";

   public void postApply(String targetClassName, ClassNode target, String mixinClassName, IMixinInfo mixinInfo) {
      if (mixinClassName.equals("net.samuel.softandwet.forge.mixin.LegacyCombatMixin")) {
         protect(method(target, "baseDamageLogic"), 0, 8, 5);
         protect(method(target, "applyAbsorptionAndStats"), 2, 1, 0);
         MethodNode damage = method(target, "damage");
         int scaling = 0;
         int armor = 0;
         int cap = 0;
         Type source = Type.getArgumentTypes(damage.desc)[2];

         for (AbstractInsnNode instruction : damage.instructions.toArray()) {
            if (instruction instanceof MethodInsnNode) {
               MethodInsnNode call = (MethodInsnNode)instruction;
               if (call.owner.equals("net/arna/jcraft/common/util/IJCraftComboTracker")
                  && call.name.equals("jcraft$getDamageScaling")
                  && call.desc.equals("()F")) {
                  damage.instructions.insertBefore(call, new VarInsnNode(25, argument(damage, 2)));
                  damage.instructions
                     .set(
                        call,
                        new MethodInsnNode(
                           184,
                           "net/samuel/softandwet/util/BubbleCombatHooks",
                           "damageScaling",
                           "(Lnet/arna/jcraft/common/util/IJCraftComboTracker;" + source.getDescriptor() + ")F",
                           false
                        )
                     );
                  scaling++;
               } else if (call.owner.equals("net/arna/jcraft/common/util/JUtils") && call.name.equals("getDamageThroughArmor") && call.desc.equals("(FFF)F")) {
                  damage.instructions.insertBefore(call, new VarInsnNode(25, argument(damage, 2)));
                  damage.instructions
                     .set(
                        call,
                        new MethodInsnNode(184, "net/samuel/softandwet/util/BubbleCombatHooks", "armorDamage", "(FFF" + source.getDescriptor() + ")F", false)
                     );
                  armor++;
               } else if (call.owner.equals("net/arna/jcraft/api/Attacks") && call.name.equals("applyAbsorptionAndStats")) {
                  damage.instructions.set(call, new MethodInsnNode(184, "net/samuel/softandwet/util/BubbleCombatHooks", "applyCappedDamage", call.desc, false));
                  cap++;
               }
            }
         }

         if (scaling == 1 && armor == 1 && cap == 1) {
            damage.maxStack++;
         } else {
            throw new IllegalStateException("Unsupported JCraft combat implementation: scaling=" + scaling + ", armor=" + armor + ", cap=" + cap);
         }
      }
   }

   private static void protect(MethodNode method, int targetArg, int sourceArg, int damageArg) {
      Type[] types = Type.getArgumentTypes(method.desc);
      String descriptor = "(" + types[targetArg].getDescriptor() + types[sourceArg].getDescriptor() + "F)Z";
      LabelNode proceed = new LabelNode();
      InsnList head = new InsnList();
      head.add(new VarInsnNode(25, argument(method, targetArg)));
      head.add(new VarInsnNode(25, argument(method, sourceArg)));
      head.add(new VarInsnNode(23, argument(method, damageArg)));
      head.add(new MethodInsnNode(184, "net/samuel/softandwet/util/BubbleCombatHooks", "protectCollect", descriptor, false));
      head.add(new JumpInsnNode(153, proceed));
      head.add(new InsnNode(177));
      head.add(proceed);
      method.instructions.insert(head);
      method.maxStack = Math.max(method.maxStack, 3);
   }

   private static MethodNode method(ClassNode target, String name) {
      List<MethodNode> methods = target.methods.stream().filter(method -> method.name.equals(name)).toList();
      if (methods.size() == 1 && (methods.get(0).access & 8) != 0) {
         return methods.get(0);
      } else {
         throw new IllegalStateException("Expected one static JCraft method: " + name);
      }
   }

   private static int argument(MethodNode method, int index) {
      int slot = 0;
      Type[] types = Type.getArgumentTypes(method.desc);

      for (int i = 0; i < index; i++) {
         slot += types[i].getSize();
      }

      return slot;
   }

   public void onLoad(String mixinPackage) {
   }

   public String getRefMapperConfig() {
      return null;
   }

   public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
      return true;
   }

   public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
   }

   public List<String> getMixins() {
      return null;
   }

   public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }
}
