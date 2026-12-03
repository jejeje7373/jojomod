package net.arna.jcraft.client.argumenttype;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Locale;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import net.arna.jcraft.api.pose.ModelType;

public class ModelTypeArgument implements ArgumentType<ModelType<?>> {
   public ModelType<?> parse(StringReader reader) throws CommandSyntaxException {
      String s = reader.readString();
      ModelType<?> modelType = ModelType.fromName(s);
      if (modelType == null) {
         throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(reader);
      } else {
         return modelType;
      }
   }

   public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
      String input = builder.getRemainingLowerCase();

      for (Entry<String, ModelType<?>> entry : ModelType.getAllModelTypes().entrySet()) {
         String name = entry.getKey();
         if (name.toLowerCase(Locale.ROOT).startsWith(input)) {
            builder.suggest(name);
         }
      }

      return builder.buildFuture();
   }

   private ModelTypeArgument() {
   }

   public static ModelTypeArgument modelType() {
      return new ModelTypeArgument();
   }
}
