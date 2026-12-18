package com.blockclover.client.magic;

import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.motion.SekkeSkillMotion;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class ClientSekkeEffects {
   private static final LinkedHashMap<ClientSekkeEffects.Key, ClientSekkeEffects.History> CASTS = new LinkedHashMap<>();

   private ClientSekkeEffects() {
   }

   public static void receive(CloverSekkeEventPayload p) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && CloverSekkeKit.isPage(p.move())) {
         long now = level.getGameTime();
         CASTS.values().removeIf(hx -> hx.last + 120L < now);
         ClientSekkeEffects.Key key = new ClientSekkeEffects.Key(p.casterId(), p.start());
         ClientSekkeEffects.History h = CASTS.computeIfAbsent(key, unused -> new ClientSekkeEffects.History());
         if (!h.items.contains(p)) {
            h.items.add(p);
            h.last = Math.max(now, p.tick());

            while (CASTS.size() > 128) {
               CASTS.pollFirstEntry();
            }

            ClientTells.sekke(p);
            CloverSekkeAudio.accept(p);
         }
      }
   }

   public static List<CloverSekkeEventPayload> events(int casterId, long start) {
      ClientSekkeEffects.History h = CASTS.get(new ClientSekkeEffects.Key(casterId, start));
      return h == null ? List.of() : h.view;
   }

   public static double recoilBlendWeight(int casterId, long start, double age) {
      List<CloverSekkeEventPayload> list = events(casterId, start);
      if (list.isEmpty()) {
         return 0.0;
      } else {
         CloverSekkeEventPayload recoil = null;
         CloverSekkeEventPayload cancel = null;

         for (CloverSekkeEventPayload e : list) {
            if ("recoil".equals(e.event())) {
               recoil = e;
            } else if ("recoil_cancel".equals(e.event())) {
               cancel = e;
            }
         }

         if (recoil == null) {
            return 0.0;
         } else {
            double recoilStart = recoil.tick() - recoil.start();
            if (age < recoilStart) {
               return 0.0;
            } else {
               boolean cancelled = cancel != null && age >= cancel.tick() - cancel.start();
               double cancelAge = cancel != null ? cancel.tick() - cancel.start() : 0.0;
               double baked = 0.8;
               double total = baked;
               String wantCast = String.valueOf(CloverSkills.castId(start));

               for (SkillCueState cue : ClientSkills.cues(casterId)) {
                  if ("brass_recoil".equals(cue.kind()) && wantCast.equals(cue.text("castId", ""))) {
                     total = cue.number("total", baked);
                     break;
                  }
               }

               return SekkeSkillMotion.recoilBlendWeight(age, cancelled, cancelAge, total, baked);
            }
         }
      }
   }

   static void conceal(int owner) {
      CASTS.keySet().removeIf(key -> key.owner == owner);
   }

   public static void clear() {
      CASTS.clear();
   }

   private static final class History {
      final List<CloverSekkeEventPayload> items = new ArrayList<>();
      final List<CloverSekkeEventPayload> view = Collections.unmodifiableList(this.items);
      long last;
   }

   private record Key(int owner, long start) {
   }
}
