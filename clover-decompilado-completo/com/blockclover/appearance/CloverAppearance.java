package com.blockclover.appearance;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

public record CloverAppearance(
   int v,
   String skinTone,
   String hairStyle,
   String hairColor,
   String eyeShape,
   String eyeColor,
   String outfit,
   String facialHair,
   String necklace,
   String headpiece,
   String raceMark,
   String squadRobe,
   String hatColor,
   String hornColor,
   boolean shopCut
) {
   public static final List<String> FIELD_IDS = List.of(
      "skinTone",
      "hairStyle",
      "hairColor",
      "eyeShape",
      "eyeColor",
      "outfit",
      "facialHair",
      "necklace",
      "headpiece",
      "raceMark",
      "squadRobe",
      "hatColor",
      "hornColor"
   );
   public static final int MAX_ID_CHARS = 48;
   public static final CloverAppearance UNSET = new CloverAppearance(1, "", "", "", "", "", "");
   private static final CloverAppearance LEGACY_DEFAULT = new CloverAppearance(1, "fair", "swept", "black", "sharp", "green", "commoner");
   public static final MapCodec<CloverAppearance> CODEC = RecordCodecBuilder.mapCodec(
         instance -> instance.group(
               Codec.INT.optionalFieldOf("v").forGetter(look -> Optional.of(look.v())),
               Codec.STRING.optionalFieldOf("skinTone", "").forGetter(CloverAppearance::skinTone),
               Codec.STRING.optionalFieldOf("hairStyle", "").forGetter(CloverAppearance::hairStyle),
               Codec.STRING.optionalFieldOf("hairColor", "").forGetter(CloverAppearance::hairColor),
               Codec.STRING.optionalFieldOf("eyeShape", "").forGetter(CloverAppearance::eyeShape),
               Codec.STRING.optionalFieldOf("eyeColor", "").forGetter(CloverAppearance::eyeColor),
               Codec.STRING.optionalFieldOf("outfit", "").forGetter(CloverAppearance::outfit),
               Codec.STRING.optionalFieldOf("facialHair", "none").forGetter(CloverAppearance::facialHair),
               Codec.STRING.optionalFieldOf("necklace", "none").forGetter(CloverAppearance::necklace),
               Codec.STRING.optionalFieldOf("headpiece", "none").forGetter(CloverAppearance::headpiece),
               Codec.STRING.optionalFieldOf("raceMark", "none").forGetter(CloverAppearance::raceMark),
               Codec.STRING.optionalFieldOf("squadRobe", "none").forGetter(CloverAppearance::squadRobe),
               Codec.STRING.optionalFieldOf("hatColor", "default").forGetter(CloverAppearance::hatColor),
               Codec.STRING.optionalFieldOf("hornColor", "default").forGetter(CloverAppearance::hornColor)
            )
            .apply(
               instance,
               (v, skinTone, hairStyle, hairColor, eyeShape, eyeColor, outfit, facialHair, necklace, headpiece, raceMark, squadRobe, hatColor, hornColor) -> new CloverAppearance(
                  v.orElse(1),
                  skinTone,
                  hairStyle,
                  hairColor,
                  eyeShape,
                  eyeColor,
                  outfit,
                  facialHair,
                  necklace,
                  headpiece,
                  raceMark,
                  squadRobe,
                  hatColor,
                  hornColor
               )
            )
      )
      .xmap(CloverAppearanceRules::onLoad, Function.identity());
   public static final MapCodec<CloverAppearance> ATTACHMENT_CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            CODEC.forGetter(look -> look),
            Codec.BOOL.optionalFieldOf("selected", false).forGetter(look -> !look.equals(UNSET)),
            Codec.BOOL.optionalFieldOf("headwearHidden", false).forGetter(CloverAppearance::headwearHidden)
         )
         .apply(instance, (look, selected, hidden) -> {
            if (!selected && look.equals(LEGACY_DEFAULT)) {
               return UNSET;
            } else {
               return !hidden && look.headwearHidden() ? OutfitHeadwear.wear(look, look.outfit(), true) : look;
            }
         })
   );
   private static final StreamCodec<ByteBuf, String> ID = ByteBufCodecs.stringUtf8(48);
   public static final StreamCodec<ByteBuf, CloverAppearance> STREAM_CODEC = StreamCodec.of(
      (buf, look) -> {
         ByteBufCodecs.VAR_INT.encode(buf, look.v);
         ID.encode(buf, look.skinTone);
         ID.encode(buf, look.hairStyle);
         ID.encode(buf, look.hairColor);
         ID.encode(buf, look.eyeShape);
         ID.encode(buf, look.eyeColor);
         ID.encode(buf, look.outfit);
         ID.encode(buf, look.facialHair);
         ID.encode(buf, look.necklace);
         ID.encode(buf, look.headpiece);
         ID.encode(buf, look.raceMark);
         ID.encode(buf, look.squadRobe);
         ID.encode(buf, look.hatColor);
         ID.encode(buf, look.hornColor);
      },
      buf -> new CloverAppearance(
         (Integer)ByteBufCodecs.VAR_INT.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf),
         (String)ID.decode(buf)
      )
   );

   public CloverAppearance(
      int v,
      String skinTone,
      String hairStyle,
      String hairColor,
      String eyeShape,
      String eyeColor,
      String outfit,
      String facialHair,
      String necklace,
      String headpiece,
      String raceMark,
      String squadRobe,
      String hatColor,
      String hornColor,
      boolean shopCut
   ) {
      skinTone = clean(skinTone);
      hairStyle = clean(hairStyle);
      hairColor = clean(hairColor);
      eyeShape = clean(eyeShape);
      eyeColor = clean(eyeColor);
      outfit = clean(outfit);
      facialHair = facialHair == null ? "none" : clean(facialHair);
      necklace = necklace == null ? "none" : clean(necklace);
      headpiece = headpiece == null ? "none" : clean(headpiece);
      raceMark = raceMark == null ? "none" : clean(raceMark);
      squadRobe = squadRobe == null ? "none" : clean(squadRobe);
      hatColor = hatColor == null ? "default" : clean(hatColor);
      hornColor = hornColor == null ? "default" : clean(hornColor);
      this.v = v;
      this.skinTone = skinTone;
      this.hairStyle = hairStyle;
      this.hairColor = hairColor;
      this.eyeShape = eyeShape;
      this.eyeColor = eyeColor;
      this.outfit = outfit;
      this.facialHair = facialHair;
      this.necklace = necklace;
      this.headpiece = headpiece;
      this.raceMark = raceMark;
      this.squadRobe = squadRobe;
      this.hatColor = hatColor;
      this.hornColor = hornColor;
      this.shopCut = shopCut;
   }

   public CloverAppearance(
      int v,
      String skinTone,
      String hairStyle,
      String hairColor,
      String eyeShape,
      String eyeColor,
      String outfit,
      String facialHair,
      String necklace,
      String headpiece,
      String raceMark,
      String squadRobe,
      String hatColor,
      String hornColor
   ) {
      this(v, skinTone, hairStyle, hairColor, eyeShape, eyeColor, outfit, facialHair, necklace, headpiece, raceMark, squadRobe, hatColor, hornColor, false);
   }

   public CloverAppearance(
      int v,
      String skinTone,
      String hairStyle,
      String hairColor,
      String eyeShape,
      String eyeColor,
      String outfit,
      String facialHair,
      String necklace,
      String headpiece,
      String raceMark,
      String squadRobe
   ) {
      this(v, skinTone, hairStyle, hairColor, eyeShape, eyeColor, outfit, facialHair, necklace, headpiece, raceMark, squadRobe, "default", "default");
   }

   public CloverAppearance(
      int v,
      String skinTone,
      String hairStyle,
      String hairColor,
      String eyeShape,
      String eyeColor,
      String outfit,
      String facialHair,
      String necklace,
      String headpiece,
      String raceMark
   ) {
      this(v, skinTone, hairStyle, hairColor, eyeShape, eyeColor, outfit, facialHair, necklace, headpiece, raceMark, "none");
   }

   public CloverAppearance(
      int v,
      String skinTone,
      String hairStyle,
      String hairColor,
      String eyeShape,
      String eyeColor,
      String outfit,
      String facialHair,
      String necklace,
      String headpiece
   ) {
      this(v, skinTone, hairStyle, hairColor, eyeShape, eyeColor, outfit, facialHair, necklace, headpiece, "none");
   }

   public CloverAppearance(int v, String skinTone, String hairStyle, String hairColor, String eyeShape, String eyeColor, String outfit) {
      this(v, skinTone, hairStyle, hairColor, eyeShape, eyeColor, outfit, "none", "none", "none", "none");
   }

   private boolean headwearHidden() {
      return this.v <= 1 && this.headpiece.equals("none") && OutfitHeadwear.forOutfit(this.outfit) != null;
   }

   public CloverAppearance withShopCut() {
      return this.shopCut
         ? this
         : new CloverAppearance(
            this.v,
            this.skinTone,
            this.hairStyle,
            this.hairColor,
            this.eyeShape,
            this.eyeColor,
            this.outfit,
            this.facialHair,
            this.necklace,
            this.headpiece,
            this.raceMark,
            this.squadRobe,
            this.hatColor,
            this.hornColor,
            true
         );
   }

   private static String clean(@Nullable String id) {
      return id == null ? "" : (id.length() > 48 ? id.substring(0, 48) : id);
   }

   public static CloverAppearance of(int v, Map<String, String> choices) {
      return new CloverAppearance(
         v,
         choices.get("skinTone"),
         choices.get("hairStyle"),
         choices.get("hairColor"),
         choices.get("eyeShape"),
         choices.get("eyeColor"),
         choices.get("outfit"),
         choices.get("facialHair"),
         choices.get("necklace"),
         choices.get("headpiece"),
         choices.get("raceMark"),
         choices.get("squadRobe"),
         choices.get("hatColor"),
         choices.get("hornColor")
      );
   }

   @Nullable
   public String get(String fieldId) {
      return switch (fieldId) {
         case "skinTone" -> this.skinTone;
         case "hairStyle" -> this.hairStyle;
         case "hairColor" -> this.hairColor;
         case "eyeShape" -> this.eyeShape;
         case "eyeColor" -> this.eyeColor;
         case "outfit" -> this.outfit;
         case "facialHair" -> this.facialHair;
         case "necklace" -> this.necklace;
         case "headpiece" -> this.headpiece;
         case "raceMark" -> this.raceMark;
         case "squadRobe" -> this.squadRobe;
         case "hatColor" -> this.hatColor;
         case "hornColor" -> this.hornColor;
         default -> null;
      };
   }

   public Map<String, String> choices() {
      Map<String, String> out = new LinkedHashMap<>();

      for (String field : FIELD_IDS) {
         out.put(field, this.get(field));
      }

      return out;
   }

   public CloverAppearance with(String fieldId, String optionId) {
      Map<String, String> choices = this.choices();
      if (!choices.containsKey(fieldId)) {
         throw new IllegalArgumentException("No appearance field " + fieldId);
      } else {
         choices.put(fieldId, optionId);
         return of(this.v, choices);
      }
   }

   public CloverAppearance withVersion(int version) {
      return new CloverAppearance(
         version,
         this.skinTone,
         this.hairStyle,
         this.hairColor,
         this.eyeShape,
         this.eyeColor,
         this.outfit,
         this.facialHair,
         this.necklace,
         this.headpiece,
         this.raceMark,
         this.squadRobe,
         this.hatColor,
         this.hornColor
      );
   }
}
