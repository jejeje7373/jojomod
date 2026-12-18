package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.magic.vfx.CloverYunoCrescentSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.client.ui.battle.MoveCooldownRules;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class YunoCrescentScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String CRESCENT = "yuno_crescent_kamaitachi";
   private static final String M5 = "prelude/m5";
   private static final String M6 = "prelude/m6";
   private static final int SITE = 2840;
   private final Map<String, Mob> husks = new HashMap<>();
   private final List<long[]> hits = new CopyOnWriteArrayList<>();
   private final List<String> heard = new CopyOnWriteArrayList<>();
   private final Map<SoundSource, Double> volumes = new HashMap<>();
   private Vec3 origin;
   private long start = -1L;
   private int level;
   private boolean m5;
   private boolean m6;
   private final Consumer<Post> hurt = e -> {
      if (e.getSource().getEntity() instanceof ServerPlayer) {
         this.hits.add(new long[]{e.getEntity().getId(), e.getEntity().level().getGameTime()});
      }
   };
   private final Consumer<PlaySoundSourceEvent> listen = e -> {
      Identifier id = e.getSound().getIdentifier();
      if ("blockclover".equals(id.getNamespace()) && id.getPath().startsWith("yuno/u_crescent_")) {
         this.heard.add(id.getPath());
      }
   };

   @Override
   public String description() {
      return "Crescent Kamaitachi: unlock at level 5 and the oath, key 2, hits at 6 and 10 blocks, cooldown, hands lock, cut sounds on hits only";
   }

   private static QuestState story(ServerPlayer p) {
      QuestState state = QuestService.state(p);
      if (state == null) {
         throw new IllegalStateException("the story is off in this world");
      } else {
         return state;
      }
   }

   private static void story(ServerPlayer p, int lvl, boolean oath) {
      if (oath) {
         story(p).flags.put(QuestRules.doneFlag("prelude/m5"), true);
      } else {
         story(p).flags.remove(QuestRules.doneFlag("prelude/m5"));
      }

      CloverStats.setLevel(p, lvl);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.level != null && mc.gui.screen() == null;
      });
      s.command("day", GAME, 0.0F, "time set noon");
      s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 2840.5 -60 2840.5");
      s.command("old_husks", GAME, 0.2F, "kill @e[tag=clover_qa_crescent]");
      s.action("stage", GAME, 0.3F, (mc, audit) -> {
         this.origin = HageQa.onServer(mc, p -> {
            this.level = CloverStats.stats(p).level();
            this.m5 = QuestRules.isDone(story(p), "prelude/m5");
            this.m6 = QuestRules.isDone(story(p), "prelude/m6");
            story(p).flags.put(QuestRules.doneFlag("prelude/m6"), true);
            int y = p.level().getChunk(177, 177).getHeight(Types.MOTION_BLOCKING, 2840, 2840) + 1;
            Vec3 at = new Vec3(2840.5, y, 2840.5);
            p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("yuno_grimoire"))));
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("yuno"));
            story(p, 4, false);

            for (Object[] h : new Object[][]{{"near", 0.0, 6.0}, {"far", 4.0, 10.0}}) {
               Husk husk = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               husk.setNoAi(true);
               husk.setPersistenceRequired();
               husk.addTag("clover_qa_crescent");
               husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
               husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
               husk.setHealth(500.0F);
               husk.snapTo(at.x + (Double)h[1], at.y, at.z + (Double)h[2], 180.0F, 0.0F);
               p.level().addFreshEntity(husk);
               this.husks.put((String)h[0], husk);
            }

            return at;
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
         }

         NeoForge.EVENT_BUS.addListener(Post.class, this.hurt);
         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.listen);
      });
      s.waitFor(
         "locked_synced",
         GAME,
         0.0F,
         5.0F,
         mc -> "yuno".equals(ClientUnlocks.locks(mc.player).book())
            && !CloverPages.unlocked(mc.player, "yuno_crescent_kamaitachi")
            && CloverPages.unlocked(mc.player, "yuno_towering_tornado")
      );
      s.action(
         "unlock_rule",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(p);
               List<String> order = book.moves().stream().map(CloverGrimoires.Move::id).toList();
               HageQa.result(
                  audit,
                  "key_order",
                  order.equals(List.of("yuno_towering_tornado", "yuno_crescent_kamaitachi", "yuno_swift_white_hawk", "yuno_wind_blades_shower")),
                  "pages " + order
               );
               boolean belowLevel = !CloverPages.unlocked(p, "yuno_crescent_kamaitachi") && !CloverPages.cast(p, 1);
               story(p, 4, true);
               boolean oathOnly = !CloverPages.unlocked(p, "yuno_crescent_kamaitachi");
               story(p, 5, false);
               boolean levelOnly = !CloverPages.unlocked(p, "yuno_crescent_kamaitachi");
               story(p, 5, true);
               boolean open = CloverPages.unlocked(p, "yuno_crescent_kamaitachi") && !CloverPages.unlocked(p, "yuno_swift_white_hawk");
               HageQa.result(
                  audit,
                  "locked_below_unlock",
                  belowLevel && oathOnly && levelOnly,
                  "level 4: " + belowLevel + ", level 4 + oath: " + oathOnly + ", level 5 without the oath: " + levelOnly
               );
               HageQa.result(audit, "unlocks_at_level_5_after_oath", open, "level 5 + oath opens it, Hawk still shut: " + open);
               p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
               CloverPages.refresh(p);
               CloverMana.fill(p);
               return null;
            }
         )
      );
      s.waitFor("open_synced", GAME, 0.0F, 5.0F, mc -> CloverPages.unlocked(mc.player, "yuno_crescent_kamaitachi"));
      HageQa.drawBook(s, "yuno", "yuno");
      this.cast(s, "near", 1);
      s.waitFor("mid_cast", GAME, 0.0F, 3.0F, mc -> mc.level.getGameTime() >= this.start + 16L);
      s.action("tornado_mid_cast", GAME, 0.0F, (mc, audit) -> {
         MoveCooldownRules.Lock hands = ClientMoveLocks.hands();
         HageQa.result(audit, "hands_locked_mid_cast", hands != null && hands.end() > ClientMoveLocks.now(), "hands " + hands + " at " + ClientMoveLocks.now());
         HageQa.castPage(mc, "yuno_towering_tornado");
      });
      s.check("tornado_refused", GAME, 0.3F, mc -> {
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return active != null && "yuno_crescent_kamaitachi".equals(active.moveId()) && active.startTick() == this.start;
      });
      s.waitFor("cast_1_done", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() > this.start + 52L);
      s.action("evidence_near", GAME, 0.0F, (mc, audit) -> this.evidence(audit, mc, "near", true));
      s.action("recast_on_cooldown", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "yuno_crescent_kamaitachi"));
      s.check("recast_refused", GAME, 0.4F, mc -> {
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return active == null || active.startTick() == this.start;
      });
      s.waitFor("cooldown_over", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() > this.start + 102L);
      s.action("refill", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return null;
      }));
      this.cast(s, "far", 2);
      s.waitFor("cast_2_done", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() > this.start + 52L);
      s.action("evidence_far", GAME, 0.0F, (mc, audit) -> this.evidence(audit, mc, "far", true));
      s.waitFor("cooldown_2_over", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() > this.start + 102L);
      s.action("refill_2", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return null;
      }));
      this.cast(s, "sky", 3);
      s.waitFor("cast_3_done", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() > this.start + 52L);
      s.action("evidence_miss", GAME, 0.0F, (mc, audit) -> this.evidence(audit, mc, "sky", false));
      s.action("restore", GAME, 0.0F, (mc, audit) -> {
         NeoForge.EVENT_BUS.unregister(this.hurt);
         NeoForge.EVENT_BUS.unregister(this.listen);
         this.volumes.forEach((bus, v) -> mc.options.getSoundSourceOptionInstance(bus).set(v));
         HageQa.onServer(mc, p -> {
            this.husks.values().forEach(Entity::discard);
            if (!this.m6) {
               story(p).flags.remove(QuestRules.doneFlag("prelude/m6"));
            }

            story(p, this.level, this.m5);
            return null;
         });
      });
      s.done(GAME, 0.1F);
   }

   private Vec3 target(String name) {
      Mob husk = this.husks.get(name);
      return husk != null ? husk.position().add(0.0, 1.1, 0.0) : this.origin.add(0.0, 9.0, 12.0);
   }

   private void cast(ClientAudit.Script s, String at, int n) {
      int[] steady = new int[]{0};
      s.waitFor("aim_" + n, GAME, 0.1F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.target(at), steady));
      s.action("clear_" + n, GAME, 0.0F, (mc, audit) -> {
         this.hits.clear();
         this.heard.clear();
      });
      s.action("key_" + n, GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "yuno_crescent_kamaitachi"));
      s.waitFor("cast_" + n, GAME, 0.0F, 5.0F, mc -> {
         ShoulderAimScenario.aimAt(mc, this.target(at), steady);
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (active != null && "yuno_crescent_kamaitachi".equals(active.moveId()) && active.startTick() != this.start) {
            this.start = active.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor("launches_" + n, GAME, 0.0F, 3.0F, mc -> {
         ShoulderAimScenario.aimAt(mc, this.target(at), steady);
         return mc.level.getGameTime() > this.start + 27L;
      });
   }

   private void evidence(ClientAudit.Script audit, Minecraft mc, String at, boolean want) {
      long travel = this.start + 14L;
      ArrayList<Long> mine = new ArrayList<>();
      int stray = 0;
      Mob aimed = this.husks.get(at);

      for (long[] h : this.hits) {
         if (aimed != null && h[0] == aimed.getId()) {
            mine.add(h[1] - travel);
         } else {
            stray++;
         }
      }

      List<Long> ticks = mine.stream().distinct().sorted().toList();
      ArrayList<Integer> contacts = new ArrayList<>();

      for (int n = 0; n < 5; n++) {
         contacts.add(CloverYunoCrescentSource.contact(mc.player.getId(), this.start, n));
      }

      List<String> cuts = this.heard.stream().filter(name -> name.matches("yuno/u_crescent_(cut|burst|dust|cross)_.*")).toList();
      long cutCount = cuts.stream().filter(name -> name.startsWith("yuno/u_crescent_cut_")).distinct().count();
      if (want) {
         HageQa.result(
            audit,
            at + "_four_cut_ticks",
            ticks.equals(List.of(7L, 11L, 15L, 19L)) && mine.size() == 5 && stray == 0,
            String.format(
               Locale.ROOT,
               "%d strikes at ticks after travel %s (want 7, 11, 15, 19; the pair twice), stray %d, contacts %s",
               mine.size(),
               ticks,
               stray,
               contacts
            )
         );
         HageQa.result(
            audit,
            at + "_cuts_heard",
            cutCount == 4L && cuts.contains("yuno/u_crescent_cross_pair"),
            "hit cues " + cuts + ", all crescent cues " + this.heard.size()
         );
      } else {
         HageQa.result(audit, "miss_no_damage", this.hits.isEmpty(), "strikes " + this.hits.size() + ", contacts " + contacts);
         HageQa.result(
            audit, "miss_no_cuts", cuts.isEmpty() && this.heard.stream().anyMatch(n -> n.contains("throw")), "hit cues " + cuts + ", heard " + this.heard
         );
      }
   }
}
