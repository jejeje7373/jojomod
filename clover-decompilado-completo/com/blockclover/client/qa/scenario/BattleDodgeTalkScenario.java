package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.combat.ClientWorldInteract;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.battle.MoveCooldownRules;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.worldgen.HageWorld;
import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class BattleDodgeTalkScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int SITE = 2600;
   private static final Set<String> SPEAKING_NPCS = Set.of("orsi", "asta", "yuno", "nash", "hollo");
   private long before = Long.MIN_VALUE;
   private int width;
   private int height;
   private int gui;
   private int targetId = -1;
   private double filled = -1.0;
   private int equips;
   private boolean listening;
   private volatile int interacted = -1;

   @Override
   public String description() {
      return "Battle bar Dodge charm (Mars, Heath, Luck: ready, sweep, refused 2 ticks early, taken at ready, airborne, boots; Magna none) and talking to NPCs in battle mode";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 60.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.player.isDeadOrDying()) {
               mc.player.respawn();
            }

            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return mc.gui.screen() == null && mc.player.isAlive();
         }
      });
      HageQa.allPages(s);
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 2600.5 -60 2600.5");
      s.waitFor("arrive_on_flat", GAME, 0.3F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.1F, "time set noon");
      s.command("easy", GAME, 0.0F, "difficulty easy");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      clearUnlockMoment(s, "start");
      s.action("stage", GAME, 0.2F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         ClientMarsDefense.DODGE.setKeyModifierAndCode(KeyModifier.NONE, ClientMarsDefense.DODGE.getDefaultKey());
         KeyMapping.resetMapping();
         this.width = mc.getWindow().getWidth();
         this.height = mc.getWindow().getHeight();
         this.gui = (Integer)mc.options.guiScale().get();
         ground(mc);
      });
      viewport(s, "hd", 1920, 1080, 3);
      this.equip(s, "mars");
      this.charmReady(s, "mars");
      s.capture("mars_ready", GAME, 0.1F);
      this.dodgeCycle(s, "mars", 22, true);
      s.waitForTicks("mars_glow", GAME, 0.0F, 60, 6.0F, mc -> BattleMode.qaDodge() != null && BattleMode.qaDodge().glow() != null);
      s.capture("mars_ready_glow", GAME, 0.0F);
      this.equip(s, "heath");
      this.charmReady(s, "heath");
      this.dodgeCycle(s, "heath", 35, true);
      this.airborne(s);
      this.equip(s, "luck");
      this.charmReady(s, "luck");
      this.dodgeCycle(s, "luck", 35, false);
      s.action("boots_cast", GAME, 0.2F, (mc, a) -> {
         this.fill(mc);
         HageQa.castPage(mc, "luck_thunder_god_boots");
      });
      s.waitForTicks("boots_on", GAME, 0.0F, 60, 6.0F, mc -> CloverLuckStatus.of(mc.player).boots());
      this.charmReady(s, "luck_boots");
      this.dodgeCycle(s, "luck_boots", 26, true);
      this.equip(s, "magna");
      s.waitForTicks("magna_settled", GAME, 0.2F, 20, 4.0F, mc -> BattleMode.drawnOpening() == 6.0);
      s.action("magna_no_charm", GAME, 0.1F, (mc, a) -> HageQa.result(a, "magna_no_charm", BattleMode.qaDodge() == null, "charm " + BattleMode.qaDodge()));
      s.capture("magna_none", GAME, 0.05F);
      viewport(s, "small", 854, 480, 2);
      this.equip(s, "heath");
      this.charmReady(s, "heath_small");
      s.capture("small_heath_ready", GAME, 0.1F);
      s.action("small_press", GAME, 0.0F, (mc, a) -> this.pressDodge(mc));
      s.waitForTicks("small_taken", GAME, 0.0F, 10, 3.0F, this::taken);
      s.capture("small_heath_sweep", GAME, 0.3F);
      viewport(s, "hd_again", 1920, 1080, 3);
      s.command("hage_morning", GAME, 0.1F, "execute in blockclover:hage run time set 2000");
      s.action("to_hage", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         QuestQa.reset(p);
         QuestQa.month(p, "may");
         ServerLevel hage = HageQa.hage(p);
         int y = hage.getChunk(-2, 0).getHeight(Types.MOTION_BLOCKING, -25, 4) + 1;
         return p.teleportTo(hage, -24.5, y, 4.5, Set.of(), 90.0F, 0.0F, true);
      }));
      s.waitFor("in_hage", ANY, 0.3F, 20.0F, mc -> mc.level != null && mc.level.dimension() == HageWorld.LEVEL && mc.gui.screen() == null);
      clearUnlockMoment(s, "hage");
      this.equip(s, "mars");
      int[] polls = new int[]{0};
      s.waitFor(
         "resident_near",
         GAME,
         0.2F,
         40.0F,
         mc -> {
            CloverPerson r = nearest(mc, CloverPerson.class, e -> e.isAlive() && e.isPickable() && !e.isSilent() && e.npcId().isEmpty());
            this.targetId = r == null ? -1 : r.getId();
            if (r == null && polls[0]++ % 100 == 0) {
               try {
                  s.log(
                     HageQa.onServer(
                        mc,
                        p -> "residents hage="
                           + TownResidentDirector.activeResidents("hage").size()
                           + " hour="
                           + QuestServiceRules.hour(p.level().getDefaultClockTime())
                           + " at "
                           + p.blockPosition()
                           + " in "
                           + p.level().dimension().identifier()
                     )
                  );
               } catch (Exception var6) {
                  throw new IllegalStateException(var6);
               }
            }

            return r != null;
         }
      );
      this.talk(s, "resident_mars", () -> QuestHud.talking());
      this.equip(s, "magna");
      this.talk(s, "resident_magna", () -> QuestHud.talking());
      s.action("stage_quest_npc", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         HageQa.pastChurch(p, 3);
         QuestQa.start(p, "prelude/m4");
         ServerLevel hage = HageQa.hage(p);
         Vec3 at = SiteGround.place(hage, "church");
         if (at == null) {
            at = new Vec3(18.5, 73.0, 26.5);
         }

         return p.teleportTo(hage, at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
      }));
      HageQa.putAwayReveal(s, "quest_stage");
      clearUnlockMoment(s, "quest");
      this.equip(s, "mars");
      s.waitFor("quest_npc_near", GAME, 0.2F, 15.0F, mc -> {
         CloverPerson npc = nearest(mc, CloverPerson.class, e -> e.isAlive() && e.isPickable() && e.isSilent() && SPEAKING_NPCS.contains(e.npcId()));
         this.targetId = npc == null ? -1 : npc.getId();
         return npc != null;
      });
      this.talk(s, "quest_npc_mars", () -> QuestHud.talking());
      s.command("back_to_flat", GAME, 0.2F, "execute in minecraft:overworld run tp @a 2600.5 -60 2600.5");
      s.waitFor("flat_again", GAME, 0.3F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.action("ground_again", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         int y = p.level().getHeight(Types.MOTION_BLOCKING, 2640, 2600);
         return p.teleportTo(p.level(), 2640.5, y, 2600.5, Set.of(), 0.0F, 10.0F, true);
      }));
      s.waitForTicks("on_fresh_ground", GAME, 0.2F, 60, 6.0F, mc -> mc.player.onGround());
      this.equip(s, "mars");
      s.action(
         "summon_villager",
         GAME,
         0.3F,
         (mc, a) -> a.log(
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel level = p.level();
                  Villager v = (Villager)EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
                  Vec3 at = p.position().add(Vec3.directionFromRotation(0.0F, p.getYRot()).scale(2.4));
                  v.snapTo(at.x, p.getY(), at.z, p.getYRot() + 180.0F, 0.0F);
                  v.setNoAi(true);
                  level.addFreshEntity(v);
                  return "villager at "
                     + v.position()
                     + ", player at "
                     + p.position()
                     + ", ground "
                     + level.getHeight(Types.MOTION_BLOCKING, (int)Math.floor(at.x), (int)Math.floor(at.z));
               }
            )
         )
      );
      s.waitFor("villager_near", GAME, 0.3F, 5.0F, mc -> {
         Villager v = nearest(mc, Villager.class, Entity::isAlive);
         this.targetId = v == null ? -1 : v.getId();
         return v != null;
      });
      s.action("villager_listen", GAME, 0.0F, (mc, a) -> {
         if (!this.listening) {
            this.listening = true;
            NeoForge.EVENT_BUS.addListener(e -> {
               if (!e.getLevel().isClientSide()) {
                  this.interacted = e.getTarget().getId();
               }
            });
         }

         this.interacted = -1;
      });
      this.talk(s, "villager_mars", () -> this.interacted == this.targetId);
      s.action("villager_trades_logged", ANY, 0.0F, (mc, a) -> a.log("villager trades screen open: " + (mc.gui.screen() instanceof MerchantScreen)));
      s.action("close_trades", ANY, 0.2F, (mc, a) -> {
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }
      });
      s.command("remove_villager", GAME, 0.2F, "kill @e[type=minecraft:villager]");
      s.command("summon_zombie", GAME, 0.3F, "execute as @p at @s run summon minecraft:husk ^ ^ ^3 {NoAI:1b,PersistenceRequired:1b}");
      s.waitFor("zombie_near", GAME, 0.3F, 5.0F, mc -> {
         Zombie z = nearest(mc, Zombie.class, Entity::isAlive);
         this.targetId = z == null ? -1 : z.getId();
         return z != null;
      });
      this.aim(s, "zombie");
      s.action("zombie_use_down", GAME, 0.0F, (mc, a) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.waitForTicks("zombie_guard_up", GAME, 0.0F, 20, 4.0F, mc -> CloverMarsStatus.of(mc.player).guarding() && !QuestHud.talking());
      s.action("zombie_use_up", GAME, 0.0F, (mc, a) -> mc.options.keyUse.setDown(false));
      s.waitForTicks("zombie_guard_down", GAME, 0.0F, 20, 4.0F, mc -> !CloverMarsStatus.of(mc.player).guarding());
      s.action("zombie_cast", GAME, 0.2F, (mc, a) -> {
         this.fill(mc);
         HageQa.castPage(mc, 0);
      });
      s.waitForTicks("zombie_cast_taken", GAME, 0.0F, 20, 4.0F, this::manaSpent);
      s.command("remove_zombie", GAME, 0.5F, "kill @e[type=minecraft:husk]");
      s.action("clean_up", GAME, 0.2F, (mc, a) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         mc.options.guiScale().set(this.gui);
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.3F);
   }

   private void charmReady(ClientAudit.Script s, String label) {
      s.waitForTicks(label + "_charm_ready", GAME, 0.2F, 200, 20.0F, mc -> {
         MoveBarPaint.Dodge d = BattleMode.qaDodge();
         return d != null && d.done() == null && !d.held() && mc.player.onGround() && BattleMode.drawnOpening() == 6.0;
      });
   }

   private void dodgeCycle(ClientAudit.Script s, String label, int recharge, boolean capture) {
      s.action(label + "_press", GAME, 0.0F, (mc, a) -> this.pressDodge(mc));
      s.waitForTicks(label + "_taken", GAME, 0.0F, 10, 3.0F, this::taken);
      s.action(
         label + "_recharge",
         GAME,
         0.0F,
         (mc, a) -> {
            CloverDodgePayload d = ClientDodge.accepted(mc.player);
            long server = HageQa.onServer(mc, p -> readyAt(p) - d.startTick());
            MoveCooldownRules.Lock lock = ClientMoveLocks.dodge();
            long shown = lock == null ? -1L : lock.end() - lock.start();
            MoveBarPaint.Dodge charm = BattleMode.qaDodge();
            HageQa.result(
               a,
               label + "_recharge_shown",
               server == recharge && shown >= recharge - 2 && shown <= recharge && charm != null && charm.done() != null,
               "server recharge " + server + ", charm lock " + shown + ", charm " + charm
            );
         }
      );
      if (capture) {
         s.capture(label + "_sweep", GAME, 0.2F);
      }

      boolean[] asked = new boolean[]{false};
      boolean[] refused = new boolean[]{false};
      long[] serverLeft = new long[]{Long.MIN_VALUE};
      long[] freeAt = new long[]{Long.MIN_VALUE};
      StringBuilder trace = new StringBuilder();
      s.waitForTicks(
         label + "_charm_frees",
         GAME,
         0.0F,
         200,
         20.0F,
         mc -> {
            long now = ClientMoveLocks.now();
            MoveCooldownRules.Lock lock = ClientMoveLocks.dodge();
            long left = lock == null ? 0L : Math.min(9999L, lock.left(now));
            MoveBarPaint.Dodge charm = BattleMode.qaDodge();
            trace.append(left)
               .append(':')
               .append(charm == null ? "x" : (charm.done() == null ? "-" : String.format(Locale.ROOT, "%.2f", charm.done())))
               .append(' ');

            try {
               if (left == 2L && !asked[0]) {
                  asked[0] = true;
                  serverLeft[0] = HageQa.onServer(mc, p -> readyAt(p) - p.level().getGameTime());
                  refused[0] = !HageQa.onServer(mc, p -> defend(p, label));
               }

               if (charm == null || charm.done() != null || charm.held()) {
                  return false;
               }

               freeAt[0] = mc.level.getGameTime();
               this.pressDodge(mc);
            } catch (Exception var16) {
               throw new IllegalStateException(var16);
            }

            s.log("trace " + label + " (left:charm done) " + trace);
            HageQa.result(
               s,
               label + "_refused_2_ticks_early",
               asked[0] && refused[0],
               "asked=" + asked[0] + " refused=" + refused[0] + " server ticks left then=" + serverLeft[0]
            );
            return true;
         }
      );
      s.waitForTicks(label + "_taken_at_ready", GAME, 0.0F, 6, 3.0F, this::taken);
      s.action(label + "_taken_logged", GAME, 0.0F, (mc, a) -> a.log("rule " + label + "_taken_at_ready PASS (free at " + freeAt[0] + ")"));
   }

   private void airborne(ClientAudit.Script s) {
      this.charmReady(s, "heath_ground");
      s.action("heath_lift", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setDeltaMovement(Vec3.ZERO);
         return p.teleportTo(p.level(), p.getX(), p.getY() + 9.0, p.getZ(), Set.of(), p.getYRot(), 10.0F, true);
      }));
      s.waitForTicks("heath_air_held", GAME, 0.0F, 10, 3.0F, mc -> !mc.player.onGround() && BattleMode.qaDodge() != null && BattleMode.qaDodge().held());
      s.capture("heath_airborne", GAME, 0.0F);
      s.action("heath_air_press", GAME, 0.0F, (mc, a) -> this.pressDodge(mc));
      s.action(
         "heath_air_refused",
         GAME,
         0.15F,
         (mc, a) -> HageQa.result(
            a,
            "heath_air_refused",
            !this.taken(mc) && !mc.player.onGround() && HageQa.onServer(mc, CloverHeathCombat::dodgeHeld),
            "taken=" + this.taken(mc) + " onGround=" + mc.player.onGround()
         )
      );
      s.waitForTicks(
         "heath_landed_free",
         GAME,
         0.0F,
         80,
         8.0F,
         mc -> mc.player.onGround() && BattleMode.qaDodge() != null && !BattleMode.qaDodge().held() && BattleMode.qaDodge().done() == null
      );
   }

   private static long readyAt(ServerPlayer p) {
      String id = CloverPlayerGrimoire.equipped(p).id();

      return switch (id) {
         case "mars" -> CloverMarsCombat.dodgeReadyAt(p);
         case "heath" -> CloverHeathCombat.dodgeReadyAt(p);
         default -> CloverLuckCombat.dodgeReadyAt(p);
      };
   }

   private static boolean defend(ServerPlayer p, String label) {
      int dodge = 2;
      return label.startsWith("mars")
         ? CloverMarsCombat.defend(p, dodge, 1, 0)
         : (label.startsWith("heath") ? CloverHeathCombat.defend(p, dodge, 1, 0) : CloverLuckCombat.defend(p, dodge, 1, 0));
   }

   private void pressDodge(Minecraft mc) throws Exception {
      CloverDodgePayload last = ClientDodge.accepted(mc.player);
      this.before = last == null ? Long.MIN_VALUE : last.startTick();
      press(mc, ClientMarsDefense.DODGE.getKey().getValue(), true);
      press(mc, ClientMarsDefense.DODGE.getKey().getValue(), false);
   }

   private boolean taken(Minecraft mc) {
      CloverDodgePayload d = ClientDodge.accepted(mc.player);
      return d != null && d.startTick() > this.before;
   }

   private static void press(Minecraft mc, int key, boolean down) throws Exception {
      Method keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
      keyPress.setAccessible(true);
      int modifiers = key == 342 && down ? 4 : 0;
      keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), down ? 1 : 0, new KeyEvent(key, GLFW.glfwGetKeyScancode(key), modifiers));
   }

   private void talk(ClientAudit.Script s, String label, BooleanSupplier opened) {
      this.aim(s, label);
      s.action(
         label + "_use",
         GAME,
         0.0F,
         (mc, a) -> {
            a.log(
               label
                  + " use on "
                  + (mc.hitResult instanceof EntityHitResult h ? h.getEntity() + " silent=" + h.getEntity().isSilent() : mc.hitResult)
                  + " claims="
                  + ClientWorldInteract.claimsUse(mc)
            );
            mc.options.keyUse.setDown(true);
            KeyMapping.click(mc.options.keyUse.getKey());
         }
      );
      s.action(label + "_release", ANY, 0.1F, (mc, a) -> mc.options.keyUse.setDown(false));
      int[] polls = new int[]{0};
      s.waitFor(
         label + "_opened",
         ANY,
         0.0F,
         5.0F,
         mc -> {
            boolean ok = opened.getAsBoolean() && BattleMode.on() && !CloverMarsStatus.of(mc.player).guarding();
            if (!ok && polls[0]++ % 25 == 0) {
               s.log(
                  label
                     + " waiting: opened="
                     + opened.getAsBoolean()
                     + " battle="
                     + BattleMode.on()
                     + " guarding="
                     + CloverMarsStatus.of(mc.player).guarding()
                     + " screen="
                     + String.valueOf(mc.gui.screen())
                     + " crosshair="
                     + (mc.hitResult instanceof EntityHitResult h ? h.getEntity() : (mc.hitResult == null ? null : mc.hitResult.getType()))
                     + " claims="
                     + ClientWorldInteract.claimsUse(mc)
               );
            }

            return ok;
         }
      );
      s.capture(label, ANY, 0.2F);
      s.action(label + "_close", ANY, 0.1F, (mc, a) -> {
         QuestClientModel.closeDialogue();
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }
      });
      s.waitFor(label + "_closed", ANY, 0.1F, 5.0F, mc -> !QuestHud.talking() && mc.gui.screen() == null && BattleMode.on());
   }

   private void aim(ClientAudit.Script s, String label) {
      int[] streak = new int[]{0};
      int[] ticks = new int[]{0};
      s.waitFor(
         label + "_aimed",
         GAME,
         0.1F,
         10.0F,
         mc -> {
            Entity e = mc.level.getEntity(this.targetId);
            if (e == null) {
               if (ticks[0]++ % 40 == 0) {
                  s.log(label + " target " + this.targetId + " not on the client");
               }

               return false;
            } else {
               if (ticks[0] % 40 == 39) {
                  s.log(
                     label
                        + " crosshair on "
                        + (mc.hitResult instanceof EntityHitResult h ? h.getEntity() : (mc.hitResult == null ? null : mc.hitResult.getType()))
                        + ", target "
                        + e
                        + " at "
                        + e.position()
                        + ", player "
                        + mc.player.position()
                  );
               }

               if (ticks[0]++ % 30 == 0) {
                  try {
                     HageQa.onServer(mc, p -> {
                        Entity t = p.level().getEntity(this.targetId);
                        if (t == null) {
                           return false;
                        } else {
                           Vec3 away = p.position().subtract(t.position()).multiply(1.0, 0.0, 1.0);
                           double reach = t instanceof CloverPerson ? 1.7 : 2.6;
                           Vec3 stand = t.position().add(away.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, reach) : away.normalize().scale(reach));
                           float yaw = (float)Math.toDegrees(Math.atan2(-(t.getX() - stand.x), t.getZ() - stand.z));
                           p.setDeltaMovement(Vec3.ZERO);
                           return p.teleportTo(p.level(), stand.x, t.getY(), stand.z, Set.of(), yaw, 10.0F, true);
                        }
                     });
                  } catch (Exception var10) {
                     throw new IllegalStateException(var10);
                  }
               }

               steer(mc, e.getBoundingBox().getCenter().add(0.0, 0.15, 0.0));
               boolean picked = mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.targetId;
               streak[0] = picked ? streak[0] + 1 : 0;
               return streak[0] >= 3;
            }
         }
      );
   }

   private static void steer(Minecraft mc, Vec3 target) {
      Camera camera = mc.gameRenderer.mainCamera();
      if (camera.isInitialized()) {
         Vector3fc f = camera.forwardVector();
         float[] cur = CloverAimMath.rotation(new Vec3(f.x(), f.y(), f.z()));
         float[] want = CloverAimMath.rotation(target.subtract(camera.position()));
         float yaw = mc.player.getYRot() + Math.clamp(Mth.wrapDegrees(want[0] - cur[0]) * 0.45F, -18.0F, 18.0F);
         float pitch = Math.clamp(mc.player.getXRot() + Math.clamp((want[1] - cur[1]) * 0.45F, -15.0F, 15.0F), -80.0F, 80.0F);
         mc.player.setYRot(yaw);
         mc.player.setXRot(pitch);
         mc.player.yRotO = yaw;
         mc.player.xRotO = pitch;
      }
   }

   @Nullable
   private static <T extends Entity> T nearest(Minecraft mc, Class<T> type, Predicate<T> ok) {
      return mc.level
         .getEntitiesOfClass(type, mc.player.getBoundingBox().inflate(48.0), ok)
         .stream()
         .min(Comparator.comparingDouble(e -> e.distanceToSqr(mc.player)))
         .orElse(null);
   }

   private void equip(ClientAudit.Script s, String book) {
      String label = book + "_" + ++this.equips;
      s.action(label + "_leave_battle", GAME, 0.1F, (mc, a) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitForTicks(label + "_closed", GAME, 0.1F, 40, 5.0F, mc -> !BattleMode.on());
      s.action(label + "_equip", GAME, 0.1F, (mc, a) -> {
         CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id(book + "_grimoire"));
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(item));
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book(book));
            CloverPages.refresh(p);
            UnlockMarks marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            if (!marks.pending().isEmpty()) {
               p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), List.of()));
               CloverPages.refresh(p);
            }

            CloverMana.fill(p);
            return null;
         });
         mc.player.getInventory().setSelectedSlot(0);
      });
      clearUnlockMoment(s, label);
      HageQa.drawBook(s, label, book);
      HageQa.putAwayReveal(s, label);
   }

   private static void clearUnlockMoment(ClientAudit.Script s, String label) {
      s.waitFor(label + "_no_unlock_moment", ANY, 0.1F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
   }

   private static void viewport(ClientAudit.Script s, String label, int w, int h, int scale) {
      s.action(label + "_viewport", GAME, 0.0F, (mc, a) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
         mc.options.guiScale().set(scale);
      });
      s.waitFor(
         label + "_viewport_ready",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h && mc.getWindow().getGuiScale() == scale
      );
   }

   private static void ground(Minecraft mc) throws Exception {
      HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
         int y = p.level().getChunk(162, 162).getHeight(Types.MOTION_BLOCKING, 2600, 2600) + 1;
         return p.teleportTo(p.level(), 2600.5, y, 2600.5, Set.of(), 0.0F, 10.0F, true);
      });
   }

   private void fill(Minecraft mc) throws Exception {
      this.filled = HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return CloverMana.current(p);
      });
   }

   private boolean manaSpent(Minecraft mc) {
      try {
         return HageQa.onServer(mc, p -> CloverMana.current(p) < this.filled - 1.0);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
