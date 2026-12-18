package com.blockclover.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public record AppearanceCatalog(
   int version,
   int recordVersion,
   String defaultVariant,
   List<String> variants,
   List<AppearanceCatalog.Field> fields,
   CloverAppearance defaultAppearance,
   Map<String, CloverAppearance> portraits
) {
   public static final String RESOURCE = "/blockclover/appearance_catalog.json";
   public static final int FORMAT = 2;
   @Nullable
   private static AppearanceCatalog loaded;

   public AppearanceCatalog(
      int version,
      int recordVersion,
      String defaultVariant,
      List<String> variants,
      List<AppearanceCatalog.Field> fields,
      CloverAppearance defaultAppearance,
      Map<String, CloverAppearance> portraits
   ) {
      variants = List.copyOf(variants);
      fields = List.copyOf(fields);
      portraits = Map.copyOf(portraits);
      this.version = version;
      this.recordVersion = recordVersion;
      this.defaultVariant = defaultVariant;
      this.variants = variants;
      this.fields = fields;
      this.defaultAppearance = defaultAppearance;
      this.portraits = portraits;
   }

   public static synchronized AppearanceCatalog get() {
      if (loaded == null) {
         try (InputStream in = AppearanceCatalog.class.getResourceAsStream("/blockclover/appearance_catalog.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/appearance_catalog.json: run node tools/labs/character/export.mjs");
            }

            loaded = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         } catch (IOException var5) {
            throw new IllegalStateException("Cannot read /blockclover/appearance_catalog.json", var5);
         }
      }

      return loaded;
   }

   public static AppearanceCatalog parse(JsonObject json) {
      int version = json.get("version").getAsInt();
      if (version != 2) {
         throw new IllegalStateException("Appearance catalog format " + version + ", this build reads 2");
      } else {
         List<String> variants = new ArrayList<>();

         for (JsonElement variant : json.getAsJsonArray("variants")) {
            variants.add(variant.getAsString());
         }

         int recordVersion = json.get("recordVersion").getAsInt();
         List<AppearanceCatalog.Field> fields = parseFields(json.getAsJsonArray("fields"));
         Map<String, CloverAppearance> portraits = new LinkedHashMap<>();
         json.getAsJsonObject("portraits")
            .entrySet()
            .forEach(entry -> portraits.put((String)entry.getKey(), portrait(((JsonElement)entry.getValue()).getAsJsonObject(), fields, recordVersion)));
         return new AppearanceCatalog(
            version,
            recordVersion,
            json.get("defaultVariant").getAsString(),
            variants,
            fields,
            portrait(json.getAsJsonObject("defaultAppearance"), fields, recordVersion),
            portraits
         );
      }
   }

   private static CloverAppearance portrait(JsonObject json, List<AppearanceCatalog.Field> fields, int version) {
      Map<String, String> choices = new LinkedHashMap<>();

      for (AppearanceCatalog.Field field : fields) {
         JsonElement choice = json.get(field.id());
         if (choice == null || !choice.isJsonPrimitive() || !field.hasOption(choice.getAsString())) {
            throw new IllegalStateException("Invalid portrait choice for " + field.id() + " in /blockclover/appearance_catalog.json");
         }

         choices.put(field.id(), choice.getAsString());
      }

      return CloverAppearance.of(version, choices);
   }

   public static List<AppearanceCatalog.Field> parseFields(JsonArray array) {
      List<AppearanceCatalog.Field> fields = new ArrayList<>();

      for (JsonElement element : array) {
         JsonObject field = element.getAsJsonObject();
         List<AppearanceCatalog.Option> options = new ArrayList<>();

         for (JsonElement option : field.getAsJsonArray("options")) {
            JsonObject o = option.getAsJsonObject();
            options.add(new AppearanceCatalog.Option(o.get("id").getAsString(), o.get("label").getAsString()));
         }

         String id = field.get("id").getAsString();
         fields.add(
            new AppearanceCatalog.Field(
               id,
               field.has("label") ? field.get("label").getAsString() : id,
               field.get("kind").getAsString(),
               field.has("channel") && !field.get("channel").isJsonNull() ? field.get("channel").getAsString() : null,
               options
            )
         );
      }

      return fields;
   }

   @Nullable
   public AppearanceCatalog.Field field(String id) {
      for (AppearanceCatalog.Field field : this.fields) {
         if (field.id().equals(id)) {
            return field;
         }
      }

      return null;
   }

   public List<String> fieldIds() {
      return this.fields.stream().map(AppearanceCatalog.Field::id).toList();
   }

   public record Field(String id, String label, String kind, @Nullable String channel, List<AppearanceCatalog.Option> options) {
      public static final String RAMP = "ramp";
      public static final String CHOICE = "choice";

      public Field(String id, String label, String kind, @Nullable String channel, List<AppearanceCatalog.Option> options) {
         options = List.copyOf(options);
         this.id = id;
         this.label = label;
         this.kind = kind;
         this.channel = channel;
         this.options = options;
      }

      public boolean isRamp() {
         return "ramp".equals(this.kind);
      }

      public boolean hasOption(@Nullable String optionId) {
         return this.option(optionId) != null;
      }

      @Nullable
      public AppearanceCatalog.Option option(@Nullable String optionId) {
         for (AppearanceCatalog.Option option : this.options) {
            if (option.id().equals(optionId)) {
               return option;
            }
         }

         return null;
      }

      public String firstOption() {
         return this.options.get(0).id();
      }

      public List<String> optionIds() {
         return this.options.stream().map(AppearanceCatalog.Option::id).toList();
      }
   }

   public record Option(String id, String label) {
   }
}
