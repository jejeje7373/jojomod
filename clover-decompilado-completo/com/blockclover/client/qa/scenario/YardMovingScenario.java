package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class YardMovingScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/m4";
   private static final String DRILL = "moving_target";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final String selector;
   private UUID playerId;
   private QuestSave originalStory;
   private String fixture;
   private CloverPlayerGrimoire books;
   private UnlockMarks marks;
   private MovePicks picks;
   private PlayerStats stats;
   private PlayerMana mana;
   private ItemStack hand;
   private ItemStack offhand;
   private CameraType camera;
   private boolean battle;
   private boolean capturedContact;
   private GameType mode;
   private ServerLevel homeLevel;
   private Vec3 home;
   private Vec3 stand;
   private float yaw;
   private float pitch;
   private float health;
   private volatile YardMovingScenario.Observation active;
   private final List<Map<String, Object>> results = new ArrayList<>();

   public YardMovingScenario(String selector) {
      this.selector = selector;
   }

   @Override
   public String description() {
      return "Normal player attacks against May's physically swinging yard plate, with authoritative hit and quest ticks";
   }

   @Override
   public long timeoutSeconds() {
      return 1800L;
   }

   private static List<Double> xyz(Vec3 point) {
      return List.of(point.x, point.y, point.z);
   }

   private static int count(ServerPlayer p) {
      return QuestService.state(p).drillHits.getOrDefault("moving_target", Map.of()).getOrDefault(0, 0);
   }

   private static int round(ServerPlayer p) {
      QuestState.Progress quest = QuestService.state(p).quests.get("prelude/m4");
      return quest == null ? -1 : quest.step;
   }

   private static DrillProp target(ServerPlayer p) {
      return Drills.props(p, DrillProp.Kind.SWING).stream().filter(prop -> prop.spot() == 0).findFirst().orElse(null);
   }

   private void sample(Post event) {
      YardMovingScenario.Observation obs = this.active;
      if (obs != null) {
         ServerPlayer p = event.getServer().getPlayerList().getPlayer(this.playerId);
         if (p != null) {
            DrillProp prop = target(p);
            long now = p.level().getGameTime();
            if (prop != null && now != obs.lastSample) {
               long previousSample = obs.lastSample;
               obs.lastSample = now;
               obs.lowestMana = Math.min(obs.lowestMana, CloverMana.current(p));
               CloverCastService.Running cast = CloverCastService.casting(p);
               if (cast != null && cast.startTick() >= obs.input) {
                  obs.casts.putIfAbsent(cast.moveId(), cast.startTick());
               }

               int value = count(p);
               int round = round(p);
               Vec3 face = prop.getBoundingBox().getCenter();
               if (obs.titanFaces != null) {
                  obs.titanFaces.put(now, prop.getBoundingBox());
               }

               if (this.selector.startsWith("asta")) {
                  YardAstaCases.trace(p, prop, now, obs.steel);
               }

               double previousTravel = obs.travel;
               Vec3 previousFace = obs.previous;
               obs.travel = obs.travel + face.distanceTo(previousFace);
               obs.previous = face;
               long age = prop.sinceHit();
               long stamp = age < 0L ? -1L : now - age;
               boolean newHit = stamp >= previousSample && stamp > obs.lastHit;
               if (newHit) {
                  boolean betweenSamples = stamp == previousSample;
                  obs.contacts
                     .add(
                        new YardMovingScenario.Contact(
                           stamp,
                           now,
                           previousSample,
                           age,
                           obs.lastCount,
                           value,
                           round,
                           betweenSamples ? previousTravel : obs.travel,
                           xyz(betweenSamples ? previousFace : face)
                        )
                     );
                  obs.lastHit = stamp;
               }

               if (value > obs.lastCount && !newHit && obs.contacts.isEmpty()) {
                  obs.earlyCredit = true;
               }

               obs.lastCount = value;
            }
         }
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      List<YardCastCase> rows = new ArrayList<>();
      YardElementCases.add(rows);
      YardCombatCases.add(rows);
      YardHeathCases.add(rows);
      String[] filter = this.selector.split("__", 2);
      rows.removeIf(rowx -> !rowx.book().equals(filter[0]) || filter.length > 1 && !rowx.id().equals(filter[1]));
      if (this.selector.equals("mars__titan_slam_geometry")) {
         YardCombatCases.titanSlamComparison(rows);
      }

      if (this.selector.equals("luck__gloves_fourth_comparison")) {
         YardLuckFourthStrike.glovesComparison(rows);
      }

      if (this.selector.equals("luck__finisher_primary_pair")) {
         YardCombatCases.finisherComparison(rows);
      }

      if (rows.isEmpty()) {
         throw new IllegalArgumentException("No moving-yard entries for " + this.selector);
      } else {
         s.waitFor("living_player", ClientAudit.AnyScreen.class, 0.0F, 40.0F, mc -> {
            if (mc.player == null) {
               return false;
            } else {
               if (mc.gui.screen() instanceof DeathScreen) {
                  mc.player.respawn();
               }

               if (mc.gui.screen() instanceof QuestMonthScreen month) {
                  month.onClose();
               }

               return mc.player.isAlive() && mc.gui.screen() == null;
            }
         });
         s.action("enter_training_yard", GAME, 0.0F, (mc, log) -> {
            this.camera = mc.options.getCameraType();
            this.battle = BattleMode.on();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(mc, p -> {
               this.playerId = p.getUUID();
               this.homeLevel = p.level();
               this.home = p.position();
               this.yaw = p.getYRot();
               this.pitch = p.getXRot();
               this.mode = p.gameMode.getGameModeForPlayer();
               this.health = p.getHealth();
               this.hand = p.getMainHandItem().copy();
               this.offhand = p.getOffhandItem().copy();
               this.stats = CloverStats.stats(p);
               this.mana = (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA);
               this.books = CloverPlayerGrimoire.of(p);
               this.picks = (MovePicks)p.getData(CloverAttachments.MOVE_PICKS);
               this.marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
               this.originalStory = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
               p.setGameMode(GameType.SURVIVAL);
               p.setHealth(p.getMaxHealth());
               p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
               QuestQa.load(p, "{}");
               QuestQa.month(p, "march");
               QuestQa.start(p, "prelude/m4");

               for (int i = 0; i < 8 && !Drills.wanted(p).contains("moving_target"); i++) {
                  QuestQa.step(p, "prelude/m4");
               }

               if (!Drills.wanted(p).contains("moving_target")) {
                  throw new IllegalStateException("Could not stage the moving drill");
               } else {
                  this.fixture = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
                  CloverStats.setLevel(p, 30);
                  CloverGrimoires.Book book = CloverGrimoires.book(filter[0]);
                  if ("hage_three_leaf".equals(filter[0]) && book != null) {
                     p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
                  } else if (book != null) {
                     CloverPlayerGrimoire.bind(p, book);
                  }

                  CloverPages.qaOpenAll(p);
                  Vec3 at = SiteGround.anchor("yard", "swing_stand");
                  p.teleportTo(HageQa.hage(p), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
                  return null;
               }
            });
            NeoForge.EVENT_BUS.addListener(Post.class, this::sample);
            List<LinkedHashMap<String, Object>> catalog = CloverGrimoires.books().stream().map(book -> {
               LinkedHashMap<String, Object> data = new LinkedHashMap<>();
               data.put("book", book.id());
               data.put("mode", book.mode());
               data.put("pages", book.moves().stream().map(CloverGrimoires.Move::id).toList());
               return data;
            }).toList();
            Files.writeString(log.output().resolve("yard-book-pages.json"), new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(catalog));
         });
         s.waitFor("moving_plates_and_story_loaded", ClientAudit.AnyScreen.class, 0.0F, 55.0F, mc -> {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return YardCastCase.target(mc) != null && mc.gui.screen() == null;
         });
         s.action("draw_battle_book", GAME, 0.0F, (mc, log) -> {
            if (!BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }
         });
         int[] retryDraw = new int[]{0};
         s.waitFor("battle_keys_ready", GAME, 0.0F, 30.0F, mc -> {
            boolean unlocking = UnlockMoment.active();
            if (BattleMode.on() && !unlocking) {
               return true;
            } else if (++retryDraw[0] % 10 != 0) {
               return false;
            } else if (unlocking) {
               try {
                  ClientAudit.Script.tapKey(mc, 257);
                  return false;
               } catch (ReflectiveOperationException var4x) {
                  throw new IllegalStateException(var4x);
               }
            } else {
               if (!BattleMode.on()) {
                  KeyMapping.click(BattleMode.KEY.getKey());
               }

               return false;
            }
         });

         for (YardCastCase row : rows) {
            this.check(s, row);
         }

         if (this.selector.equals("heath") || this.selector.equals("heath__heath_ice_wall")) {
            YardHeathCases.grounded(s);
         }

         if (this.selector.equals("mars")) {
            YardCombatCases.groundedTalos(s);
         }

         s.action("restore_player", ClientAudit.AnyScreen.class, 0.0F, (mc, log) -> {
            this.active = null;
            ClientCombos.observeMeleeInput(null);
            mc.options.setCameraType(this.camera);
            if (BattleMode.on() != this.battle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            HageQa.onServer(mc, p -> {
               CloverLuckCombat.observePracticeSelection(null);
               CloverLuckCombat.observePracticeBurst(null);
               CloverLuckCombat.observeFinisher(null);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
               p.setData(CloverAttachments.MOVE_PICKS, this.picks);
               p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
               CloverStats.set(p, this.stats);
               p.setData(CloverAttachments.PLAYER_MANA, this.mana);
               p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
               p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
               p.setData(CloverQuests.QUEST_SAVE, this.originalStory);
               QuestQa.load(p, null);
               CloverPages.refresh(p);
               p.setGameMode(this.mode);
               p.setHealth(this.health);
               return p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
            });
         });
         s.done(ClientAudit.AnyScreen.class, 0.1F);
      }
   }

   private void check(ClientAudit.Script s, YardCastCase row) {
      String id = row.id();
      String[] inputError = new String[]{null};
      s.waitFor(
         id + "_previous_cast_recovered",
         GAME,
         0.0F,
         45.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc, p -> CloverCastService.casting(p) == null && !CloverHeathCombat.busy(p) && !CloverMarsCombat.busy(p) && !CloverLuckCombat.busy(p)
               );
            } catch (Exception var2x) {
               throw new IllegalStateException(var2x);
            }
         }
      );
      s.action(id + "_reset_round", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.load(p, this.fixture);
         DrillProp prop = target(p);
         if (prop == null) {
            throw new IllegalStateException("Missing swing 1");
         } else {
            this.stand = new Vec3(prop.getX() - row.distance(), SiteGround.anchor("yard", "cast_stand").y, prop.getZ());
            p.teleportTo(p.level(), this.stand.x, this.stand.y, this.stand.z, Set.of(), -90.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            CloverMana.fill(p);
            CloverGrimoires.Book bookx = CloverPlayerGrimoire.equipped(p);
            if (bookx != null) {
               for (CloverGrimoires.Move move : bookx.moves()) {
                  p.getCooldowns().removeCooldown(BlockClover.id(move.id()));
               }
            }

            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
            return null;
         }
      }));
      s.waitFor(id + "_approach", GAME, 0.1F, 10.0F, mc -> YardCastCase.target(mc) != null && mc.player.position().distanceTo(this.stand) < 0.7);
      s.action(id + "_prepare", GAME, 0.0F, (mc, log) -> {
         try {
            row.setup().run(mc);
         } catch (Exception var5x) {
            inputError[0] = "Setup failed: " + var5x;
         }
      });
      CloverGrimoires.Book book = CloverGrimoires.book(row.book());
      boolean ordinaryPage = book != null && book.page(row.id()) != null;
      YardLuckAimTrace luckAim = YardLuckAimTrace.applies(row) ? new YardLuckAimTrace() : null;
      Map<String, Long> receivedStarts = new LinkedHashMap<>();
      boolean[] capturedRow = new boolean[]{false};
      boolean captureVariant = row.book().equals("asta") && (id.endsWith("m1_2") || id.endsWith("running_thrust")) || id.equals("mars_harpe_terminal");
      int[] warm = new int[]{0};
      int[] ticks = new int[]{0};
      s.waitFor(id + "_aim", GAME, 0.6F, 10.0F, mc -> {
         if (YardCastCase.target(mc) == null) {
            return false;
         } else {
            YardCastCase.aim(mc, row.lead());
            return ++warm[0] >= 12;
         }
      });
      s.action(id + "_input", GAME, 0.0F, (mc, log) -> {
         if (luckAim != null) {
            luckAim.startClient(mc);
         }

         HageQa.onServer(mc, p -> {
            if (!Drills.wanted(p).contains("moving_target")) {
               throw new IllegalStateException("No active May moving-target drill");
            } else {
               DrillProp plate = target(p);
               this.active = new YardMovingScenario.Observation(p, plate, YardTitanCheck.applies(row));
               if (luckAim != null) {
                  luckAim.startServer(p, plate);
               }

               return null;
            }
         });
         if (inputError[0] == null) {
            try {
               row.input().press(mc, (int)(ticks[0]++));
            } catch (Exception var8x) {
               inputError[0] = "First input failed: " + var8x;
            }
         }
      });
      s.waitFor(
         id + "_watch_impact",
         GAME,
         0.0F,
         Math.max(15, row.window() / 7 + 10),
         mc -> {
            if (inputError[0] != null) {
               return true;
            } else {
               DrillProp face = YardCastCase.target(mc);
               if ((!this.capturedContact || captureVariant && !capturedRow[0])
                  && face != null
                  && face.sinceHit() >= 0L
                  && face.sinceHit() <= 4L
                  && mc.level.getGameTime() - face.sinceHit() >= this.active.input) {
                  this.capturedContact = true;
                  capturedRow[0] = true;
                  Screenshot.grab(
                     s.output().toFile(),
                     "yard-contact-" + id + ".png",
                     mc.gameRenderer.mainRenderTarget(),
                     1,
                     message -> s.log("Captured the moving face after " + id + " synced its hit flash")
                  );
               }

               CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
               if (cast != null && cast.startTick() >= this.active.input) {
                  receivedStarts.putIfAbsent(cast.moveId(), cast.startTick());
               }

               if (ordinaryPage && "luck".equals(row.book())) {
                  CloverLuckEventPayload event = ClientLuckEffects.latest(mc.player.getId(), id);
                  if (event != null && event.start() >= this.active.input) {
                     receivedStarts.putIfAbsent(id, event.start());
                  }
               }

               if (ordinaryPage && "mars".equals(row.book())) {
                  CloverMarsEventPayload event = ClientMarsEffects.latest(mc.player.getId(), id);
                  if (event != null && event.start() >= this.active.input) {
                     receivedStarts.putIfAbsent(id, event.start());
                  }
               }

               try {
                  row.input().press(mc, (int)(ticks[0]++));
               } catch (Exception var14) {
                  inputError[0] = "Input sequence failed: " + var14;
                  return true;
               }

               return ticks[0] > row.window();
            }
         }
      );
      s.action(
         id + "_score",
         GAME,
         0.0F,
         (mc, log) -> {
            if (luckAim != null) {
               ClientCombos.observeMeleeInput(null);
            }

            boolean confirmed = inputError[0] == null && row.confirmation().getAsBoolean();
            Map<String, Object> kitEvents = YardElementCases.evidence(mc, row, this.active.input);
            Long requiredImpact = row.requiredImpact() == null ? null : row.requiredImpact().getAsLong();
            YardTitanCheck titan = YardTitanCheck.applies(row) ? YardTitanCheck.read(mc, this.active.input) : null;
            Map<String, Object> result = HageQa.onServer(
               mc,
               p -> {
                  YardMovingScenario.Observation obs = this.active;
                  this.active = null;
                  if (luckAim != null) {
                     CloverLuckCombat.observePracticeSelection(null);
                  }

                  if (YardLuckFinisherTrace.applies(row)) {
                     CloverLuckCombat.observePracticeBurst(null);
                     CloverLuckCombat.observeFinisher(null);
                  }

                  Optional<YardMovingScenario.Contact> first = obs.contacts
                     .stream()
                     .filter(c -> c.count() > c.previousCount() || c.round() > obs.round)
                     .findFirst();
                  Long castStart = obs.casts.getOrDefault(id, receivedStarts.get(id));
                  long origin = row.pageTiming() && castStart != null ? castStart : obs.input;
                  boolean passed = first.isPresent()
                     && first.get().travelToImpact() > 0.0
                     && !obs.earlyCredit
                     && first.get().time() - origin >= row.earliestCredit()
                     && first.get().previousCount() == 0;
                  if (!row.expectsCredit()) {
                     passed = obs.travel > 0.0
                        && obs.contacts.isEmpty()
                        && !obs.earlyCredit
                        && count(p) == 0
                        && round(p) == obs.round
                        && (castStart != null || !receivedStarts.isEmpty() || obs.lowestMana < obs.initialMana);
                  }

                  passed &= confirmed && (!ordinaryPage || castStart != null);
                  int discStrikeForm = YardLuckAimTrace.discStrikeForm(id);
                  if (luckAim != null && discStrikeForm != 0) {
                     passed &= luckAim.fourthStrikeMatched(discStrikeForm, row.expectsCredit());
                  }

                  if (requiredImpact != null) {
                     passed &= first.isPresent() && first.get().time() == requiredImpact;
                  }

                  Map<String, Object> data = new LinkedHashMap<>();
                  if (YardTitanCheck.applies(row)) {
                     Map<String, Object> geometry = titan == null ? Map.of() : titan.evidence(obs.titanFaces);
                     passed &= Boolean.valueOf(row.expectsCredit()).equals(geometry.get("intersects"))
                        && Boolean.valueOf(row.expectsCredit()).equals(geometry.get("eventOnMeasuredFace"))
                        && (row.expectsCredit() ? "hit" : "miss").equals(geometry.get("nativeEvent"));
                     if (row.expectsCredit()) {
                        passed &= first.isPresent() && Long.valueOf(first.get().time()).equals(geometry.get("strikeTick"));
                     }

                     data.put("titanSlam", geometry);
                  }

                  data.put("book", row.book());
                  data.put("attack", row.id());
                  data.put("status", passed ? "passed" : "failed");
                  data.put("drill", "moving_target");
                  data.put("spot", 0);
                  data.put("inputTick", obs.input);
                  data.put("aimLead", row.lead());
                  data.put("startFace", obs.startFace);
                  data.put("observedFaceTravel", obs.travel);
                  data.put("serverCasts", obs.casts);
                  data.put("expectedCredit", row.expectsCredit());
                  data.put("earliestAllowedTick", origin + row.earliestCredit());
                  data.put("manaSpentAtLeast", obs.initialMana - obs.lowestMana);
                  data.put("variantConfirmed", confirmed);
                  data.put("receivedServerCasts", receivedStarts);
                  if (luckAim != null) {
                     data.put("luckAim", luckAim.evidence());
                  }

                  if (YardLuckFinisherTrace.applies(row)) {
                     data.put("finisherDecision", YardLuckFinisherTrace.evidence());
                  }

                  if (!obs.steel.isEmpty()) {
                     data.put("nativeSword", obs.steel);
                  }

                  if (YardHarpeCases.isHarpe(row)) {
                     data.put("harpeContacts", YardHarpeCases.evidence());
                  }

                  if (!kitEvents.isEmpty()) {
                     data.put("kitEvents", kitEvents);
                  }

                  if (inputError[0] != null) {
                     data.put("inputError", inputError[0]);
                  }

                  if (requiredImpact != null) {
                     data.put("requiredImpactTick", requiredImpact);
                  }

                  data.put("contacts", obs.contacts);
                  data.put("creditBeforeImpact", obs.earlyCredit);
                  data.put("finalSpotCount", count(p));
                  data.put("finalRound", round(p));
                  return data;
               }
            );
            this.results.add(result);
            Files.writeString(log.output().resolve("yard-moving-contacts.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.results));
            String check = row.expectsCredit() ? "_credited_on_moving_face" : "_no_contact_on_moving_face";
            LinkedHashMap<String, Object> summary = new LinkedHashMap<>(result);
            summary.remove("nativeSword");
            summary.remove("kitEvents");
            summary.remove("luckAim");
            summary.remove("finisherDecision");
            HageQa.result(log, id + check, "passed".equals(result.get("status")), summary.toString());
         }
      );
   }

   private record Contact(
      long time, long observedTick, long previousSampleTick, long sinceHit, int previousCount, int count, int round, double travelToImpact, List<Double> center
   ) {
   }

   private static final class Observation {
      final long input;
      final int round;
      final List<Double> startFace;
      final List<YardMovingScenario.Contact> contacts = new ArrayList<>();
      final Map<String, Long> casts = new LinkedHashMap<>();
      final List<Map<String, Object>> steel = new ArrayList<>();
      final Map<Long, AABB> titanFaces;
      long lastSample = -1L;
      long lastHit;
      int lastCount;
      boolean earlyCredit;
      final double initialMana;
      double lowestMana;
      double travel;
      Vec3 previous;

      Observation(ServerPlayer p, DrillProp target, boolean traceTitan) {
         this.titanFaces = traceTitan ? new LinkedHashMap<>() : null;
         this.input = p.level().getGameTime();
         this.lastSample = this.input;
         this.lastHit = target.sinceHit() < 0L ? -1L : this.input - target.sinceHit();
         this.round = YardMovingScenario.round(p);
         this.lastCount = YardMovingScenario.count(p);
         this.initialMana = this.lowestMana = CloverMana.current(p);
         this.previous = target.getBoundingBox().getCenter();
         this.startFace = YardMovingScenario.xyz(this.previous);
      }
   }
}
