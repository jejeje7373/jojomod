package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.Collections;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.api.RotationParameters;
import net.arna.jcraft.common.gravity.util.Gravity;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

public class GravityCommand {
   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      LiteralArgumentBuilder<CommandSourceStack> literalSet = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("add")
         .requires(JPerms.GRAVITY_ADD.require());

      for (Direction direction : Direction.values()) {
         literalSet.then(
            Commands.literal(direction.getName())
               .then(
                  Commands.argument("priority", IntegerArgumentType.integer())
                     .then(
                        ((RequiredArgumentBuilder)Commands.argument("duration", IntegerArgumentType.integer())
                              .executes(
                                 context -> executeSet(
                                       (CommandSourceStack)context.getSource(),
                                       direction,
                                       IntegerArgumentType.getInteger(context, "priority"),
                                       IntegerArgumentType.getInteger(context, "duration"),
                                       Collections.singleton(((CommandSourceStack)context.getSource()).getPlayer())
                                    )
                              ))
                           .then(
                              Commands.argument("entities", EntityArgument.entities())
                                 .executes(
                                    context -> executeSet(
                                          (CommandSourceStack)context.getSource(),
                                          direction,
                                          IntegerArgumentType.getInteger(context, "priority"),
                                          IntegerArgumentType.getInteger(context, "duration"),
                                          EntityArgument.getEntities(context, "entities")
                                       )
                                 )
                           )
                     )
               )
         );
      }

      LiteralArgumentBuilder<CommandSourceStack> literalSetDefault = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("set")
         .requires(JPerms.GRAVITY_SET.require());

      for (Direction direction : Direction.values()) {
         literalSetDefault.then(
            ((LiteralArgumentBuilder)Commands.literal(direction.getName())
                  .executes(
                     context -> executeSetDefault(
                           (CommandSourceStack)context.getSource(), direction, Collections.singleton(((CommandSourceStack)context.getSource()).getPlayer())
                        )
                  ))
               .then(
                  Commands.argument("entities", EntityArgument.entities())
                     .executes(context -> executeSetDefault((CommandSourceStack)context.getSource(), direction, EntityArgument.getEntities(context, "entities")))
               )
         );
      }

      LiteralArgumentBuilder<CommandSourceStack> literalRotate = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("rotate")
         .requires(JPerms.GRAVITY_ROTATE.require());

