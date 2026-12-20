package com.jojo.mod.dialogue.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.jojo.mod.dialogue.DialogueAction;
import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueActions;
import com.jojo.mod.dialogue.DialogueCondition;
import com.jojo.mod.dialogue.DialogueContext;
import com.jojo.mod.dialogue.DialogueLine;
import com.jojo.mod.dialogue.DialogueNode;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.DialogueSpeaker;
import com.jojo.mod.dialogue.DialogueTree;
import com.jojo.mod.dialogue.network.C2SDialogueActionPacket;
import com.jojo.mod.dialogue.trees.DialogueBuiltinInjectors;
import com.jojo.mod.quest.CompanionAffinityManager;
import com.jojo.mod.quest.CompanionQuestStateManager;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

/**
 * Data-driven JSON dialogue loader reading character profiles and expandable lore chapters from
 * {@code data/<namespace>/dialogues/*.json}. Supports {@code merge_into} chapter files so future
 * story arcs can inject triggers, nodes, and options without modifying base profiles.
 */
@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE)
public final class DialogueJsonLoader extends SimpleJsonResourceReloadListener {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final Logger LOGGER = LogUtils.getLogger();
   public static final DialogueJsonLoader INSTANCE = new DialogueJsonLoader();

   private static volatile Map<String, DialogueTree> LOADED_TREES = Map.of();

   private DialogueJsonLoader() {
      super(GSON, "dialogues");
   }

   @SubscribeEvent
   public static void onAddReloadListeners(AddReloadListenerEvent event) {
      event.addListener(INSTANCE);
   }

   @Nullable
   public static DialogueTree getTree(@Nullable String characterId) {
      if (characterId == null || characterId.isEmpty()) {
         return null;
      }
      return LOADED_TREES.get(characterId.toLowerCase(Locale.ROOT));
   }

