package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.tickable.MagneticFields;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public class InvisibilityMove extends AbstractMove<InvisibilityMove, MetallicaEntity> {
   private WeakReference<MagneticFields.MagneticField> magneticField;

   public InvisibilityMove(int cooldown, int windup, int duration) {
      super(cooldown, windup, duration, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<InvisibilityMove> getMoveType() {
      return InvisibilityMove.Type.INSTANCE;
   }

   private void setInvisible(MetallicaEntity metallica, boolean invis) {
      metallica.getEntityData().set(MetallicaEntity.INVISIBLE, invis);
      if (invis) {
         LivingEntity user = metallica.getUserOrThrow();
         user.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 39, 0, true, false));
         this.magneticField = new WeakReference<>(MagneticFields.createField((ServerLevel)metallica.level(), null, metallica.position(), 3.0F, 5.0F));
      } else {
         MagneticFields.MagneticField field = this.magneticField == null ? null : this.magneticField.get();
         if (field == null) {
            JCraft.LOGGER.warn("Metallica InvisibilityMove#MAGNETIC_FIELD was null when decloaking!");
         } else {
            field.time = 0;
         }
      }
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      boolean newInvis = !(Boolean)attacker.getEntityData().get(MetallicaEntity.INVISIBLE);
      this.setInvisible(attacker, newInvis);
      return Set.of();
   }

   public void tick(MetallicaEntity attacker) {
      super.tick(attacker);
      boolean invisible = (Boolean)attacker.getEntityData().get(MetallicaEntity.INVISIBLE);
      if (invisible && attacker.tickCount % 2 == 0) {
         boolean canStayInvis = attacker.drainIron(0.75F);
         if (!canStayInvis) {
            this.setInvisible(attacker, false);
         } else {
            LivingEntity user = attacker.getUserOrThrow();
            MagneticFields.MagneticField field = this.magneticField == null ? null : this.magneticField.get();
            if (field != null) {
               field.pos = attacker.position().add(GravityChangerAPI.getEyeOffset(user));
            }

            user.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 21, 0, true, false));
         }
      }
   }

   @NonNull
   protected InvisibilityMove getThis() {
      return this;
   }

   @NonNull
   public InvisibilityMove copy() {
      return this.copyExtras(new InvisibilityMove(this.getCooldown(), this.getWindup(), this.getDuration()));
   }

   public static class Type extends AbstractMove.Type<InvisibilityMove> {
      public static final InvisibilityMove.Type INSTANCE = new InvisibilityMove.Type();

      @NonNull
      @Override
      protected App<Mu<InvisibilityMove>, InvisibilityMove> buildCodec(Instance<InvisibilityMove> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration()).apply(instance, this.applyExtras(InvisibilityMove::new));
      }
   }
}
