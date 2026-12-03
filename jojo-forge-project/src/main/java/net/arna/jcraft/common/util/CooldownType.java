package net.arna.jcraft.common.util;

import com.mojang.serialization.Codec;

public enum CooldownType {
   STAND_LIGHT,
   STAND_HEAVY,
   STAND_BARRAGE(true),
   STAND_SP1,
   STAND_SP2,
   STAND_SP3,
   STAND_ULTIMATE(CooldownType.Category.STAND, true, true),
   STAND_TOSS,
   LIGHT(CooldownType.Category.SPEC),
   HEAVY(CooldownType.Category.SPEC),
   BARRAGE(CooldownType.Category.SPEC, true),
   SPECIAL1(CooldownType.Category.SPEC),
   SPECIAL2(CooldownType.Category.SPEC),
   SPECIAL3(CooldownType.Category.SPEC),
   ULTIMATE(CooldownType.Category.SPEC, true, true),
   UTILITY(CooldownType.Category.UNIVERSAL),
   COMBO_BREAKER(CooldownType.Category.UNIVERSAL, 1200, true, true),
   COOLDOWN_CANCEL(CooldownType.Category.UNIVERSAL, 900, true, true),
   DASH(CooldownType.Category.UNIVERSAL, 40, true, true);

   public static final Codec<CooldownType> CODEC = JCodecUtils.createEnumCodec(CooldownType.class);
   private final CooldownType.Category category;
   private final int duration;
   private final boolean nonResettable;
   private final boolean overrideNoCooldowns;

   private CooldownType() {
      this(-1);
   }

   private CooldownType(int duration) {
      this(duration, false);
   }

   private CooldownType(CooldownType.Category category) {
      this(category, -1, false, false);
   }

   private CooldownType(boolean nonResettable) {
      this(-1, nonResettable);
   }

   private CooldownType(CooldownType.Category category, boolean nonResettable) {
      this(category, -1, nonResettable, false);
   }

   private CooldownType(int duration, boolean nonResettable) {
      this(CooldownType.Category.STAND, duration, nonResettable, false);
   }

   private CooldownType(CooldownType.Category category, boolean nonResettable, boolean overrideNoCooldowns) {
      this(category, -1, nonResettable, overrideNoCooldowns);
   }

   private CooldownType(CooldownType.Category category, int duration, boolean nonResettable, boolean overrideNoCooldowns) {
      this.category = category;
      this.duration = duration;
      this.nonResettable = nonResettable;
      this.overrideNoCooldowns = overrideNoCooldowns;
   }

   public CooldownType.Category getCategory() {
      return this.category;
   }

   public int getDuration() {
      return this.duration;
   }

   public boolean isNonResettable() {
      return this.nonResettable;
   }

   public boolean isOverrideNoCooldowns() {
      return this.overrideNoCooldowns;
   }

   public static enum Category {
      STAND,
      SPEC,
      UNIVERSAL;
   }
}
