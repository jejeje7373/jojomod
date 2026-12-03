package net.arna.jcraft.common.attack.conditions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.MoveConditionType;

public class RemoteCondition extends MoveCondition<RemoteCondition, IAttacker<?, ?>> {
   private final boolean requireRemote;

   public RemoteCondition(boolean requireRemote) {
      this.requireRemote = requireRemote;
   }

   @Override
   public boolean test(IAttacker<?, ?> attacker) {
      return attacker.isRemote() == this.requireRemote;
   }

   @NonNull
   @Override
   public MoveConditionType<RemoteCondition> getType() {
      return RemoteCondition.Type.INSTANCE;
   }

   public boolean isRequireRemote() {
      return this.requireRemote;
   }

   public static class Type implements MoveConditionType<RemoteCondition> {
      public static final RemoteCondition.Type INSTANCE = new RemoteCondition.Type();

      @Override
      public Codec<RemoteCondition> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(Codec.BOOL.fieldOf("requireRemote").forGetter(RemoteCondition::isRequireRemote)).apply(instance, RemoteCondition::new)
         );
      }
   }
}
