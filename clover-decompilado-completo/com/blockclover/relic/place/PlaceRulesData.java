package com.blockclover.relic.place;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;

public record PlaceRulesData(
   PlaceRulesData.Room room, PlaceRulesData.Glyph glyph, PlaceRulesData.Vault vault, PlaceRulesData.Oven oven, PlaceRulesData.Rope rope
) {
   public static final Codec<PlaceRulesData> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            PlaceRulesData.Room.CODEC.fieldOf("room").forGetter(PlaceRulesData::room),
            PlaceRulesData.Glyph.CODEC.fieldOf("glyph").forGetter(PlaceRulesData::glyph),
            PlaceRulesData.Vault.CODEC.fieldOf("vault").forGetter(PlaceRulesData::vault),
            PlaceRulesData.Oven.CODEC.fieldOf("oven").forGetter(PlaceRulesData::oven),
            PlaceRulesData.Rope.CODEC.fieldOf("rope").forGetter(PlaceRulesData::rope)
         )
         .apply(i, PlaceRulesData::new)
   );
   static final int MIN_WARN_TICKS = 5;

   List<String> problems() {
      ArrayList<String> p = new ArrayList<>();

      for (Record group : List.of(this.room, this.glyph, this.vault, this.oven, this.rope)) {
         for (RecordComponent c : group.getClass().getRecordComponents()) {
            try {
               int v = (Integer)c.getAccessor().invoke(group);
               if (v <= 0) {
                  p.add(c.getName() + " " + v + " is not above 0");
               }
            } catch (ReflectiveOperationException var9) {
               throw new IllegalStateException(var9);
            }
         }
      }

      if (this.glyph.glyphWarnTicks() < 5) {
         p.add("glyphWarnTicks " + this.glyph.glyphWarnTicks() + " is under the dodge floor 5");
      }

      if (this.oven.ovenWarnTicks() < 5) {
         p.add("ovenWarnTicks " + this.oven.ovenWarnTicks() + " is under the dodge floor 5");
      }

      if (this.oven.ovenWarnTicks() + this.oven.ovenBurnTicks() > this.oven.ovenCycleTicks()) {
         p.add("ovenWarnTicks + ovenBurnTicks exceed ovenCycleTicks");
      }

      if (this.oven.ovenConeDegrees() >= 360) {
         p.add("ovenConeDegrees " + this.oven.ovenConeDegrees() + " is not under 360");
      }

      return p;
   }

   public record Glyph(int glyphWarnTicks, int glyphRearmTicks, int glyphEmitterGapTicks, int glyphBoltDamage) {
      static final Codec<PlaceRulesData.Glyph> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("glyphWarnTicks").forGetter(PlaceRulesData.Glyph::glyphWarnTicks),
               Codec.INT.fieldOf("glyphRearmTicks").forGetter(PlaceRulesData.Glyph::glyphRearmTicks),
               Codec.INT.fieldOf("glyphEmitterGapTicks").forGetter(PlaceRulesData.Glyph::glyphEmitterGapTicks),
               Codec.INT.fieldOf("glyphBoltDamage").forGetter(PlaceRulesData.Glyph::glyphBoltDamage)
            )
            .apply(i, PlaceRulesData.Glyph::new)
      );
   }

   public record Oven(
      int ovenCycleTicks, int ovenWarnTicks, int ovenBurnTicks, int ovenConeBlocks, int ovenConeDegrees, int ovenDamage, int ovenDamageEveryTicks
   ) {
      static final Codec<PlaceRulesData.Oven> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("ovenCycleTicks").forGetter(PlaceRulesData.Oven::ovenCycleTicks),
               Codec.INT.fieldOf("ovenWarnTicks").forGetter(PlaceRulesData.Oven::ovenWarnTicks),
               Codec.INT.fieldOf("ovenBurnTicks").forGetter(PlaceRulesData.Oven::ovenBurnTicks),
               Codec.INT.fieldOf("ovenConeBlocks").forGetter(PlaceRulesData.Oven::ovenConeBlocks),
               Codec.INT.fieldOf("ovenConeDegrees").forGetter(PlaceRulesData.Oven::ovenConeDegrees),
               Codec.INT.fieldOf("ovenDamage").forGetter(PlaceRulesData.Oven::ovenDamage),
               Codec.INT.fieldOf("ovenDamageEveryTicks").forGetter(PlaceRulesData.Oven::ovenDamageEveryTicks)
            )
            .apply(i, PlaceRulesData.Oven::new)
      );
   }

   public record Room(int roomStallTicks, int leaveChannelTicks, int wakeDelayTicks) {
      static final Codec<PlaceRulesData.Room> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("roomStallTicks").forGetter(PlaceRulesData.Room::roomStallTicks),
               Codec.INT.fieldOf("leaveChannelTicks").forGetter(PlaceRulesData.Room::leaveChannelTicks),
               Codec.INT.fieldOf("wakeDelayTicks").forGetter(PlaceRulesData.Room::wakeDelayTicks)
            )
            .apply(i, PlaceRulesData.Room::new)
      );
   }

   public record Rope(int ropeRadius, int ropeGroundTicks, int ropeCooldownTicks) {
      static final Codec<PlaceRulesData.Rope> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("ropeRadius").forGetter(PlaceRulesData.Rope::ropeRadius),
               Codec.INT.fieldOf("ropeGroundTicks").forGetter(PlaceRulesData.Rope::ropeGroundTicks),
               Codec.INT.fieldOf("ropeCooldownTicks").forGetter(PlaceRulesData.Rope::ropeCooldownTicks)
            )
            .apply(i, PlaceRulesData.Rope::new)
      );
   }

   public record Vault(int vaultSecretLockoutMinutes, int pillarTurnTicks, int pillarHintAfter, int vowStreamTicks, int vowStreamRange) {
      static final Codec<PlaceRulesData.Vault> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("vaultSecretLockoutMinutes").forGetter(PlaceRulesData.Vault::vaultSecretLockoutMinutes),
               Codec.INT.fieldOf("pillarTurnTicks").forGetter(PlaceRulesData.Vault::pillarTurnTicks),
               Codec.INT.fieldOf("pillarHintAfter").forGetter(PlaceRulesData.Vault::pillarHintAfter),
               Codec.INT.fieldOf("vowStreamTicks").forGetter(PlaceRulesData.Vault::vowStreamTicks),
               Codec.INT.fieldOf("vowStreamRange").forGetter(PlaceRulesData.Vault::vowStreamRange)
            )
            .apply(i, PlaceRulesData.Vault::new)
      );

      public long secretLockoutMs() {
         return this.vaultSecretLockoutMinutes * 60000L;
      }
   }
}