      for (GravityCommand.FacingDirection facingDirection : GravityCommand.FacingDirection.values()) {
         literalRotate.then(
            ((LiteralArgumentBuilder)Commands.literal(facingDirection.getName())
                  .executes(
                     context -> executeRotate(
                           (CommandSourceStack)context.getSource(),
                           facingDirection,
                           Collections.singleton(((CommandSourceStack)context.getSource()).getPlayer())
                        )
                  ))
               .then(
                  Commands.argument("entities", EntityArgument.entities())
                     .executes(context -> executeRotate((CommandSourceStack)context.getSource(), facingDirection, EntityArgument.getEntities(context, "entities")))
               )
         );
      }

      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                 "jgravity"
                              )
                              .requires(
                                 JPerms.any(
                                    JPerms.GRAVITY_GET,
                                    JPerms.GRAVITY_CLEAR,
                                    JPerms.GRAVITY_ADD,
                                    JPerms.GRAVITY_SET,
                                    JPerms.GRAVITY_ROTATE,
                                    JPerms.GRAVITY_RANDOMISE
                                 )
                              ))
                           .then(
                              ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("get").requires(JPerms.GRAVITY_GET.require()))
                                    .executes(
                                       context -> executeGet((CommandSourceStack)context.getSource(), ((CommandSourceStack)context.getSource()).getPlayer())
                                    ))
                                 .then(
                                    Commands.argument("entities", EntityArgument.entity())
                                       .executes(context -> executeGet((CommandSourceStack)context.getSource(), EntityArgument.getEntity(context, "entities")))
                                 )
                           ))
                        .then(
                           ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("cleargravity").requires(JPerms.GRAVITY_CLEAR.require()))
                                 .executes(
                                    context -> executeClearGravity(
                                          (CommandSourceStack)context.getSource(), Collections.singleton(((CommandSourceStack)context.getSource()).getPlayer())
                                       )
                                 ))
                              .then(
                                 Commands.argument("entities", EntityArgument.entity())
                                    .executes(
                                       context -> executeClearGravity((CommandSourceStack)context.getSource(), EntityArgument.getEntities(context, "entities"))
                                    )
                              )
                        ))
                     .then(literalSet))
                  .then(literalSetDefault))
               .then(literalRotate))
            .then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("randomise").requires(JPerms.GRAVITY_RANDOMISE.require()))
                     .executes(
                        context -> executeRandomise(
                              (CommandSourceStack)context.getSource(), Collections.singleton(((CommandSourceStack)context.getSource()).getPlayer())
                           )
                     ))
                  .then(
                     Commands.argument("entities", EntityArgument.entities())
                        .executes(context -> executeRandomise((CommandSourceStack)context.getSource(), EntityArgument.getEntities(context, "entities")))
                  )
            )
      );
   }

   private static void getSendFeedback(CommandSourceStack source, Entity entity, Direction gravityDirection) {
      Component text = Component.translatable("direction." + gravityDirection.getName());
      if (source.getEntity() != null && source.getEntity() == entity) {
         source.sendSuccess(() -> Component.translatable("commands.gravity.get.self", new Object[]{text}), true);
      } else {
         source.sendSuccess(() -> Component.translatable("commands.gravity.get.other", new Object[]{entity.getDisplayName(), text}), true);
      }
   }

   private static int executeGet(CommandSourceStack source, Entity entity) throws CommandSyntaxException {
      JPerms.checkTargets(source, Collections.singleton(entity), JPerms.GRAVITY_GET_OTHERS);
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      getSendFeedback(source, entity, gravityDirection);
      return gravityDirection.get3DDataValue();
   }

   private static int executeSet(CommandSourceStack source, Direction gravityDirection, int priority, int duration, Collection<? extends Entity> entities) throws CommandSyntaxException {
      JPerms.checkTargets(source, entities, JPerms.GRAVITY_ADD_OTHERS);
      int i = 0;

      for (Entity entity : entities) {
         GravityChangerAPI.addGravity(entity, new Gravity(gravityDirection, priority, duration, "command"));
         i++;
      }

      return i;
   }

   private static int executeSetDefault(CommandSourceStack source, Direction gravityDirection, Collection<? extends Entity> entities) throws CommandSyntaxException {
      JPerms.checkTargets(source, entities, JPerms.GRAVITY_SET_OTHERS);
      int i = 0;

      for (Entity entity : entities) {
         if (GravityChangerAPI.getDefaultGravityDirection(entity) != gravityDirection) {
            GravityChangerAPI.setDefaultGravityDirection(entity, gravityDirection, new RotationParameters());
            getSendFeedback(source, entity, gravityDirection);
            i++;
         }
      }

      return i;
   }

   private static int executeRotate(CommandSourceStack source, GravityCommand.FacingDirection relativeDirection, Collection<? extends Entity> entities) throws CommandSyntaxException {
      JPerms.checkTargets(source, entities, JPerms.GRAVITY_ROTATE_OTHERS);
      int i = 0;

      for (Entity entity : entities) {
         Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);

         Direction combinedRelativeDirection = switch (relativeDirection) {
            case DOWN -> Direction.DOWN;
            case UP -> Direction.UP;
            case FORWARD, BACKWARD, LEFT, RIGHT -> Direction.from2DDataValue(
            relativeDirection.getHorizontalOffset() + Direction.fromYRot((double)entity.getYRot()).get2DDataValue()
         );
         };
         Direction newGravityDirection = RotationUtil.dirPlayerToWorld(combinedRelativeDirection, gravityDirection);
         GravityChangerAPI.setDefaultGravityDirection(entity, newGravityDirection, new RotationParameters());
         getSendFeedback(source, entity, newGravityDirection);
         i++;
      }

      return i;
   }

   private static int executeRandomise(CommandSourceStack source, Collection<? extends Entity> entities) throws CommandSyntaxException {
      JPerms.checkTargets(source, entities, JPerms.GRAVITY_RANDOMISE_OTHERS);
      int i = 0;

      for (Entity entity : entities) {
         Direction gravityDirection = Direction.getRandom(source.getLevel().random);
         if (GravityChangerAPI.getGravityDirection(entity) != gravityDirection) {
            GravityChangerAPI.setDefaultGravityDirection(entity, gravityDirection, new RotationParameters());
            getSendFeedback(source, entity, gravityDirection);
            i++;
         }
      }

      return i;
   }

   private static int executeClearGravity(CommandSourceStack source, Collection<? extends Entity> entities) throws CommandSyntaxException {
      JPerms.checkTargets(source, entities, JPerms.GRAVITY_CLEAR_OTHERS);
      int i = 0;

      for (Entity entity : entities) {
         GravityChangerAPI.clearGravity(entity, new RotationParameters());
         i++;
      }

      return i;
   }

   public static enum FacingDirection {
      DOWN(-1, "down"),
      UP(-1, "up"),
      FORWARD(0, "forward"),
      BACKWARD(2, "backward"),
      LEFT(3, "left"),
      RIGHT(1, "right");

      private final int horizontalOffset;
      private final String name;

      private FacingDirection(final int horizontalOffset, final String name) {
         this.horizontalOffset = horizontalOffset;
         this.name = name;
      }

      public int getHorizontalOffset() {
         return this.horizontalOffset;
      }

      public String getName() {
         return this.name;
      }
   }
}
