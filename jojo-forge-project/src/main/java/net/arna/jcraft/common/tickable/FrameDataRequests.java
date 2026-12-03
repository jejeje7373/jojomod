package net.arna.jcraft.common.tickable;

import java.util.Deque;
import java.util.LinkedList;
import java.util.Queue;
import java.util.Map.Entry;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.HoverEvent.Action;
import net.minecraft.server.level.ServerPlayer;

public class FrameDataRequests {
   private static final TickableHashMap<ServerPlayer, FrameDataRequests.FrameData> frameDataRequests = new TickableHashMap<>();
   private static final Component CLICK_FOR_DEFINITION = Component.translatable("jcraft.framedata.definition");
   private static final Style STARTUP_STYLE = Style.EMPTY
      .withHoverEvent(new HoverEvent(Action.SHOW_TEXT, CLICK_FOR_DEFINITION))
      .withClickEvent(new ClickEvent(net.minecraft.network.chat.ClickEvent.Action.OPEN_URL, "https://glossary.infil.net/?t=Startup"));
   private static final Style ACTIVE_STYLE = Style.EMPTY
      .withHoverEvent(new HoverEvent(Action.SHOW_TEXT, CLICK_FOR_DEFINITION))
      .withClickEvent(new ClickEvent(net.minecraft.network.chat.ClickEvent.Action.OPEN_URL, "https://glossary.infil.net/?t=Active"));
   private static final Style RECOVERY_STYLE = Style.EMPTY
      .withHoverEvent(new HoverEvent(Action.SHOW_TEXT, CLICK_FOR_DEFINITION))
      .withClickEvent(new ClickEvent(net.minecraft.network.chat.ClickEvent.Action.OPEN_URL, "https://glossary.infil.net/?t=Recovery"));

   public static void add(ServerPlayer serverPlayer, FrameDataRequests.FrameDataType type) {
      frameDataRequests.add(serverPlayer, new FrameDataRequests.FrameData(serverPlayer.level().getGameTime(), type));
   }

   public static void tick() {
      frameDataRequests.tick(iter -> {
         Entry<ServerPlayer, FrameDataRequests.FrameData> entry = iter.next();
         ServerPlayer player = entry.getKey();
         FrameDataRequests.FrameData frameData = entry.getValue();
         if (!player.isAlive()) {
            iter.remove();
            player.displayClientMessage(Component.translatable("jcraft.framedata.death"), false);
         } else {
            boolean wasActive = false;
            IAttacker<?, ?> attacker;
            AbstractMove<?, ? super IAttacker<?, ?>> move;
            if (frameData.getType() == FrameDataRequests.FrameDataType.STAND) {
               StandEntity<?, ?> stand = JComponentPlatformUtils.getStandComponent(player).getStand();
               attacker = stand;
               if (stand != null) {
                  move = (AbstractMove<?, ? super IAttacker<?, ?>>)stand.getCurrentMove();
               } else {
                  move = null;
               }
            } else {
               JSpec<?, ?> spec = JComponentPlatformUtils.getSpecData(player).getSpec();
               attacker = spec;
               if (spec != null && spec.moveStun > 0) {
                  move = (AbstractMove<?, ? super IAttacker<?, ?>>)spec.getCurrentMove();
               } else {
                  move = null;
               }
            }

            if (move != null) {
               frameData.lastValidMove = move;
            }

            if (attacker == null) {
               if (frameData.lastValidMove != null) {
                  sendFrameData(player, frameData.lastValidMove, frameData.ticks);
               }

               iter.remove();
            } else {
               if (move != null) {
                  wasActive = move.shouldPerform(attacker, attacker.getMoveStun());
               }

               if (frameData.lastValidMove != null) {
                  frameData.ticks.add(new FrameDataRequests.Tick(wasActive));
               }

               int moveStun = attacker.getMoveStun();
               if (moveStun > 0) {
                  if (move != null && frameData.lastMove != move) {
                     player.displayClientMessage(Component.literal("New move in sequence: " + move.getName().getString()), false);
                  }
               } else if (frameData.lastValidMove != null) {
                  sendFrameData(player, frameData.lastValidMove, frameData.ticks);
                  iter.remove();
               }

               frameData.lastMove = move;
            }
         }
      });
   }

