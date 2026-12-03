package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

public class NotifyHamonStompAction extends MoveAction<NotifyHamonStompAction, IAttacker<?, ?>> {
   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      if (user != null && targets != null && !targets.isEmpty()) {
         JSpec<?, ?> userSpec = JUtils.getSpec(user);
         if (userSpec != null && userSpec.getType() == JSpecTypeRegistry.HAMON.get()) {
            CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(user);

            for (LivingEntity target : targets) {
               if (target instanceof Enemy) {
                  hamon.setLastStomped(target.getUUID());
               }
            }
         }
      }
   }

   @NonNull
   @Override
   public MoveActionType<NotifyHamonStompAction> getType() {
      return NotifyHamonStompAction.Type.INSTANCE;
   }

   private NotifyHamonStompAction() {
   }

   public static NotifyHamonStompAction run() {
      return new NotifyHamonStompAction();
   }

   public static class Type extends MoveActionType<NotifyHamonStompAction> {
      public static final NotifyHamonStompAction.Type INSTANCE = new NotifyHamonStompAction.Type();

      @Override
      public Codec<NotifyHamonStompAction> getCodec() {
         return RecordCodecBuilder.create(instance -> instance.group(this.runMoment()).apply(instance, this.apply(NotifyHamonStompAction::run)));
      }
   }
}
