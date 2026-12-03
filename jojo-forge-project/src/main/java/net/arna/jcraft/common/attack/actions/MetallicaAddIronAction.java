package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.minecraft.world.entity.LivingEntity;

public class MetallicaAddIronAction extends MoveAction<MetallicaAddIronAction, MetallicaEntity> {
   private final float iron;

   public void perform(MetallicaEntity attacker, LivingEntity user, Set<LivingEntity> targets) {
      boolean foundIronEntity = false;

      for (LivingEntity target : targets) {
         if (!target.getType().is(JTagRegistry.IRONLESS_ENTITIES)) {
            foundIronEntity = true;
            break;
         }
      }

      if (foundIronEntity) {
         attacker.addIron(this.iron);
      }
   }

   @NonNull
   @Override
   public MoveActionType<MetallicaAddIronAction> getType() {
      return MetallicaAddIronAction.Type.INSTANCE;
   }

   public float getIron() {
      return this.iron;
   }

   private MetallicaAddIronAction(float iron) {
      this.iron = iron;
   }

   public static MetallicaAddIronAction addIron(float iron) {
      return new MetallicaAddIronAction(iron);
   }

   public static class Type extends MoveActionType<MetallicaAddIronAction> {
      public static final MetallicaAddIronAction.Type INSTANCE = new MetallicaAddIronAction.Type();

      @Override
      public Codec<MetallicaAddIronAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(this.runMoment(), Codec.FLOAT.fieldOf("iron").forGetter(MetallicaAddIronAction::getIron))
                  .apply(instance, this.apply(MetallicaAddIronAction::addIron))
         );
      }
   }
}