   @Override
   protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager, ProfilerFiller profiler) {
      Map<String, JsonObject> baseProfiles = new LinkedHashMap<>();
      List<Map.Entry<ResourceLocation, JsonObject>> chapterExtensions = new ArrayList<>();

      for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
         ResourceLocation id = entry.getKey();
         JsonElement element = entry.getValue();
         if (element == null || !element.isJsonObject()) {
            LOGGER.warn("[JoJo Dialogue] Skipping non-object JSON dialogue resource: {}", id);
            continue;
         }
         JsonObject obj = element.getAsJsonObject();
         String mergeTarget = GsonHelper.getAsString(obj, "merge_into", "").trim().toLowerCase(Locale.ROOT);
         if (!mergeTarget.isEmpty()) {
            chapterExtensions.add(Map.entry(id, obj));
            continue;
         }
         String charId = GsonHelper.getAsString(obj, "character", stem(id.getPath())).trim().toLowerCase(Locale.ROOT);
         if (charId.isEmpty()) {
            LOGGER.warn("[JoJo Dialogue] Skipping dialogue resource without character id: {}", id);
            continue;
         }
         JsonObject copy = obj.deepCopy();
         JsonObject existing = baseProfiles.get(charId);
         if (existing == null) {
            baseProfiles.put(charId, copy);
         } else {
            mergeIntoBase(existing, copy, false);
         }
      }

      for (Map.Entry<ResourceLocation, JsonObject> extEntry : chapterExtensions) {
         JsonObject ext = extEntry.getValue();
         String target = GsonHelper.getAsString(ext, "merge_into", "").trim().toLowerCase(Locale.ROOT);
         JsonObject base = baseProfiles.get(target);
         if (base == null) {
            LOGGER.warn("[JoJo Dialogue] Expansion {} targets missing base character '{}'", extEntry.getKey(), target);
            continue;
         }
         mergeIntoBase(base, ext, true);
      }

      Map<String, DialogueTree> compiled = new LinkedHashMap<>();
      for (Map.Entry<String, JsonObject> entry : baseProfiles.entrySet()) {
         try {
            DialogueTree tree = parseTree(entry.getKey(), entry.getValue());
            compiled.put(entry.getKey(), tree);
         } catch (Exception ex) {
            LOGGER.error("[JoJo Dialogue] Failed to compile JSON dialogue tree '{}'", entry.getKey(), ex);
         }
      }

      LOADED_TREES = Collections.unmodifiableMap(compiled);
      LOGGER.info("[JoJo Dialogue] Loaded {} JSON dialogue profile(s): {}", compiled.size(), compiled.keySet());
   }

   private static void mergeIntoBase(JsonObject base, JsonObject ext, boolean prependTriggers) {
      for (String key : new String[]{"archetype", "motivation", "flaw", "speech_style"}) {
         if (ext.has(key) && ext.get(key).isJsonPrimitive()) {
            base.add(key, ext.get(key).deepCopy());
         }
      }
      if (ext.has("unlockedLoreFlags") && ext.get("unlockedLoreFlags").isJsonArray()) {
         JsonArray baseFlags = base.has("unlockedLoreFlags") && base.get("unlockedLoreFlags").isJsonArray()
            ? base.getAsJsonArray("unlockedLoreFlags")
            : new JsonArray();
         for (JsonElement el : ext.getAsJsonArray("unlockedLoreFlags")) {
            baseFlags.add(el.deepCopy());
         }
         base.add("unlockedLoreFlags", baseFlags);
      }

      if (ext.has("speaker") && ext.get("speaker").isJsonObject()) {
         JsonObject baseSpeaker = base.has("speaker") && base.get("speaker").isJsonObject()
            ? base.getAsJsonObject("speaker")
            : new JsonObject();
         for (Map.Entry<String, JsonElement> e : ext.getAsJsonObject("speaker").entrySet()) {
            baseSpeaker.add(e.getKey(), e.getValue().deepCopy());
         }
         base.add("speaker", baseSpeaker);
      }

      if (ext.has("entry_triggers") && ext.get("entry_triggers").isJsonArray()) {
         JsonArray baseTriggers = base.has("entry_triggers") && base.get("entry_triggers").isJsonArray()
            ? base.getAsJsonArray("entry_triggers")
            : new JsonArray();
         JsonArray extTriggers = ext.getAsJsonArray("entry_triggers");
         if (prependTriggers) {
            JsonArray merged = new JsonArray();
            for (JsonElement el : extTriggers) {
               merged.add(el.deepCopy());
            }
            for (JsonElement el : baseTriggers) {
               merged.add(el);
            }
            base.add("entry_triggers", merged);
         } else {
            for (JsonElement el : extTriggers) {
               baseTriggers.add(el.deepCopy());
            }
            base.add("entry_triggers", baseTriggers);
         }
      }

      JsonObject baseNodes = base.has("nodes") && base.get("nodes").isJsonObject()
         ? base.getAsJsonObject("nodes")
         : new JsonObject();
      if (ext.has("nodes") && ext.get("nodes").isJsonObject()) {
         for (Map.Entry<String, JsonElement> nodeEntry : ext.getAsJsonObject("nodes").entrySet()) {
            baseNodes.add(nodeEntry.getKey(), nodeEntry.getValue().deepCopy());
         }
      }

      if (ext.has("inject_options") && ext.get("inject_options").isJsonObject()) {
         for (Map.Entry<String, JsonElement> injEntry : ext.getAsJsonObject("inject_options").entrySet()) {
            if (!injEntry.getValue().isJsonArray()) {
               continue;
            }
            JsonElement targetNodeEl = baseNodes.get(injEntry.getKey());
            if (targetNodeEl == null || !targetNodeEl.isJsonObject()) {
               continue;
            }
            JsonObject targetNode = targetNodeEl.getAsJsonObject();
            JsonArray opts = targetNode.has("options") && targetNode.get("options").isJsonArray()
               ? targetNode.getAsJsonArray("options")
               : new JsonArray();
            targetNode.add("options", insertBeforeCloseOption(opts, injEntry.getValue().getAsJsonArray()));
         }
      }

      base.add("nodes", baseNodes);
   }

   private static JsonArray insertBeforeCloseOption(JsonArray existing, JsonArray extras) {
      JsonArray out = new JsonArray();
      List<JsonElement> trailingClose = new ArrayList<>();
      for (JsonElement el : existing) {
         if (el.isJsonObject() && C2SDialogueActionPacket.ACTION_CLOSE.equals(GsonHelper.getAsString(el.getAsJsonObject(), "id", ""))) {
            trailingClose.add(el);
         } else {
            out.add(el);
         }
      }
      for (JsonElement el : extras) {
         out.add(el.deepCopy());
      }
      for (JsonElement el : trailingClose) {
         out.add(el);
      }
      return out;
   }

   private static DialogueTree parseTree(String charId, JsonObject rootObj) {
      String rootNodeId = GsonHelper.getAsString(rootObj, "root", "root");
      DialogueTree.Builder builder = DialogueTree.builder(charId, rootNodeId);

      DialogueSpeaker speaker = null;
      if (rootObj.has("speaker") && rootObj.get("speaker").isJsonObject()) {
         speaker = parseSpeaker(charId, rootObj.getAsJsonObject("speaker"));
         builder.speaker(speaker);
      }

      DialogueTree.NarrativeProfile narrative = parseNarrativeProfile(rootObj);
      if (narrative != null) {
         builder.narrativeProfile(narrative);
      }

      if (rootObj.has("entry_triggers") && rootObj.get("entry_triggers").isJsonArray()) {
         for (JsonElement el : rootObj.getAsJsonArray("entry_triggers")) {
            if (!el.isJsonObject()) {
               continue;
            }
            JsonObject trig = el.getAsJsonObject();
            String nodeId = GsonHelper.getAsString(trig, "node", "");
            DialogueCondition cond = parseConditions(trig.get("conditions"));
            if (!nodeId.isEmpty()) {
               builder.entryTrigger(cond, nodeId);
            }
         }
      }

      if (rootObj.has("nodes") && rootObj.get("nodes").isJsonObject()) {
         for (Map.Entry<String, JsonElement> entry : rootObj.getAsJsonObject("nodes").entrySet()) {
            if (entry.getValue().isJsonObject()) {
               builder.add(parseNode(entry.getKey(), entry.getValue().getAsJsonObject()));
            }
         }
      }

      return builder.build();
   }

   private static DialogueSpeaker parseSpeaker(String charId, JsonObject obj) {
      String displayName = GsonHelper.getAsString(obj, "display_name", capitalize(charId));
      String soundStr = GsonHelper.getAsString(obj, "voice_sound", "minecraft:block.note_block.harp");
      ResourceLocation soundLoc = ResourceLocation.tryParse(soundStr);
      if (soundLoc == null) {
         soundLoc = new ResourceLocation("minecraft", "block.note_block.harp");
      }
      float basePitch = GsonHelper.getAsFloat(obj, "base_pitch", 1.0F);
      float pitchVar = GsonHelper.getAsFloat(obj, "pitch_variance", 0.12F);
      float volume = GsonHelper.getAsFloat(obj, "volume", 0.22F);
      float speed = GsonHelper.getAsFloat(obj, "typewriter_speed", 2.0F);
      String portraitStr = GsonHelper.getAsString(obj, "portrait_texture", "").trim();
      ResourceLocation portrait = portraitStr.isEmpty() ? null : ResourceLocation.tryParse(portraitStr);

      return new DialogueSpeaker(charId, displayName, soundLoc, basePitch, pitchVar, volume, speed, portrait);
   }

   @Nullable
   private static DialogueTree.NarrativeProfile parseNarrativeProfile(JsonObject rootObj) {
      String archetype = GsonHelper.getAsString(rootObj, "archetype", "").trim();
      String motivation = GsonHelper.getAsString(rootObj, "motivation", "").trim();
      String flaw = GsonHelper.getAsString(rootObj, "flaw", "").trim();
      String speechStyle = GsonHelper.getAsString(rootObj, "speech_style", "").trim();
      List<String> flags = new ArrayList<>();
      if (rootObj.has("unlockedLoreFlags") && rootObj.get("unlockedLoreFlags").isJsonArray()) {
         for (JsonElement el : rootObj.getAsJsonArray("unlockedLoreFlags")) {
            if (el != null && el.isJsonPrimitive()) {
               String flag = el.getAsString().trim();
               if (!flag.isEmpty()) {
                  flags.add(flag);
               }
            }
         }
      }
      if (archetype.isEmpty() && motivation.isEmpty() && flaw.isEmpty() && speechStyle.isEmpty() && flags.isEmpty()) {
         return null;
      }
      return new DialogueTree.NarrativeProfile(archetype, motivation, flaw, speechStyle, flags);
   }

   private static DialogueNode parseNode(String nodeId, JsonObject obj) {
      String dynamicKey = GsonHelper.getAsString(obj, "dynamic_text", "");
      String defaultText = GsonHelper.getAsString(obj, "text", "");
      List<TextVariant> variants = parseVariants(obj.get("variants"));
      float speedOverride = GsonHelper.getAsFloat(obj, "speed", 0.0F);

      DialogueLine line = DialogueLine.dynamic(ctx -> {
         if (!dynamicKey.isEmpty()) {
            String resolved = DialogueBuiltinInjectors.resolveDynamicText(dynamicKey, ctx);
            if (!resolved.isEmpty()) {
               return resolved;
            }
         }
         for (TextVariant variant : variants) {
            if (variant.condition.test(ctx)) {
               return variant.text;
            }
         }
         return defaultText;
      }, speedOverride);

      DialogueNode.Builder builder = DialogueNode.of(nodeId, line);

      if (obj.has("conditions")) {
         String fallback = GsonHelper.getAsString(obj, "fallback", "root");
         builder.condition(parseConditions(obj.get("conditions")), fallback);
      }

      if (obj.has("on_enter")) {
         DialogueAction enterAction = parseActions(obj.get("on_enter"));
         if (enterAction != null) {
            builder.onEnter(enterAction);
         }
      }

      List<String> builtinInjectors = new ArrayList<>();
      if (obj.has("inject_builtin") && obj.get("inject_builtin").isJsonArray()) {
         for (JsonElement el : obj.getAsJsonArray("inject_builtin")) {
            if (el.isJsonPrimitive()) {
               builtinInjectors.add(el.getAsString());
            }
         }
      }

      List<DialogueOption> staticOpts = new ArrayList<>();
      if (obj.has("options") && obj.get("options").isJsonArray()) {
         for (JsonElement el : obj.getAsJsonArray("options")) {
            if (el.isJsonObject()) {
               staticOpts.add(parseOption(el.getAsJsonObject()));
            }
         }
      }

      if (!builtinInjectors.isEmpty()) {
         builder.dynamicOptions(ctx -> {
            List<DialogueOption> combined = new ArrayList<>();
            for (String injId : builtinInjectors) {
               combined.addAll(DialogueBuiltinInjectors.resolve(injId, ctx));
            }
            return combined;
         });
      }

      for (DialogueOption opt : staticOpts) {
         builder.option(opt);
      }

      return builder.build();
   }

   private static List<TextVariant> parseVariants(@Nullable JsonElement el) {
      if (el == null || !el.isJsonArray()) {
         return List.of();
      }
      List<TextVariant> list = new ArrayList<>();
      for (JsonElement item : el.getAsJsonArray()) {
         if (!item.isJsonObject()) {
            continue;
         }
         JsonObject v = item.getAsJsonObject();
         String text = GsonHelper.getAsString(v, "text", "");
         DialogueCondition cond = parseConditions(v.get("conditions"));
         list.add(new TextVariant(cond, text));
      }
      return list;
   }

   private static DialogueOption parseOption(JsonObject obj) {
      String id = GsonHelper.getAsString(obj, "id", "opt");
      String label = GsonHelper.getAsString(obj, "label", "Continuar");
      byte style = parseStyle(GsonHelper.getAsString(obj, "style", "normal"));
      String next = obj.has("next") && !obj.get("next").isJsonNull() ? GsonHelper.getAsString(obj, "next", "") : null;
      if (next != null && next.isEmpty()) {
         next = null;
      }
      int rep = GsonHelper.getAsInt(obj, "reputation", 0);
      boolean once = GsonHelper.getAsBoolean(obj, "once_per_session", false);
      DialogueCondition cond = parseConditions(obj.get("conditions"));

      DialogueAction action = null;
      if (obj.has("actions")) {
         action = parseActions(obj.get("actions"));
      } else if (obj.has("action")) {
         action = parseActions(obj.get("action"));
      }

      DialogueOption.Builder builder = DialogueOption.builder(id, label)
         .style(style)
         .next(next)
         .reputation(rep)
         .condition(cond)
         .action(action);
      if (once) {
         builder.oncePerSession();
      }
      return builder.build();
   }

   private static DialogueCondition parseConditions(@Nullable JsonElement el) {
      if (el == null || el.isJsonNull()) {
         return DialogueCondition.always();
      }
      if (el.isJsonObject()) {
         return parseSingleCondition(el.getAsJsonObject());
      }
      if (!el.isJsonArray()) {
         return DialogueCondition.always();
      }
      DialogueCondition combined = DialogueCondition.always();
      for (JsonElement item : el.getAsJsonArray()) {
         if (item.isJsonObject()) {
            combined = combined.and(parseSingleCondition(item.getAsJsonObject()));
         }
      }
      return combined;
   }

   private static DialogueCondition parseSingleCondition(JsonObject obj) {
      String type = GsonHelper.getAsString(obj, "type", "").trim().toLowerCase(Locale.ROOT);
      return switch (type) {
         case "has_flag" -> DialogueCondition.hasFlag(GsonHelper.getAsString(obj, "flag", ""));
         case "not_has_flag" -> DialogueCondition.notHasFlag(GsonHelper.getAsString(obj, "flag", ""));
         case "min_reputation" -> DialogueCondition.minReputation(GsonHelper.getAsInt(obj, "value", 0));
         case "max_reputation" -> DialogueCondition.maxReputation(GsonHelper.getAsInt(obj, "value", 0));
         case "min_affinity" -> {
            String compName = GsonHelper.getAsString(obj, "companion", "YEFRI").toUpperCase(Locale.ROOT);
            int val = GsonHelper.getAsInt(obj, "value", 0);
            CompanionAffinityManager.Companion comp = parseCompanion(compName);
            yield comp != null ? DialogueCondition.minAffinity(comp, val) : DialogueCondition.always();
         }
         case "has_item" -> {
            Item item = resolveItem(GsonHelper.getAsString(obj, "item", ""));
            int count = GsonHelper.getAsInt(obj, "count", 1);
            yield item != null ? DialogueCondition.hasItem(item, count) : ctx -> false;
         }
         case "has_red_flowers" -> DialogueCondition.hasRedFlowers(GsonHelper.getAsInt(obj, "count", 1));
         case "player_low_health" -> DialogueCondition.playerLowHealth(GsonHelper.getAsFloat(obj, "max_ratio", 0.55F));
         case "player_riding_horse" -> DialogueCondition.playerRidingHorse();
         case "race_active" -> DialogueCondition.raceActive();
         case "race_inactive" -> DialogueCondition.raceInactive();
         case "player_has_stand" -> DialogueCondition.playerHasStand();
         case "is_night" -> DialogueCondition.isNight();
         case "silas_stage_lt" -> DialogueCondition.silasStageLt(GsonHelper.getAsInt(obj, "value", 7));
         case "silas_stage_gte" -> DialogueCondition.silasStageGte(GsonHelper.getAsInt(obj, "value", 7));
         case "checkpoint_reached" -> {
            String cp = obj.has("checkpoint") ? GsonHelper.getAsString(obj, "checkpoint", "") : GsonHelper.getAsString(obj, "value", "");
            yield DialogueCondition.checkpointReached(cp);
         }
         case "at_checkpoint" -> {
            String cp = obj.has("checkpoint") ? GsonHelper.getAsString(obj, "checkpoint", "") : GsonHelper.getAsString(obj, "value", "");
            yield DialogueCondition.atCheckpoint(cp);
         }
         case "quest_state" -> {
            String questId = obj.has("quest") ? GsonHelper.getAsString(obj, "quest", "") : GsonHelper.getAsString(obj, "id", "");
            String stateStr = obj.has("state") ? GsonHelper.getAsString(obj, "state", "NOT_STARTED") : GsonHelper.getAsString(obj, "value", "NOT_STARTED");
            yield DialogueCondition.questState(questId, CompanionQuestStateManager.QuestState.byName(stateStr));
         }
         case "quest_step_min" -> {
            String questId = obj.has("quest") ? GsonHelper.getAsString(obj, "quest", "") : GsonHelper.getAsString(obj, "id", "");
            int step = obj.has("step") ? GsonHelper.getAsInt(obj, "step", 1) : GsonHelper.getAsInt(obj, "value", 1);
            yield DialogueCondition.questStepMin(questId, step);
         }
         case "min_lore_stage" -> DialogueCondition.minLoreStage(GsonHelper.getAsInt(obj, "value", 0));
         case "max_lore_stage" -> DialogueCondition.maxLoreStage(GsonHelper.getAsInt(obj, "value", 3));
         case "min_conversations" -> DialogueCondition.minConversations(GsonHelper.getAsInt(obj, "value", 1));
         default -> {
            LOGGER.warn("[JoJo Dialogue] Unknown condition type '{}'", type);
            yield DialogueCondition.always();
         }
      };
   }

   @Nullable
   private static DialogueAction parseActions(@Nullable JsonElement el) {
      if (el == null || el.isJsonNull()) {
         return null;
      }
      if (el.isJsonObject()) {
         return parseSingleAction(el.getAsJsonObject());
      }
      if (!el.isJsonArray()) {
         return null;
      }
      List<DialogueAction> actions = new ArrayList<>();
      for (JsonElement item : el.getAsJsonArray()) {
         if (item.isJsonObject()) {
            DialogueAction act = parseSingleAction(item.getAsJsonObject());
            if (act != null) {
               actions.add(act);
            }
         }
      }
      if (actions.isEmpty()) {
         return null;
      }
      if (actions.size() == 1) {
         return actions.get(0);
      }
      return DialogueActions.compose(actions.toArray(new DialogueAction[0]));
   }

   @Nullable
   private static DialogueAction parseSingleAction(JsonObject obj) {
      String type = GsonHelper.getAsString(obj, "type", "").trim().toLowerCase(Locale.ROOT);
      return switch (type) {
         case "set_flag" -> DialogueActions.setFlag(GsonHelper.getAsString(obj, "flag", ""));
         case "remove_flag" -> DialogueActions.removeFlag(GsonHelper.getAsString(obj, "flag", ""));
         case "advance_lore_stage" -> DialogueActions.advanceLoreStage(GsonHelper.getAsInt(obj, "stage", -1));
         case "modify_reputation" -> DialogueActions.modifyReputation(GsonHelper.getAsInt(obj, "delta", 0));
         case "give_item" -> {
            Item item = resolveItem(GsonHelper.getAsString(obj, "item", ""));
            int count = GsonHelper.getAsInt(obj, "count", 1);
            yield item != null ? DialogueActions.giveItem(item, count) : null;
         }
         case "consume_item" -> {
            Item item = resolveItem(GsonHelper.getAsString(obj, "item", ""));
            int count = GsonHelper.getAsInt(obj, "count", 1);
            yield item != null ? DialogueActions.consumeItem(item, count) : null;
         }
         case "start_quest" -> {
            String questId = obj.has("quest") ? GsonHelper.getAsString(obj, "quest", "") : GsonHelper.getAsString(obj, "id", "");
            yield !questId.isBlank() ? DialogueActions.startQuest(questId) : null;
         }
         case "advance_quest" -> {
            String questId = obj.has("quest") ? GsonHelper.getAsString(obj, "quest", "") : GsonHelper.getAsString(obj, "id", "");
            int step = GsonHelper.getAsInt(obj, "step", 0);
            yield !questId.isBlank() ? DialogueActions.advanceQuest(questId, step) : null;
         }
         case "complete_quest" -> {
            String questId = obj.has("quest") ? GsonHelper.getAsString(obj, "quest", "") : GsonHelper.getAsString(obj, "id", "");
            yield !questId.isBlank() ? DialogueActions.completeQuest(questId) : null;
         }
         case "trade_item" -> {
            Item cost = resolveItem(GsonHelper.getAsString(obj, "cost_item", ""));
            Item reward = resolveItem(GsonHelper.getAsString(obj, "reward_item", ""));
            if (cost == null || reward == null) {
               yield null;
            }
            yield DialogueActions.tradeItem(
               cost,
               GsonHelper.getAsInt(obj, "cost_count", 1),
               reward,
               GsonHelper.getAsInt(obj, "reward_count", 1),
               GsonHelper.getAsInt(obj, "reputation", 0),
               GsonHelper.getAsString(obj, "success", ""),
               GsonHelper.getAsString(obj, "fail", "")
            );
         }
         case "heal_player" -> DialogueActions.healPlayer(
            GsonHelper.getAsFloat(obj, "amount", 6.0F),
            GsonHelper.getAsInt(obj, "food", 0),
            GsonHelper.getAsFloat(obj, "saturation", 0.4F),
            GsonHelper.getAsInt(obj, "reputation", 0),
            GsonHelper.getAsString(obj, "message", "")
         );
         case "heal_horse" -> DialogueActions.healHorse(
            GsonHelper.getAsFloat(obj, "amount", 10.0F),
            GsonHelper.getAsInt(obj, "reputation", 0),
            GsonHelper.getAsString(obj, "message", "")
         );
         case "follow_player" -> DialogueActions.setFollowPlayer(
            GsonHelper.getAsBoolean(obj, "follow", true),
            GsonHelper.getAsString(obj, "follow_message", ""),
            GsonHelper.getAsString(obj, "wait_message", "")
         );
         case "make_angry" -> {
            int ticks = GsonHelper.getAsInt(obj, "ticks", 1200);
            int minRepForAttack = GsonHelper.getAsInt(obj, "require_max_reputation", 999);
            String bubble = GsonHelper.getAsString(obj, "bubble", "");
            String fallbackBubble = GsonHelper.getAsString(obj, "fallback_bubble", bubble);
            yield ctx -> {
               if (ctx.reputation() <= minRepForAttack) {
                  return DialogueActions.makeNpcAngry(ticks, bubble).execute(ctx);
               }
               return DialogueActionResult.closeWithBubble(fallbackBubble);
            };
         }
         case "make_flee" -> DialogueActions.makeNpcFlee(
            GsonHelper.getAsInt(obj, "ticks", 200),
            GsonHelper.getAsString(obj, "bubble", "")
         );
         case "message" -> {
            String msg = GsonHelper.getAsString(obj, "text", "");
            yield ctx -> DialogueActionResult.message(msg);
         }
         case "redirect" -> {
            String node = GsonHelper.getAsString(obj, "node", "root");
            String text = obj.has("text") ? GsonHelper.getAsString(obj, "text", "") : null;
            yield ctx -> DialogueActionResult.redirect(node, text);
         }
         case "close" -> {
            String bubble = obj.has("bubble") ? GsonHelper.getAsString(obj, "bubble", "") : null;
            yield ctx -> bubble != null && !bubble.isEmpty()
               ? DialogueActionResult.closeWithBubble(bubble)
               : DialogueActionResult.closeSilent();
         }
         default -> {
            LOGGER.warn("[JoJo Dialogue] Unknown action type '{}'", type);
            yield null;
         }
      };
   }

   @Nullable
   private static Item resolveItem(String itemId) {
      if (itemId == null || itemId.isEmpty()) {
         return null;
      }
      ResourceLocation rl = ResourceLocation.tryParse(itemId);
      if (rl == null) {
         return null;
      }
      Item item = ForgeRegistries.ITEMS.getValue(rl);
      return item == null || item == Items.AIR ? null : item;
   }

   @Nullable
   private static CompanionAffinityManager.Companion parseCompanion(String name) {
      try {
         return CompanionAffinityManager.Companion.valueOf(name);
      } catch (IllegalArgumentException ex) {
         return null;
      }
   }

   private static byte parseStyle(String style) {
      return switch (style.trim().toLowerCase(Locale.ROOT)) {
         case "quest" -> DialogueOption.STYLE_QUEST;
         case "danger" -> DialogueOption.STYLE_DANGER;
         case "close" -> DialogueOption.STYLE_CLOSE;
         case "friendly" -> DialogueOption.STYLE_FRIENDLY;
         default -> DialogueOption.STYLE_NORMAL;
      };
   }

   private static String stem(String path) {
      int slash = path.lastIndexOf('/');
      return slash >= 0 ? path.substring(slash + 1) : path;
   }

   private static String capitalize(String s) {
      if (s == null || s.isEmpty()) {
         return "NPC";
      }
      return Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   private record TextVariant(DialogueCondition condition, String text) {
   }
}
