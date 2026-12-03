package net.arna.jcraft.client.argumenttype;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;

public class PoseModifierArgument implements ArgumentType<PoseModifierArgument.ParsedPose> {
   private static final SimpleCommandExceptionType INVALID_POSE_MODIFIER = new SimpleCommandExceptionType(() -> "Invalid pose modifier");

   public PoseModifierArgument.ParsedPose parse(StringReader reader) throws CommandSyntaxException {
      String input = reader.getRemaining();
      int c = reader.getCursor();
      reader.setCursor(c + input.length());

      try {
         return new PoseModifierArgument.ParsedPose(input, PoseModifiers.parse(input));
      } catch (IllegalArgumentException var5) {
         reader.setCursor(c);
         throw INVALID_POSE_MODIFIER.createWithContext(reader);
      }
   }

   private PoseModifierArgument() {
   }

   public static PoseModifierArgument pose() {
      return new PoseModifierArgument();
   }

   public static record ParsedPose(String raw, IPoseModifier pose) {
   }
}
