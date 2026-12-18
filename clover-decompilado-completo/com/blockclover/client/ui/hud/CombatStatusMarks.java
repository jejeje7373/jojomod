package com.blockclover.client.ui.hud;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.paint.CloverStatusIcons;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMagnaMarks;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.combat.CombatTable;
import com.blockclover.magic.AstaSkillRules;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.MarsSkillRules;
import com.blockclover.magic.RevchiSkillRules;
import com.blockclover.skill.SkillCueState;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import org.jspecify.annotations.Nullable;

public final class CombatStatusMarks {
   public static final int HEIGHT = 16;
   private static final int WIDTH = 13;
   private static final int STEP = 14;
   private static final int COLUMNS = 101;
   private static final int LOTUS_ROWS = 9;
   private static final int WATER_ROWS = 5;
   private static final int PLANT_ROWS = 12;
   private static final int BRONZE_ROWS = 8;
   private static final int ASTA_ROWS = 4;
   private static final int MINERAL_ROWS = 5;
   private static final int ICE_ROWS = 9;
   private static final int LUCK_ROWS = 7;
   private static final int REVCHI_ROWS = 7;
   private static final int METER_WIDTH = 38;
   private static final int PLANT_FIRST = 14;
   private static final int BRONZE_FIRST = 26;
   private static final int ASTA_FIRST = 34;
   private static final int MINERAL_FIRST = 38;
   private static final int ICE_FIRST = 43;
   private static final int LUCK_FIRST = 52;
   private static final int REVCHI_FIRST = 59;
   private static final int MAGNA_FIRST = 66;
   private static final int INK = 1314829;
   private static final int WHITE = 16774364;
   private static final int COLD_BODY = 9412786;
   private static final int COLD_LIT = 13228262;
   private static final int[] BAD_INSET = new int[]{1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1};
   private static final int STUD_SIZE = 11;
   private static final CloverTexelSurface.Text RATE_TEXT = CloverTexelSurface.Text.of("micro").colour(10940375).shadow(1518636);
   private static final CloverTexelSurface.Text MINERAL_TEXT = CloverTexelSurface.Text.of("micro").colour(14412020).shadow(2372681);
   public static final CombatStatusMarks.Row EMPTY = new CombatStatusMarks.Row(List.of(), -1, 0, "", List.of(), List.of(), null, 0);
   private static int[] lotusPixels;
   private static int[] waterPixels;
   private static int[] plantPixels;
   private static int[] bronzePixels;
   private static int[] astaPixels;
   private static int[] mineralPixels;
   private static int[] icePixels;
   private static int[] luckPixels;
   private static int[] revchiPixels;
   private static int[] magnaPixels;
   private static int revision;

