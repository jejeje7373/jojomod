package net.arna.jcraft.common.command;

import com.google.common.collect.MapDifference;
import com.google.common.collect.Maps;
import com.google.common.collect.Streams;
import com.google.common.collect.MapDifference.ValueDifference;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.AbstractMap.SimpleEntry;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.arna.jcraft.api.IAttackerType;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.argumenttype.SpecArgumentType;
import net.arna.jcraft.common.argumenttype.StandArgumentType;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

public class JCraftChangesCommand {
   private static Map<ResourceLocation, List<Pair<String, List<Pair<Component, MapDifference<String, Object>>>>>> CHANGES;

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("jcraft")
            .then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("changes").requires(JPerms.CHANGES.require()))
                        .executes(ctx -> run(ctx, null)))
                     .then(
                        ((RequiredArgumentBuilder)Commands.argument("stand", StandArgumentType.stand()).requires(JPerms.CHANGES_STAND.require()))
                           .executes(ctx -> run(ctx, (IAttackerType)ctx.getArgument("stand", StandType.class)))
                     ))
                  .then(
                     ((RequiredArgumentBuilder)Commands.argument("spec", SpecArgumentType.spec()).requires(JPerms.CHANGES_SPEC.require()))
                        .executes(ctx -> run(ctx, (IAttackerType)ctx.getArgument("spec", SpecType.class)))
                  )
            )
      );
   }

   private static int run(CommandContext<CommandSourceStack> ctx, IAttackerType type) {
      if (CHANGES == null) {
         ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.translatable("jcraft.commands.changes.looking"), true);
      }

      (CHANGES == null ? CompletableFuture.supplyAsync(JCraftChangesCommand::findChanges) : CompletableFuture.completedFuture(CHANGES)).thenAccept(changes -> {
         CHANGES = (Map<ResourceLocation, List<Pair<String, List<Pair<Component, MapDifference<String, Object>>>>>>)changes;
         if (type != null) {
            sendChanges(ctx, type.getId(), changes.get(type.getId()));
         } else {
            changes.forEach((type1, typeChanges) -> {
               if (!noChanges(typeChanges)) {
                  sendChanges(ctx, type1, (List<Pair<String, List<Pair<Component, MapDifference<String, Object>>>>>)typeChanges);
               }
            });
         }
      });
      return 1;
   }

   private static void sendChanges(
      CommandContext<CommandSourceStack> ctx, ResourceLocation type, List<Pair<String, List<Pair<Component, MapDifference<String, Object>>>>> changes
   ) {
      ((CommandSourceStack)ctx.getSource()).sendSuccess(() -> Component.translatable("jcraft.commands.changes.type", new Object[]{type}), true);
      if (noChanges(changes)) {
         ((CommandSourceStack)ctx.getSource())
            .sendSuccess(
               () -> Component.empty()
                     .append("    ")
                     .append(Component.translatable("jcraft.commands.changes.no_changes").withStyle(ChatFormatting.ITALIC)),
               true
            );
      } else {
         for (Pair<String, List<Pair<Component, MapDifference<String, Object>>>> moveSet : changes) {
            ((CommandSourceStack)ctx.getSource())
               .sendSuccess(
                  () -> Component.empty()
                        .append("    ")
                        .append(Component.translatable("jcraft.commands.changes.move_set", new Object[]{moveSet.getFirst()})),
                  true
               );

            for (Pair<Component, MapDifference<String, Object>> moveChanges : moveSet.getSecond()) {
               MapDifference<String, Object> diff = (MapDifference<String, Object>)moveChanges.getSecond();
               Map<String, ValueDifference<Object>> propsChanged = diff.entriesDiffering();
               Map<String, Object> propsAdded = diff.entriesOnlyOnRight();
               Map<String, Object> propsRemoved = diff.entriesOnlyOnLeft();
               propsChanged.forEach(
                  (prop, change) -> {
                     ((CommandSourceStack)ctx.getSource())
                        .sendSuccess(
                           () -> Component.empty()
                                 .append("        ")
                                 .append(Component.translatable("jcraft.commands.changes.property", new Object[]{moveChanges.getFirst(), prop})),
                           true
                        );
                     if (String.valueOf(change.leftValue()).length() <= 50 && String.valueOf(change.rightValue()).length() <= 50) {
                        ((CommandSourceStack)ctx.getSource())
                           .sendSuccess(
                              () -> Component.empty()
                                    .append("            ")
                                    .append(Component.translatable("jcraft.commands.changes.change", new Object[]{change.leftValue(), change.rightValue()})),
                              true
                           );
                     } else {
                        ((CommandSourceStack)ctx.getSource())
                           .sendSuccess(
                              () -> Component.empty()
                                    .append("            ")
                                    .append(Component.translatable("jcraft.commands.changes.too_long").withStyle(ChatFormatting.ITALIC)),
                              true
                           );
                     }
                  }
               );
               propsAdded.forEach(
                  (prop, value) -> {
                     ((CommandSourceStack)ctx.getSource())
                        .sendSuccess(
                           () -> Component.empty()
                                 .append("        ")
                                 .append(Component.translatable("jcraft.commands.changes.property", new Object[]{moveChanges.getFirst(), prop})),
                           true
                        );
                     ((CommandSourceStack)ctx.getSource())
                        .sendSuccess(
                           () -> Component.empty()
                                 .append("            ")
                                 .append(
                                    Component.translatable(
                                          "jcraft.commands.changes.addition",
                                          new Object[]{Component.literal(String.valueOf(value)).withStyle(ChatFormatting.WHITE)}
                                       )
                                       .withStyle(ChatFormatting.GREEN)
                                 ),
                           true
                        );
                  }
               );
               propsRemoved.forEach(
                  (prop, value) -> {
                     ((CommandSourceStack)ctx.getSource())
                        .sendSuccess(
                           () -> Component.empty()
                                 .append("        ")
                                 .append(Component.translatable("jcraft.commands.changes.property", new Object[]{moveChanges.getFirst(), prop})),
                           true
                        );
                     ((CommandSourceStack)ctx.getSource())
                        .sendSuccess(
                           () -> Component.empty()
                                 .append("            ")
                                 .append(
                                    Component.translatable(
                                          "jcraft.commands.changes.removal",
                                          new Object[]{Component.literal(String.valueOf(value)).withStyle(ChatFormatting.WHITE)}
                                       )
                                       .withStyle(ChatFormatting.RED)
                                 ),
                           true
                        );
                  }
               );
            }
         }
      }
   }

   private static boolean noChanges(List<Pair<String, List<Pair<Component, MapDifference<String, Object>>>>> changes) {
      return changes.stream().allMatch(p -> p.getSecond().stream().allMatch(p1 -> p1.getSecond().areEqual()));
   }

   @NotNull
   private static Map<ResourceLocation, List<Pair<String, List<Pair<Component, MapDifference<String, Object>>>>>> findChanges() {
      return MoveSetManager.getMoveSets()
         .entrySet()
         .stream()
         .map(
            moveSets -> Pair.of(
                  moveSets.getKey(),
                  moveSets.getValue()
                     .values()
                     .stream()
                     .map(moveSet -> Pair.of(moveSet.getName(), findChanges((MoveSet<?, ?>)moveSet)))
                     .filter(p -> p.getSecond() != null)
                     .toList()
               )
         )
         .collect(Collectors.toMap(Pair::getFirst, Pair::getSecond));
   }

   private static List<Pair<Component, MapDifference<String, Object>>> findChanges(MoveSet<?, ?> moveSet) {
      DataResult<JsonElement> original = moveSet.write(JsonOps.INSTANCE);
      DataResult<JsonElement> modified = moveSet.writeModified(JsonOps.INSTANCE);
      if (!original.result().isEmpty() && !modified.result().isEmpty()) {
         JsonArray originalMoves = ((JsonElement)original.result().get()).getAsJsonObject().getAsJsonArray("moves");
         JsonArray modifiedMoves = ((JsonElement)modified.result().get()).getAsJsonObject().getAsJsonArray("moves");
         List<Pair<Component, Map<String, Object>>> flattenedOriginal = flattenAndGetName(originalMoves);
         List<Pair<Component, Map<String, Object>>> flattenedModified = flattenAndGetName(modifiedMoves);
         return Streams.zip(flattenedOriginal.stream(), flattenedModified.stream(), Pair::of)
            .map(
               p -> Pair.of(
                     p.getFirst().getFirst(), Maps.difference(p.getFirst().getSecond(), p.getSecond().getSecond())
                  )
            )
            .toList();
      } else {
         return null;
      }
   }

   private static List<Pair<Component, Map<String, Object>>> flattenAndGetName(JsonArray moves) {
      return moves.asList()
         .stream()
         .<JsonObject>map(JsonElement::getAsJsonObject)
         .map(
            obj -> {
               JsonObject jsonName = Optional.ofNullable(obj.getAsJsonObject("move"))
                  .flatMap(obj1 -> Optional.ofNullable(obj1.getAsJsonObject("extras")))
                  .map(obj1 -> obj1.getAsJsonObject("name"))
                  .orElseGet(JsonObject::new);
               DataResult<Pair<Component, JsonElement>> nameRes = ExtraCodecs.COMPONENT.decode(JsonOps.INSTANCE, jsonName);
               Component name = nameRes.result().<Component>map(Pair::getFirst).orElse(Component.literal("ERROR"));
               return Pair.of(name, flatten(asMap(obj)));
            }
         )
         .toList();
   }

   private static Map<String, Object> flatten(Map<String, Object> map) {
      return map.entrySet()
         .stream()
         .flatMap(JCraftChangesCommand::flatten)
         .collect(LinkedHashMap::new, (m, e) -> m.put("/" + e.getKey(), e.getValue()), HashMap::putAll);
   }

   private static Stream<Entry<String, Object>> flatten(Entry<String, Object> entry) {
      if (entry == null) {
         return Stream.empty();
      } else if (entry.getValue() instanceof Map<?, ?> mapVal) {
         return mapVal.entrySet().stream().flatMap(e -> flatten(new SimpleEntry<>(entry.getKey() + "/" + e.getKey(), e.getValue())));
      } else {
         return entry.getValue() instanceof List<?> list
            ? IntStream.range(0, list.size()).mapToObj(i -> new SimpleEntry<>(entry.getKey() + "/" + i, list.get(i))).flatMap(JCraftChangesCommand::flatten)
            : Stream.of(entry);
      }
   }

   private static Object toObject(JsonElement element) {
      if (element.isJsonObject()) {
         return asMap(element.getAsJsonObject());
      } else if (element.isJsonArray()) {
         return asList(element.getAsJsonArray());
      } else if (element.isJsonPrimitive()) {
         return asPrimitive(element.getAsJsonPrimitive());
      } else {
         return element.isJsonNull() ? null : element;
      }
   }

   private static Map<String, Object> asMap(JsonObject obj) {
      return obj.entrySet()
         .stream()
         .map(entry -> Pair.of((String)entry.getKey(), toObject((JsonElement)entry.getValue())))
         .collect(Collectors.toMap(Pair::getFirst, Pair::getSecond, (a, b) -> a, LinkedHashMap::new));
   }

   private static List<Object> asList(JsonArray arr) {
      return arr.asList().stream().map(JCraftChangesCommand::toObject).collect(Collectors.toList());
   }

   private static Object asPrimitive(JsonPrimitive prim) {
      if (prim.isBoolean()) {
         return prim.getAsBoolean();
      } else {
         return prim.isNumber() ? prim.getAsNumber() : prim.getAsString();
      }
   }

   public static CompletableFuture<Void> onReload(
      PreparationBarrier preparationBarrier,
      ResourceManager resourceManager,
      ProfilerFiller preparationsProfiler,
      ProfilerFiller reloadProfiler,
      Executor backgroundExecutor,
      Executor gameExecutor
   ) {
      CHANGES = null;
      return CompletableFuture.<Void>supplyAsync(() -> null, backgroundExecutor).<Void>thenCompose(preparationBarrier::wait).thenAccept(v -> {
      });
   }
}
