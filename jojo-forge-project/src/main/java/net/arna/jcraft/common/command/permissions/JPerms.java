package net.arna.jcraft.common.command.permissions;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.entity.Entity;

public class JPerms {
   static final Map<String, JPerm> PERMS_MUT = new LinkedHashMap<>();
   public static final Map<String, JPerm> PERMS = Collections.unmodifiableMap(PERMS_MUT);
   public static final JPerm HELP = new JPerm("jcraft.help", JPermDefaults.ALL);
   public static final JPerm CHANGES = new JPerm("jcraft.changes", JPermDefaults.ALL);
   public static final JPerm CHANGES_STAND = new JPerm("jcraft.changes.stand", JPermDefaults.ALL);
   public static final JPerm CHANGES_SPEC = new JPerm("jcraft.changes.spec", JPermDefaults.ALL);
   public static final JPerm CONFIG = new JPerm("jcraft.config", JPermDefaults.ALL);
   public static final JPerm CONFIG_EDIT = new JPerm("jcraft.config.edit", JPermDefaults.OP_OR_SINGLEPLAYER);
   public static final JPerm STAND_ABOUT = new JPerm("jcraft.stand.about", JPermDefaults.ALL);
   public static final JPerm STAND_SET = new JPerm("jcraft.stand.set");
   public static final JPerm STAND_SET_OTHERS = new JPerm("jcraft.stand.set.others");
   public static final JPerm STAND_SET_SKIN = new JPerm("jcraft.stand.set.skin");
   public static final JPerm STAND_SET_RANDOM = new JPerm("jcraft.stand.set.random");
   public static final JPerm STAND_CLEAR = new JPerm("jcraft.stand.clear", JPermDefaults.OP);
   public static final JPerm STAND_CLEAR_OTHERS = new JPerm("jcraft.stand.clear.others", JPermDefaults.OP);
   public static final JPerm STAND_SKIN = new JPerm("jcraft.stand.skin", JPermDefaults.OP);
   public static final JPerm STAND_SKIN_OTHERS = new JPerm("jcraft.stand.skin.others", JPermDefaults.OP);
   public static final JPerm STAND_BLOCK = new JPerm("jcraft.stand.block", JPermDefaults.OP);
   public static final JPerm STAND_BLOCK_OTHERS = new JPerm("jcraft.stand.block.others", JPermDefaults.OP);
   public static final JPerm SPEC_ABOUT = new JPerm("jcraft.spec.about", JPermDefaults.ALL);
   public static final JPerm SPEC_SET = new JPerm("jcraft.spec.set");
   public static final JPerm SPEC_SET_OTHERS = new JPerm("jcraft.spec.set.others");
   public static final JPerm SPEC_CLEAR = new JPerm("jcraft.spec.clear");
   public static final JPerm SPEC_CLEAR_OTHERS = new JPerm("jcraft.spec.clear.others");
   public static final JPerm SPEC_RESET = new JPerm("jcraft.spec.reset");
   public static final JPerm SPEC_RESET_OTHERS = new JPerm("jcraft.spec.reset.others");
   public static final JPerm SPEC_UNLOCK = new JPerm("jcraft.spec.unlock");
   public static final JPerm SPEC_UNLOCK_OTHERS = new JPerm("jcraft.spec.unlock.others");
   public static final JPerm FRAMEDATA_STAND = new JPerm("jcraft.framedata.stand", JPermDefaults.ALL);
   public static final JPerm FRAMEDATA_SPEC = new JPerm("jcraft.framedata.spec", JPermDefaults.ALL);
   public static final JPerm ATTACK_STAND = new JPerm("jcraft.attack.stand", JPermDefaults.OP);
   public static final JPerm ATTACK_SPEC = new JPerm("jcraft.attack.spec", JPermDefaults.OP);
   public static final JPerm ATTACK_OTHERS = new JPerm("jcraft.attack.others", JPermDefaults.OP);
   public static final JPerm COOLDOWN_CANCEL = new JPerm("jcraft.cooldown.cancel");
   public static final JPerm COOLDOWN_CANCEL_OTHERS = new JPerm("jcraft.cooldown.cancel.others");
   public static final JPerm GRAVITY_GET = new JPerm("jcraft.gravity.get");
   public static final JPerm GRAVITY_GET_OTHERS = new JPerm("jcraft.gravity.get.others");
   public static final JPerm GRAVITY_CLEAR = new JPerm("jcraft.gravity.clear");
   public static final JPerm GRAVITY_CLEAR_OTHERS = new JPerm("jcraft.gravity.clear.others");
   public static final JPerm GRAVITY_ADD = new JPerm("jcraft.gravity.add");
   public static final JPerm GRAVITY_ADD_OTHERS = new JPerm("jcraft.gravity.add.others");
   public static final JPerm GRAVITY_SET = new JPerm("jcraft.gravity.set");
   public static final JPerm GRAVITY_SET_OTHERS = new JPerm("jcraft.gravity.set.others");
   public static final JPerm GRAVITY_ROTATE = new JPerm("jcraft.gravity.rotate");
   public static final JPerm GRAVITY_ROTATE_OTHERS = new JPerm("jcraft.gravity.rotate.others");
   public static final JPerm GRAVITY_RANDOMISE = new JPerm("jcraft.gravity.randomise");
   public static final JPerm GRAVITY_RANDOMISE_OTHERS = new JPerm("jcraft.gravity.randomise.others");

   public static Predicate<CommandSourceStack> any(JPerm... perms) {
      return source -> {
         for (JPerm perm : perms) {
            if (perm.sourceHas(source)) {
               return true;
            }
         }

         return false;
      };
   }

   public static void checkTargets(CommandSourceStack source, Collection<? extends Entity> targets, JPerm othersPerm) throws CommandSyntaxException {
      Entity self = source.getEntity();

      for (Entity target : targets) {
         if (target != self) {
            othersPerm.check(source);
            return;
         }
      }
   }
}
