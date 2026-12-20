package com.blockclover.quest.site;

import com.blockclover.registry.CloverAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

public final class DynamicEncounterSave {
   private static final Codec<DynamicEncounterRules.Open> OPEN = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(DynamicEncounterRules.Open::id),
            Codec.STRING.fieldOf("site").forGetter(DynamicEncounterRules.Open::site),
            Codec.INT.fieldOf("step").forGetter(DynamicEncounterRules.Open::step),
            Codec.INT.fieldOf("progress").forGetter(DynamicEncounterRules.Open::progress),
            Codec.INT.fieldOf("mask").forGetter(DynamicEncounterRules.Open::mask),
            Codec.INT.fieldOf("defeated").forGetter(DynamicEncounterRules.Open::defeated)
         )
         .apply(i, DynamicEncounterRules.Open::new)
   );
   public static final MapCodec<DynamicEncounterRules.Save> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.STRING.listOf().fieldOf("flags").forGetter(s -> s.flags().stream().sorted().toList()),
            OPEN.optionalFieldOf("open").forGetter(s -> Optional.ofNullable(s.open()))
         )
         .apply(i, (flags, open) -> new DynamicEncounterRules.Save(new HashSet<>(flags), open.filter(DynamicEncounterSave::known).orElse(null)))
   );

   private static boolean known(DynamicEncounterRules.Open open) {
      DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
      return roster.encounter(open.id()) != null && DynamicEncounterRules.findSite(roster, open.site()) != null;
   }

   private DynamicEncounterSave() {
   }

   public static DynamicEncounterRules.Save get(ServerPlayer player) {
      return (DynamicEncounterRules.Save)player.getData(CloverAttachments.DYNAMIC_ENCOUNTERS);
   }

   public static void set(ServerPlayer player, DynamicEncounterRules.Save save) {
      player.setData(CloverAttachments.DYNAMIC_ENCOUNTERS, save);
   }
}