   private CombatStatusMarks() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(
         AddClientReloadListenersEvent.class,
         e -> e.addListener(
            BlockClover.id("combat_status_icons"),
            (ResourceManagerReloadListener)resources -> {
               try {
                  lotusPixels = load(resources, "lotus", 9);
                  waterPixels = load(resources, "noelle", 5);
                  plantPixels = load(resources, "mimosa", 12);
                  bronzePixels = load(resources, "sekke", 8);
                  astaPixels = load(resources, "asta", 4);
                  mineralPixels = load(resources, "mars", 5);
                  icePixels = load(resources, "heath", 9);
                  luckPixels = load(resources, "luck", 7);
                  revchiPixels = load(resources, "revchi", 7);
                  magnaPixels = load(resources, "magna", 10);

                  for (Entry<String, int[]> atlas : Map.of(
                        "lotus",
                        lotusPixels,
                        "noelle",
                        waterPixels,
                        "mimosa",
                        plantPixels,
                        "sekke",
                        bronzePixels,
                        "asta",
                        astaPixels,
                        "mars",
                        mineralPixels,
                        "heath",
                        icePixels,
                        "luck",
                        luckPixels,
                        "revchi",
                        revchiPixels
                     )
                     .entrySet()) {
                     CloverStatusIcons.put(atlas.getKey(), atlas.getValue());
                  }

                  CloverStatusIcons.put("magna", magnaPixels);
                  revision++;
               } catch (IOException var3) {
                  throw new UncheckedIOException(var3);
               }
            }
         )
      );
   }

   private static int[] load(ResourceManager resources, String kit, int rows) throws IOException {
      int[] var12;
      try (InputStream stream = resources.open(BlockClover.id("textures/gui/" + kit + "_status.png"))) {
         NativeImage atlas = NativeImage.read(stream);

         try {
            if (atlas.getWidth() != 1313 || atlas.getHeight() != 2 * rows * 16) {
               throw new IOException("Invalid status atlas: " + kit);
            }

            int[] data = new int[atlas.getWidth() * atlas.getHeight()];

            for (int y = 0; y < atlas.getHeight(); y++) {
               for (int x = 0; x < atlas.getWidth(); x++) {
                  data[y * atlas.getWidth() + x] = atlas.getPixel(x, y);
               }
            }

            var12 = data;
         } catch (Throwable var10) {
            if (atlas != null) {
               try {
                  atlas.close();
               } catch (Throwable var9) {
                  var10.addSuppressed(var9);
               }
            }

            throw var10;
         }

         if (atlas != null) {
            atlas.close();
         }
      }

      return var12;
   }

   public static CombatStatusMarks.Row row(LivingEntity actor) {
      if (actor.isAlive() && luckPixels != null && revchiPixels != null && magnaPixels != null) {
         CloverLotusStatus s = CloverLotusStatus.of(actor);
         CloverNoelleStatus water = CloverNoelleStatus.of(actor);
         CloverMimosaStatus plant = CloverMimosaStatus.of(actor);
         CloverSekkeStatus bronze = CloverSekkeStatus.of(actor);
         CloverMarsStatus mineral = CloverMarsStatus.of(actor);
         CloverHeathStatus ice = CloverHeathStatus.of(actor);
         CloverLuckStatus luck = CloverLuckStatus.of(actor);
         CloverRevchiStatus revchi = CloverRevchiStatus.of(actor);
         CloverMagnaStatus magna = CloverMagnaStatus.of(actor);
         long now = actor.level().getGameTime();
         long reveal = ClientMimosaEffects.outlineUntil(actor.getId());
         LocalPlayer viewer = Minecraft.getInstance().player;
         int fractures = viewer == null ? 0 : CloverDemonSlayerRpg.fractures(viewer, actor);
         boolean strained = viewer != null && viewer == actor && CloverDemonSlayerRpg.active(viewer);
         long exhaustedUntil = viewer != null && viewer == actor && CloverMana.of(viewer).exhausted() ? CloverMana.of(viewer).exhaustedUntil() : 0L;
         if (magna.equals(CloverMagnaStatus.NONE)
            && exhaustedUntil == 0L
            && s == CloverLotusStatus.NONE
            && water == CloverNoelleStatus.NONE
            && plant == CloverMimosaStatus.NONE
            && bronze.equals(CloverSekkeStatus.NONE)
            && mineral.equals(CloverMarsStatus.NONE)
            && ice.equals(CloverHeathStatus.NONE)
            && luck.equals(CloverLuckStatus.NONE)
            && revchi.equals(CloverRevchiStatus.NONE)
            && reveal == 0L
            && fractures == 0
            && !strained) {
            return EMPTY;
         } else {
            ArrayList<Integer> cells = new ArrayList<>(4);
            ArrayList<CombatStatusMarks.RimCue> cues = new ArrayList<>(2);
            CombatStatusMarks.SpentRend spentRend = null;
            if (s.cloakUntil() > now) {
               add(cells, 7, s.cloakUntil() - now, 74, now);
            } else if (s.revealedUntil() > now) {
               add(cells, 8, s.revealedUntil() - now, 100, now);
            }

            if (s.bindUntil() > now) {
               add(cells, 5, s.bindUntil() - now, 40, now);
            } else if (s.immuneUntil() > now) {
               add(cells, 6, s.immuneUntil() - now, 40, now);
            }

            if (s.slowUntil() > now) {
               add(cells, 4, s.slowUntil() - now, Math.max(1, s.slowTicks()), now);
            }

            if (s.stacks() > 0 || s.inside()) {
               int decay = s.exposureDecay() > 0 ? s.exposureDecay() : 40;
               add(cells, Math.clamp((long)s.stacks(), 0, 3), s.exposureNext() - now, s.inside() ? 15 : decay, now);
            }

            int shieldFill = -1;
            if (water != CloverNoelleStatus.NONE) {
               CloverNoelleKit.Page shield = CloverNoelleKit.page("noelle_water_shield");
               if (water.shieldUntil() > now && water.shieldPool() > 0.0F) {
                  add(cells, 9, water.shieldUntil() - now, shield.ally().ticks(), now);
                  shieldFill = Math.clamp((long)Math.round(36.0F * water.shieldPool() / Math.max(0.001F, water.shieldMax())), 1, 36);
               }

               if (water.soaked()) {
                  int duration = CloverNoelleKit.soak().ticks();
                  long remaining = water.soakUntil() > now ? water.soakUntil() - now : duration;
                  add(cells, 10, remaining, duration, now);
               }

               if (water.drownUntil() > now) {
                  add(cells, 11, water.drownUntil() - now, shield.drown().ticks(), now);
               } else if (water.immuneUntil() > now) {
                  add(cells, 12, water.immuneUntil() - now, CloverNoelleKit.bind().immune(), now);
               }

               if (water.slowed()) {
                  add(cells, 13, water.slowUntil() - now, shield.drown().ticks(), now);
               }
            }

            int nestHp = water.nestUntil() > now ? water.nestHp() : 0;
            if (plant.healingUntil() > now) {
               add(cells, 14, plant.healingUntil() - now, 80, now);
            }

            if (plant.regenerating()) {
               add(cells, 15, 1L, 1, now);
            }

            if (plant.sheltered()) {
               add(cells, 16, plant.shieldPercent(), 100, now);
            }

            if (plant.worn()) {
               add(cells, 17, 1L, 1, now);
            }

            if (plant.underFireUntil() > now) {
               add(cells, 18, plant.underFireUntil() - now, 100, now);
            }

            if (plant.boundUntil() > now) {
               add(cells, 19, plant.boundUntil() - now, 40, now);
            } else if (plant.immuneUntil() > now) {
               add(cells, 23, plant.immuneUntil() - now, CloverMimosaKit.page("mimosa_flower_of_truth").immune(), now);
            }

            if (plant.weakenUntil() > now) {
               add(cells, 20, plant.weakenUntil() - now, 200, now);
            }

            if (plant.markUntil() > now) {
               add(cells, 21, plant.markUntil() - now, 100, now);
            }

            if (reveal > now) {
               add(cells, 22, reveal - now, 100, now);
            }

            if (plant.slowUntil() > now) {
               add(cells, 24, plant.slowUntil() - now, 30, now);
            }

            String venomRate = "";
            if (bronze.ward() > 0.0F && bronze.wardUntil() > now) {
               add(
                  cells,
                  28,
                  Math.round(bronze.ward() * 100.0F),
                  (int)Math.round(CloverSekkeKit.page("sekke_magnum_cannonball").ward().hitPoints() * 100.0),
                  now
               );
            }

            if (bronze.cuffUntil() > now) {
               add(cells, 32, bronze.cuffUntil() - now, Math.max(1, bronze.cuffSpan()), now);
            }

            if (bronze.gloveUntil() > now) {
               add(cells, 33, bronze.gloveUntil() - now, Math.max(1, bronze.gloveSpan()), now);
            }

            if (fractures > 0) {
               int span = Math.max(1, CloverDemonSlayerRpg.fractureSpan(viewer, actor));
               int rem = CloverDemonSlayerRpg.fractureTicks(viewer, actor);
               int idx = cells.size();
               boolean blink = add(cells, 34 + fractures - 1, rem, span, now);
               CombatStatusMarks.RimCue fractureCue = astaFractureCue(ClientSkills.cues(viewer.getId()), actor.getId(), now, rem, span, idx, blink);
               if (fractureCue != null) {
                  cues.add(fractureCue);
               }
            }

            if (strained) {
               add(cells, 37, 1L, 1, now);
            }

            int venomStacks = 0;
            long until = 0L;
            int venomSpan = CloverSekkeKit.page("sekke_poison_lizard").venom().ticks();
            double damage = 0.0;

            for (CloverSekkeStatus.Venom poison : bronze.venom()) {
               if (poison.until() > now && viewer != null && (viewer == actor || poison.source() == viewer.getId())) {
                  venomStacks += poison.stacks();
                  int ps = poison.span() > 0 ? poison.span() : CloverSekkeKit.page("sekke_poison_lizard").venom().ticks();
                  if (poison.until() > until) {
                     until = poison.until();
                     venomSpan = ps;
                  } else if (poison.until() == until) {
                     venomSpan = Math.max(venomSpan, ps);
                  }

                  damage += poison.perSecond();
               }
            }

            if (venomStacks > 0) {
               add(cells, 26 + Math.min(venomStacks, 2) - 1, until - now, Math.max(1, venomSpan), now);
               if (viewer == actor) {
                  venomRate = Component.translatable("blockclover.status.sekke.rate", new Object[]{NumberFormat.getNumberInstance().format(damage)})
                     .getString();
               }
            }

            if (viewer != null) {
               addOwnerMark(cells, bronze.nickMarks(), 29, viewer.getId(), now);
            }

            ArrayList<String> lines = new ArrayList<>(2);
            if (!mineral.equals(CloverMarsStatus.NONE)) {
               if (viewer == actor && mineral.guarding()) {
                  lines.add(Component.translatable("blockclover.status.mars.guard").getString());
               }

               if (mineral.facets() > 0 && mineral.facetEnd() > now) {
                  int count = Math.min(3, mineral.facets());
                  int expire = Math.max(1, CloverMarsKit.DATA.facets().expire());
                  int facetIdx = cells.size();
                  add(cells, 38 + count - 1, mineral.facetEnd() - now, expire, now);
                  if (viewer == actor) {
                     SkillCueState cutCue = latestCue(ClientSkills.cues(actor.getId()), "ceaseless_blades", actor.getId(), now);
                     double flash = cutCue == null ? 0.0 : Math.clamp(1.0 - (double)(now - cutCue.from()) / Math.max(1, cutCue.ticks()), 0.0, 1.0);
                     if (flash > 0.0) {
                        cues.add(new CombatStatusMarks.RimCue(facetIdx, CombatStatusMarks.RimKind.FLASH, 1.0, flash, 0.0, false, 0, 0));
                     }
                  }
               }

               boolean mounted = mineral.titanEnd() > now;
               if (mounted || mineral.armorEnd() > now) {
                  CloverMarsKit.Page mode = CloverMarsKit.page(mounted ? "mars_heavy_armored_titan" : "mars_nemean_armor");
                  float integrity = mounted ? mineral.titanHp() : mineral.armorHp();
                  long end = mounted ? mineral.titanEnd() : mineral.armorEnd();
                  int maxHp = mounted ? mode.hp() : (int)Math.round(MarsSkillRules.armorIntegrity((double)mode.hp(), ClientSkills.ofPlayer(actor.getId())));
                  add(cells, 41, Math.round(integrity * 100.0F), Math.max(1, maxHp) * 100, now);
                  if (viewer == actor) {
                     lines.add(
                        Component.translatable(
                              mounted ? "blockclover.status.mars.titan" : "blockclover.status.mars.armor",
                              new Object[]{Math.round(integrity), maxHp, (end - now + 19L) / 20L}
                           )
                           .getString()
                     );
                  }
               }

               if (viewer == actor && mineral.swordNext() >= 0 && mineral.swordEnd() > now) {
                  MutableComponent next = Component.translatable("blockclover.status.mars.slice." + mineral.swordNext());
                  lines.add(Component.translatable("blockclover.status.mars.swing", new Object[]{next, (mineral.swordEnd() - now + 19L) / 20L}).getString());
               } else if (viewer == actor && mounted && mineral.titanNext() >= 0) {
                  lines.add(Component.translatable("blockclover.status.mars.punch." + mineral.titanNext()).getString());
               }

               if (viewer != actor && mineral.focusId() >= 0) {
                  Entity focus = actor.level().getEntity(mineral.focusId());
                  if (focus != null) {
                     lines.add(
                        Component.translatable(
                              "blockclover.status.mars.focus",
                              new Object[]{
                                 focus == viewer ? Component.translatable("blockclover.status.mars.you") : focus.getName(), Math.round(mineral.focusThreat())
                              }
                           )
                           .getString()
                     );
                  }
               }
            }

            if (!ice.equals(CloverHeathStatus.NONE)) {
               CloverHeathGeometry.Counter counter = CloverHeathGeometry.DATA.counter();
               if (ice.frost() > 0 && ice.frostEnd() > now) {
                  add(cells, 43 + Math.min(3, ice.frost()) - 1, ice.frostEnd() - now, Math.max(1, ice.frostDuration()), now);
               }

               if (ice.frozenEnd() > now) {
                  add(cells, 46, ice.frozenEnd() - now, CloverHeathKit.DATA.freeze().ticks(), now);
               } else if (ice.thawEnd() > now) {
                  add(cells, 47, ice.thawEnd() - now, CloverHeathKit.DATA.freeze().immune(), now);
               }

               if (ice.funeralEnd() > now) {
                  int shards = counter.shards(ice.charge());
                  int mantle = shards == 0 ? 0 : (shards == counter.max() ? 2 : 1);
                  add(cells, 48 + mantle, ice.funeralEnd() - now, counter.release() - counter.open(), now);
                  if (viewer == actor) {
                     NumberFormat format = NumberFormat.getNumberInstance();
                     format.setMaximumFractionDigits(1);
                     String charge = format.format((double)ice.charge());
                     lines.add(
                        (shards == 0
                              ? Component.translatable("blockclover.status.heath.arm", new Object[]{charge, format.format(counter.threshold())})
                              : Component.translatable("blockclover.status.heath.armed", new Object[]{shards, charge}))
                           .getString()
                     );
                  }
               }

               if (ice.stunEnd() > now) {
                  add(cells, 51, ice.stunEnd() - now, Math.max(1, ice.stunDuration()), now);
               }
            }

            if (!luck.equals(CloverLuckStatus.NONE)) {
               if (luck.boots()) {
                  add(cells, 52, 1L, 1, now);
               }

               if (luck.gloves()) {
                  add(cells, 53, 1L, 1, now);
               }

               int staticStacks = Math.clamp((long)luck.staticStacks(), 0, CloverLuckKit.DATA.staticRule().cap());
               if (staticStacks > 0 && luck.staticUntil() > now) {
                  add(cells, 53 + staticStacks, luck.staticUntil() - now, CloverLuckKit.DATA.staticRule().durationTicks(), now);
               }

               if (luck.flickerUntil() > now) {
                  add(cells, 57, luck.flickerUntil() - now, CloverLuckKit.page("luck_mana_sense_flicker").windowTicks(), now);
               }

               if (luck.shockedUntil() > now) {
                  add(cells, 58, luck.shockedUntil() - now, CloverLuckKit.DATA.shocked().durationTicks(), now);
               }

               if (viewer == actor) {
                  if (luck.fullCharge()) {
                     lines.add(Component.translatable("blockclover.status.luck.full_charge", new Object[]{staticStacks}).getString());
                  } else if (luck.boots()) {
                     lines.add(Component.translatable("blockclover.status.luck.boots").getString());
                  } else if (luck.gloves()) {
                     lines.add(Component.translatable("blockclover.status.luck.gloves").getString());
                  }

                  if (luck.guarding()) {
                     lines.add(Component.translatable("blockclover.status.luck.guard").getString());
                  }

                  if (luck.flickerUntil() > now) {
                     lines.add(Component.translatable("blockclover.status.luck.flicker").getString());
                  }

                  if (luck.whiffUntil() > now) {
                     lines.add(Component.translatable("blockclover.status.luck.whiff").getString());
                  }

                  if (luck.shockedUntil() > now) {
                     lines.add(Component.translatable("blockclover.status.luck.shocked", new Object[]{(luck.shockedUntil() - now + 19L) / 20L}).getString());
                  }
               }
            }

            if (!revchi.equals(CloverRevchiStatus.NONE)) {
               if (revchi.boundUntil() > now) {
                  int bindDur = revchi.bindDuration() > 0 ? revchi.bindDuration() : CloverRevchiKit.DATA.bind().ticks();
                  add(cells, 59, revchi.boundUntil() - now, Math.max(1, bindDur), now);
                  if (viewer == actor && revchi.chainHp() > 0.0F) {
                     lines.add(Component.translatable("blockclover.status.revchi.chain_bound", new Object[]{Math.round(revchi.chainHp())}).getString());
                  }
               } else if (revchi.immuneUntil() > now) {
                  add(cells, 60, revchi.immuneUntil() - now, CloverRevchiKit.DATA.bind().immune(), now);
               }

               if (revchi.manaSealUntil() > now) {
                  add(cells, 61, revchi.manaSealUntil() - now, Math.max(1, revchi.manaSealDuration()), now);
                  if (viewer == actor) {
                     lines.add(
                        Component.translatable("blockclover.status.revchi.mana_sealed", new Object[]{(revchi.manaSealUntil() - now + 19L) / 20L}).getString()
                     );
                  }
               }

               if (revchi.rendStacks() > 0 && revchi.rendUntil() > now) {
                  int stacks = Math.clamp((long)revchi.rendStacks(), 1, CloverRevchiKit.DATA.rend().maxStacks());
                  int rendIdx = cells.size();
                  add(cells, 61 + stacks, revchi.rendUntil() - now, CloverRevchiKit.DATA.rend().ticks(), now);
                  SkillCueState lastAccount = latestPublicCue(actor, "last_account", now);
                  if (lastAccount != null) {
                     int age = RevchiSkillRules.spentRendHudAge(lastAccount.from(), now);
                     if (age >= 0) {
                        spentRend = new CombatStatusMarks.SpentRend(rendIdx, stacks, age);
                     }
                  }
               }

               if (revchi.manaReadUntil() > now) {
                  int baseRead = CloverRevchiKit.DATA.manaRead().ticks();
                  int readDur = revchi.manaReadDuration() > 0 ? revchi.manaReadDuration() : baseRead;
                  int readIdx = cells.size();
                  boolean blink = add(cells, 65, revchi.manaReadUntil() - now, Math.max(1, readDur), now);
                  if (revchi.manaReadStart() > 0L) {
                     RevchiSkillRules.ReadExtendCue ext = RevchiSkillRules.readExtensionCue(baseRead, readDur, now - revchi.manaReadStart());
                     if (ext != null) {
                        double left = Math.clamp((double)(revchi.manaReadUntil() - now) / Math.max(1, readDur), 0.0, 1.0);
                        cues.add(new CombatStatusMarks.RimCue(readIdx, CombatStatusMarks.RimKind.EXTEND, left, ext.k(), ext.gain(), blink, 15267583, 8173823));
                     }
                  }

                  if (revchi.readManaMax() > 0) {
                     int pct = Math.clamp((long)Math.round(100.0F * revchi.readMana() / revchi.readManaMax()), 0, 100);
                     lines.add(
                        Component.translatable("blockclover.status.revchi.mana_read", new Object[]{revchi.readMana(), revchi.readManaMax(), pct}).getString()
                     );
                  }
               }
            }

            CloverMagnaMarks.Spans spans = new CloverMagnaMarks.Spans(
               CloverMagnaKit.burn().ticks(),
               CloverMagnaKit.page("magna_prison_kill_buckshot").ticks(),
               CombatTable.get().bind().immune(),
               CloverMagnaKit.slow().reset(),
               (int)Math.round(CloverStats.table().exhaustion().lockoutSeconds() * 20.0)
            );

            for (CloverMagnaMarks.Mark mark : CloverMagnaMarks.of(magna, exhaustedUntil, now, spans)) {
               add(cells, 66 + mark.row(), mark.left(), mark.span(), now);
            }

            return cells.isEmpty() && nestHp == 0 && lines.isEmpty()
               ? EMPTY
               : new CombatStatusMarks.Row(List.copyOf(cells), shieldFill, nestHp, venomRate, List.copyOf(lines), List.copyOf(cues), spentRend, revision);
         }
      } else {
         return EMPTY;
      }
   }

   @Nullable
   private static SkillCueState latestCue(List<SkillCueState> cues, String kind, int targetId, long now) {
      SkillCueState best = null;

      for (SkillCueState cue : cues) {
         if (kind.equals(cue.kind()) && cue.id() == targetId && cue.activeAt(now) && (best == null || cue.from() >= best.from())) {
            best = cue;
         }
      }

      return best;
   }

   @Nullable
   private static SkillCueState latestPublicCue(LivingEntity target, String kind, long now) {
      SkillCueState best = null;

      for (Player player : target.level().players()) {
         SkillCueState hit = latestCue(ClientSkills.cues(player.getId()), kind, target.getId(), now);
         if (hit != null && (best == null || hit.from() >= best.from())) {
            best = hit;
         }
      }

      return best;
   }

   @Nullable
   static CombatStatusMarks.RimCue astaFractureCue(List<SkillCueState> cues, int targetId, long now, int remaining, int span, int cellIndex, boolean blink) {
      SkillCueState best = null;
      double bestK = 0.0;
      CombatStatusMarks.RimKind bestKind = null;
      int bestBonus = 0;

      for (SkillCueState cue : cues) {
         if (cue.id() == targetId) {
            String k = cue.kind();
            switch (k) {
               case "stubborn_mark":
                  CombatStatusMarks.RimKind kind = CombatStatusMarks.RimKind.EXTEND;
                  int bonus = 24;
                  double kx = AstaSkillRules.hudK(cue.from(), 8.0, now);
                  if (Double.isFinite(kx) && kx > 0.0 && (best == null || cue.from() >= best.from())) {
                     best = cue;
                     bestK = kx;
                     bestKind = kind;
                     bestBonus = bonus;
                  }
            }
         }
      }

      if (best != null && bestKind != null) {
         double left = Math.clamp((double)remaining / Math.max(1, span), 0.0, 1.0);
         double gain = (double)bestBonus / Math.max(1, span);
         return new CombatStatusMarks.RimCue(cellIndex, bestKind, left, bestK, gain, blink, 16745078, 13052481);
      } else {
         return null;
      }
   }

   private static void addOwnerMark(List<Integer> cells, List<CloverSekkeStatus.Mark> marks, int glyph, int viewerId, long now) {
      CloverSekkeStatus.Mark best = null;

      for (CloverSekkeStatus.Mark m : marks) {
         if (m.owner() == viewerId && m.until() > now && (best == null || m.until() > best.until())) {
            best = m;
         }
      }

      if (best != null) {
         add(cells, glyph, best.until() - now, Math.max(1, best.span()), now);
      }
   }

   public static List<Integer> magnaRows(CombatStatusMarks.Row row) {
      return row.cells().stream().filter(c -> c >= 13332).map(c -> c / 101 / 2 - 66).toList();
   }

   private static boolean add(List<Integer> out, int glyph, long remaining, int duration, long now) {
      int timer = Math.clamp(Math.round(100.0 * remaining / Math.max(1, duration)), 0, 100);
      boolean blink = timer < 20 && now * 2L / 5L % 2L == 0L;
      out.add((glyph * 2 + (blink ? 1 : 0)) * 101 + timer);
      return blink;
   }

   public static void paint(CloverTexelSurface dst, CombatStatusMarks.Row row, int x, int y) {
      int left = x;

      for (int cell : row.cells()) {
         int[] pixels = lotusPixels;
         if (cell >= 13332) {
            pixels = magnaPixels;
            cell -= 13332;
         } else if (cell >= 11918) {
            pixels = revchiPixels;
            cell -= 11918;
         } else if (cell >= 10504) {
            pixels = luckPixels;
            cell -= 10504;
         } else if (cell >= 8686) {
            pixels = icePixels;
            cell -= 8686;
         } else if (cell >= 7676) {
            pixels = mineralPixels;
            cell -= 7676;
         } else if (cell >= 6868) {
            pixels = astaPixels;
            cell -= 6868;
         } else if (cell >= 5252) {
            pixels = bronzePixels;
            cell -= 5252;
         } else if (cell >= 2828) {
            pixels = plantPixels;
            cell -= 2828;
         } else if (cell >= 1818) {
            pixels = waterPixels;
            cell -= 1818;
         }

         stampCell(dst, pixels, cell, x, y);
         x += 14;
      }

      for (CombatStatusMarks.RimCue cue : row.cues()) {
         paintRimCue(dst, left + cue.cellIndex() * 14, y, cue);
      }

      if (row.spentRend() != null) {
         paintSpentRend(dst, left + row.spentRend().cellIndex() * 14, y, row.spentRend().stacks(), row.spentRend().age());
      }

      int barY = y + (row.cells().isEmpty() ? 0 : 16);
      if (!row.venomRate().isEmpty()) {
         dst.type(row.venomRate(), x + 1, y + 4, RATE_TEXT);
      }

      if (row.shieldFill() >= 0) {
         meter(dst, left, barY, row.shieldFill(), 0);
         barY += 5;
      }

      if (row.nestHp() > 0) {
         int maximum = CloverNoelleKit.page("noelle_sea_dragons_nest").hitPoints();
         meter(dst, left, barY, Math.round(36.0F * row.nestHp() / maximum), maximum);
         barY += 5;
      }

      for (String line : row.mineral()) {
         dst.type(line, left, barY, MINERAL_TEXT);
         barY += 8;
      }
   }

   private static void stampCell(CloverTexelSurface dst, @Nullable int[] pixels, int cell, int x, int y) {
      if (pixels != null) {
         int u = cell % 101 * 13;
         int v = cell / 101 * 16;

         for (int yy = 0; yy < 16; yy++) {
            int src = (v + yy) * 13 * 101 + u;

            for (int xx = 0; xx < 13; xx++) {
               int pixel = pixels[src + xx];
               if (pixel != 0 && dst.inside(x + xx, y + yy)) {
                  dst.data[(y + yy) * dst.w + x + xx] = pixel;
               }
            }
         }
      }
   }

   private static boolean inBadFrame(int i, int j) {
      return j >= 0 && j < 11 && i >= BAD_INSET[j] && i < 11 - BAD_INSET[j];
   }

   static void paintRimCue(CloverTexelSurface dst, int x, int y, CombatStatusMarks.RimCue cue) {
      if (!(cue.k() <= 0.0)) {
         if (cue.kind() == CombatStatusMarks.RimKind.FLASH) {
            paintFlash(dst, x, y, 0.65 * cue.k());
         } else {
            double lead = cue.left() - Math.max(0.06, cue.gain());

            for (int j = 0; j < 11; j++) {
               for (int i = 0; i < 11; i++) {
                  if (inBadFrame(i, j) && (!inBadFrame(i - 1, j) || !inBadFrame(i + 1, j) || !inBadFrame(i, j - 1) || !inBadFrame(i, j + 1))) {
                     double u = (Math.atan2(i - 5, 5 - j) / (Math.PI * 2) + 1.0) % 1.0;
                     if (!(u >= cue.left())) {
                        boolean lit = i + j < 10;
                        int tone = cue.blink() ? 16774364 : (lit ? cue.lit() : cue.hot());
                        int colour;
                        if (u >= lead) {
                           colour = 16774364;
                        } else if (cue.kind() == CombatStatusMarks.RimKind.PAUSE) {
                           colour = CloverTexelSurface.mix(tone, lit ? 13228262 : 9412786, Math.min(1.0, cue.k() * 7.0));
                        } else {
                           colour = CloverTexelSurface.mix(tone, 16774364, 0.45 * cue.k());
                        }

                        dst.px(x + i + 1, y + j + 1, colour);
                     }
                  }
               }
            }
         }
      }
   }

   private static void paintFlash(CloverTexelSurface dst, int x, int y, double flash) {
      if (!(flash <= 0.0)) {
         for (int yy = 0; yy < 16; yy++) {
            for (int xx = 0; xx < 13; xx++) {
               int px = x + xx;
               int py = y + yy;
               if (dst.inside(px, py)) {
                  int argb = dst.data[py * dst.w + px];
                  if (argb != 0 && (argb & 16777215) != 1314829) {
                     dst.data[py * dst.w + px] = 0xFF000000 | CloverTexelSurface.mix(argb & 16777215, 16774364, flash);
                  }
               }
            }
         }
      }
   }

   static void paintSpentRend(CloverTexelSurface dst, int cellX, int cellY, int stacks, int age) {
      if (age >= 0 && age < 7) {
         int px = cellX + 1 + stacks * 4 + (int)Math.round(age * 0.67);
         int py = cellY + 13 + (int)Math.round(age * 0.36);
         dst.rect(px - 1, py - 1, 5, 4, 2624530);
         dst.hline(px, py, 3, age < 3 ? 16774364 : 16754332);
         dst.hline(px, py + 1, 3, 14170182);
      }
   }

   private static void meter(CloverTexelSurface dst, int x, int y, int fill, int cells) {
      dst.rect(x, y, 38, 4, 1321796);
      dst.rect(x + 1, y + 1, 36, 2, 2839408);
      dst.hline(x + 1, y + 1, fill, cells == 0 ? 11004154 : 12379871);
      dst.hline(x + 1, y + 2, fill, 4365006);

      for (int i = 1; i < cells; i++) {
         dst.rect(x + Math.round(36.0F * i / cells), y + 1, 1, 2, 5590592);
      }
   }

   public static CloverTexelSurface under(CloverTexelSurface bar, CombatStatusMarks.Row row) {
      if (row.height() == 0) {
         return bar;
      } else {
         int width = Math.max(bar.w, row.width());
         CloverTexelSurface surface = new CloverTexelSurface(width, bar.h + row.height());

         for (int y = 0; y < bar.h; y++) {
            System.arraycopy(bar.data, y * bar.w, surface.data, y * width, bar.w);
         }

         paint(surface, row, (width - row.width()) / 2, bar.h);
         return surface;
      }
   }

   public record RimCue(int cellIndex, CombatStatusMarks.RimKind kind, double left, double k, double gain, boolean blink, int lit, int hot) {
   }

   public static enum RimKind {
      EXTEND,
      PAUSE,
      FLASH;
   }

   public record Row(
      List<Integer> cells,
      int shieldFill,
      int nestHp,
      String venomRate,
      List<String> mineral,
      List<CombatStatusMarks.RimCue> cues,
      @Nullable CombatStatusMarks.SpentRend spentRend,
      int revision
   ) {
      public Row(List<Integer> cells, int shieldFill, int nestHp, String venomRate, List<String> mineral, int revision) {
         this(cells, shieldFill, nestHp, venomRate, mineral, List.of(), null, revision);
      }

      public int width() {
         int icons = Math.max(0, this.cells.size() * 14 - 1);
         int width = Math.max(
            icons + (this.venomRate.isEmpty() ? 0 : 2 + CloverTexelSurface.measure(this.venomRate, CombatStatusMarks.RATE_TEXT)), this.meters() > 0 ? 38 : 0
         );
         if (this.spentRend != null) {
            int sx = this.spentRend.cellIndex() * 14 + 1 + this.spentRend.stacks() * 4 + (int)Math.round(this.spentRend.age() * 0.67) + 4;
            width = Math.max(width, sx);
         }

         for (String line : this.mineral) {
            width = Math.max(width, CloverTexelSurface.measure(line, CombatStatusMarks.MINERAL_TEXT) + 1);
         }

         return width;
      }

      public int height() {
         int iconH = this.cells.isEmpty() ? 0 : 16;
         if (this.spentRend != null && this.meters() == 0 && this.mineral.isEmpty()) {
            iconH = Math.max(iconH, 13 + (int)Math.round(this.spentRend.age() * 0.36) + 3);
         }

         return iconH + 5 * this.meters() + 8 * this.mineral.size();
      }

      private int meters() {
         return (this.shieldFill >= 0 ? 1 : 0) + (this.nestHp > 0 ? 1 : 0);
      }
   }

   public record SpentRend(int cellIndex, int stacks, int age) {
   }
}