   private static void sendFrameData(@NonNull ServerPlayer recipient, AbstractMove<?, ?> move, @NonNull Queue<FrameDataRequests.Tick> ticks) {
      if (recipient == null) {
         throw new NullPointerException("recipient is marked non-null but is null");
      } else if (ticks == null) {
         throw new NullPointerException("ticks is marked non-null but is null");
      } else {
         StringBuilder builder = new StringBuilder();
         boolean first = true;
         boolean isStartup = true;
         boolean wasActive = false;
         int startup = 0;
         int recovery = 0;

         Deque<Integer> actives;
         for (actives = new LinkedList<>(); !ticks.isEmpty(); first = false) {
            FrameDataRequests.Tick tick = ticks.poll();
            boolean active = tick.active();
            if (wasActive != active) {
               actives.add(1);
            } else if (!actives.isEmpty()) {
               Integer activeCount = actives.pollLast();
               actives.add(activeCount + 1);
            }

            if (active) {
               isStartup = false;
               recovery = 0;
            } else {
               recovery++;
               if (first) {
                  builder.append("§b");
               }
            }

            if (isStartup) {
               startup++;
               recovery = 0;
            }

            wasActive = active;
            builder.append(active ? "§c●§r" : "●");
         }

         actives.pollLast();
         String frameDataString = builder.toString();
         int recoveryFromEnd = frameDataString.length() - recovery;
         String frameDataDots = frameDataString.substring(0, recoveryFromEnd) + "§a" + frameDataString.substring(recoveryFromEnd);
         recipient.displayClientMessage(Component.literal(frameDataDots), false);
         StringBuilder activeFrameString = new StringBuilder();

         for (boolean isAttack = true; !actives.isEmpty(); isAttack = !isAttack) {
            Integer activeCount = actives.poll();
            activeFrameString.append(isAttack ? "§c" + activeCount + "§r" : "§8" + activeCount + "§r");
         }

         String startupName = recovery > 0 ? "Startup" : "Duration";
         MutableComponent frameDataStats = Component.literal(startupName + ": §b" + startup + "§r ticks\n").setStyle(STARTUP_STYLE);
         if (!activeFrameString.isEmpty()) {
            frameDataStats.append(Component.literal("Active: " + activeFrameString + " ticks\n").setStyle(ACTIVE_STYLE));
         }

         if (recovery > 0) {
            frameDataStats.append(Component.literal("Recovery: §a" + recovery + "§r ticks\n").setStyle(RECOVERY_STYLE));
         }

         if (move != null) {
            sendMoveInfo(recipient, move, recovery);
         }

         recipient.displayClientMessage(frameDataStats, false);
      }
   }

   private static void sendMoveInfo(@NonNull ServerPlayer player, @NonNull AbstractMove<?, ?> move, int recovery) {
      if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else if (move == null) {
         throw new NullPointerException("move is marked non-null but is null");
      } else {
         StringBuilder stringBuilder = new StringBuilder();
         stringBuilder.append("======== Last move: §2").append(move.getName().getString()).append("§r ========\n");
         stringBuilder.append("Move distance: §6").append(move.getMoveDistance()).append("§r m\n");
         int armor = move.getArmor();
         if (armor > 0) {
            stringBuilder.append("§rAttack has: §7").append(armor == 2147483647 ? "Hyper Armor§r\n" : armor + " Armor Points§r\n");
         }

         if (move instanceof AbstractSimpleAttack<?, ?> attack) {
            if (attack.getBlockableType() == BlockableType.NON_BLOCKABLE_EFFECTS_ONLY) {
               stringBuilder.append("§rEffects on hit are §5Unblockable§r\n");
            }

            if (!(attack.getHitboxSize() > 0.0F) && attack.getExtraHitBoxes().isEmpty()) {
               stringBuilder.append("No physical hit\n");
            } else {
               stringBuilder.append("Damage: §6")
                  .append(attack.getDamage() / 2.0F)
                  .append("§r hearts\n")
                  .append("Knockback: §6")
                  .append(attack.getKnockback())
                  .append("§r\n");
               stringBuilder.append("Advantage on hit: §c")
                  .append(attack.getStun() - recovery - 1)
                  .append("§r ticks of ")
                  .append(attack.getStunType())
                  .append(" Stun\n");
               if (attack.getBlockableType() == BlockableType.NON_BLOCKABLE) {
                  stringBuilder.append("§5Unblockable§r\n");
               } else {
                  stringBuilder.append("Advantage on block: §5").append(attack.getBlockStun() - recovery).append("§r ticks");
               }
            }
         }

         player.displayClientMessage(Component.nullToEmpty(stringBuilder.toString()), false);
      }
   }

   private static class FrameData {
      public final long initialTick;
      public Queue<FrameDataRequests.Tick> ticks = new LinkedList<>();
      public int finalAdvantage;
      public AbstractMove<?, ? super IAttacker<?, ?>> lastMove = null;
      public AbstractMove<?, ? super IAttacker<?, ?>> lastValidMove = null;
      private final FrameDataRequests.FrameDataType type;

      FrameData(long initialTick, FrameDataRequests.FrameDataType type) {
         this.initialTick = initialTick;
         this.type = type;
      }

      public FrameDataRequests.FrameDataType getType() {
         return this.type;
      }
   }

   public static enum FrameDataType {
      STAND,
      SPEC;
   }

   private static record Tick(boolean active) {
   }
}
