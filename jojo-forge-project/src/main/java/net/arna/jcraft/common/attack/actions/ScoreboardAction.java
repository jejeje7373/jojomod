package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.common.util.JCodecUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Score;

public class ScoreboardAction extends MoveAction<ScoreboardAction, IAttacker<?, ?>> {
   private final String objective;
   private final ScoreboardAction.ScoreboardActionType actionType;
   private final int value;

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      MinecraftServer server = attacker.getEntityWorld().getServer();
      if (server != null) {
         ServerScoreboard scoreboard = server.getScoreboard();
         Objective objective = scoreboard.getOrCreateObjective(this.objective);
         Score score = scoreboard.getOrCreatePlayerScore(user.getScoreboardName(), objective);
         switch (this.actionType) {
            case ADD:
               score.setScore(score.getScore() + this.value);
               break;
            case MULTIPLY:
               score.setScore(score.getScore() * this.value);
               break;
            case SET:
               score.setScore(this.value);
         }
      }
   }

   @NonNull
   @Override
   public MoveActionType<ScoreboardAction> getType() {
      return ScoreboardAction.Type.INSTANCE;
   }

   public String getObjective() {
      return this.objective;
   }

   public ScoreboardAction.ScoreboardActionType getActionType() {
      return this.actionType;
   }

   public int getValue() {
      return this.value;
   }

   private ScoreboardAction(String objective, ScoreboardAction.ScoreboardActionType actionType, int value) {
      this.objective = objective;
      this.actionType = actionType;
      this.value = value;
   }

   public static ScoreboardAction of(String objective, ScoreboardAction.ScoreboardActionType actionType, int value) {
      return new ScoreboardAction(objective, actionType, value);
   }

   public static enum ScoreboardActionType {
      ADD("add"),
      MULTIPLY("multiply"),
      SET("set");

      private final String name;

      private ScoreboardActionType(String name) {
         this.name = name;
      }

      public String getName() {
         return this.name;
      }
   }

   public static class Type extends MoveActionType<ScoreboardAction> {
      public static final ScoreboardAction.Type INSTANCE = new ScoreboardAction.Type();
      private final Codec<ScoreboardAction> codec = RecordCodecBuilder.create(
         instance -> instance.group(
                  this.runMoment(),
                  Codec.STRING.fieldOf("objective").forGetter(ScoreboardAction::getObjective),
                  JCodecUtils.createEnumCodec(ScoreboardAction.ScoreboardActionType.class).fieldOf("actionType").forGetter(ScoreboardAction::getActionType),
                  Codec.INT.fieldOf("value").forGetter(ScoreboardAction::getValue)
               )
               .apply(instance, this.apply(ScoreboardAction::of))
      );

      @Override
      public Codec<ScoreboardAction> getCodec() {
         return this.codec;
      }
   }
}
