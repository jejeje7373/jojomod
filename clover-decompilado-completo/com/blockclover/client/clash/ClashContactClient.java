package com.blockclover.client.clash;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.vfx.CloverClashEffects;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.network.SpellContactPayload;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public final class ClashContactClient {
   private static final String HISS = "heath/heath_wall_hiss";
   private static final String CRACK = "heath/heath_wall_crack";
   private static final String SHATTER = "heath/heath_funeral_shell_break";
   private static final String SPLASH = "noelle/waterball_impact";
   private static final String ZAP = "luck/luck_u_orb_hit_last";
   private static final String WARD_CUT = "moves/asta_ward_cut";
   private static final String WARD_CUT_HEAVY = "moves/asta_ward_cut_heavy";
   private static final Map<String, SoundEvent> SOUNDS = new HashMap<>();
   private static final Set<SpellContactPayload> HEARD = new LinkedHashSet<>();

   private ClashContactClient() {
   }

   public static void onContact(SpellContactPayload c) {
      CloverClashEffects.accept(c);
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && Math.abs(level.getGameTime() - c.tick()) <= 10L && HEARD.add(c)) {
         if (HEARD.size() > 32) {
            HEARD.remove(HEARD.iterator().next());
         }

         String a = element(c.a());
         String b = element(c.b());
         boolean fire = a.equals("fire") || b.equals("fire");
         boolean water = a.equals("water") || b.equals("water");
         boolean ice = a.equals("ice") || b.equals("ice");
         switch (c.kind()) {
            case TIE:
               play(c, "heath/heath_wall_crack", 0.9F, 1.35F);
               if (fire) {
                  play(c, "heath/heath_wall_hiss", 0.8F, 1.0F);
               }
               break;
            case WIN:
               play(
                  c,
                  b.equals("ice") ? "heath/heath_funeral_shell_break" : (b.equals("water") ? "noelle/waterball_impact" : "heath/heath_wall_hiss"),
                  0.8F,
                  1.1F
               );
               if (ice && water) {
                  play(c, "heath/heath_wall_crack", 0.7F, 1.0F);
               }
               break;
            case BARRIER_HIT:
            case BARRIER_BREAK:
               boolean broke = c.kind() == SpellContactPayload.Kind.BARRIER_BREAK;
               if (fire && (water || ice)) {
                  play(c, "heath/heath_wall_hiss", broke ? 0.9F : 0.6F, 1.0F);
               } else if (ice && water) {
                  play(c, "heath/heath_wall_crack", broke ? 0.9F : 0.6F, 1.1F);
               }

               if (broke && b.equals("ice")) {
                  play(c, "heath/heath_funeral_shell_break", 0.9F, 0.9F);
               }
               break;
            case UNION:
               play(c, "luck/luck_u_orb_hit_last", 1.0F, 0.8F);
               break;
            case CUT:
            case ZONE_CUT:
               boolean heavy = c.kind() == SpellContactPayload.Kind.ZONE_CUT || CloverAntiMagicRules.heavy(c.a().move());
               play(c, heavy ? "moves/asta_ward_cut_heavy" : "moves/asta_ward_cut", heavy ? 0.9F : 0.8F, 1.0F);
               break;
            case BREACH:
               play(c, "heath/heath_wall_crack", 1.0F, 0.85F);
               break;
            case WAVE_TIE:
            case WAVE_WIN:
            case ZONE_HOLD:
            case MELT:
            case DOUSE:
            case SKIM:
               play(c, "heath/heath_wall_hiss", c.kind() == SpellContactPayload.Kind.ZONE_HOLD ? 0.6F : 0.9F, 1.0F);
         }
      }
   }

   private static String element(ClashContacts.Key key) {
      ClashTraits traits = ClashTraits.get();
      ClashTraits.Piece piece = traits.pieces().get(key.move());
      ClashTraits.Barrier barrier = traits.barriers().get(key.move());
      return piece != null ? piece.element() : (barrier != null ? barrier.element() : "");
   }

   private static void play(SpellContactPayload c, String sound, float volume, float pitch) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         level.playLocalSound(
            c.pos().x,
            c.pos().y,
            c.pos().z,
            SOUNDS.computeIfAbsent(sound, name -> SoundEvent.createVariableRangeEvent(BlockClover.id(name))),
            SoundSource.PLAYERS,
            volume,
            pitch,
            false
         );
      }
   }
}
