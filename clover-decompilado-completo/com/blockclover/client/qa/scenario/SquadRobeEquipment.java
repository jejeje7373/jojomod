package com.blockclover.client.qa.scenario;

import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

final class SquadRobeEquipment {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private final String prefix;
   private final List<String> squads;
   private CloverPlayerGrimoire savedBooks;
   private ItemStack savedHand;
   private double savedMana;
   private long dodgeStart;
   private long swordDraws;
   private long nextCastInput;
   private boolean savedBattle;
   private CloverBookFloatRenderer.MotionSample belt;

   SquadRobeEquipment(String prefix, List<String> squads) {
      this.prefix = prefix;
      this.squads = List.copyOf(squads);
   }

   void equip(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action("equip_bound_five_leaf_book", GAME, 0.0F, (mc, audit) -> {
         this.savedBattle = BattleMode.on();
         if (this.savedBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedHand = p.getMainHandItem().copy();
            this.savedMana = CloverMana.current(p);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            CloverMana.fill(p);
            return null;
         });
         CloverBookFloatRenderer.observeMotion(sample -> {
            if (mc.player != null && sample.entityId() == mc.player.getId()) {
               this.belt = sample;
            }
         });
      });
      s.waitFor("owner_has_bound_book", GAME, 0.0F, 25.0F, mc -> available(mc, "asta") && !BattleMode.on());
   }

   void belt(ClientAudit.Script s, String label) {
      s.action(label + "_reset_belt_probe", GAME, 0.0F, (mc, a) -> this.belt = null);
      s.waitFor(
         label + "_submitted_at_belt",
         GAME,
         0.0F,
         10.0F,
         mc -> this.belt != null
            && this.belt.bookId().equals("asta")
            && this.belt.drawWeight() < 0.001
            && this.belt.anchor() != null
            && this.belt.book().distanceTo(this.belt.anchor()) < 0.65
      );
      s.action(label + "_look_at_belt", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         mc.options.fov().set(44);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GrimoireHipScenario.sideCamera(mc, this.belt, 22.0F);
      });
      s.capture(this.prefix + label + "_belt", GAME, 0.25F);
      s.action(label + "_view_rear_of_belt", GAME, 0.0F, (mc, audit) -> GrimoireHipScenario.sideCamera(mc, this.belt, -42.0F));
      s.capture(this.prefix + label + "_belt_rear", GAME, 0.25F);
   }

   void combat(ClientAudit.Script s) {
      s.action("restore_owner_combat_camera", GAME, 0.0F, (mc, audit) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });

      for (boolean wearing : new boolean[]{false, true}) {
         String name = wearing ? "crimson_lion" : "base";
         s.command(name + "_equip_for_motion", GAME, 0.0F, "clover squad set @p " + (wearing ? name : "none"));
         s.waitFor(
            name + "_motion_outfit_ready",
            GAME,
            0.0F,
            10.0F,
            mc -> mc.player.onGround() && ClientAppearances.effective(mc.player.getUUID()).squadRobe().equals(wearing ? "squad_crimson_lion" : "none")
         );
         s.action(name + "_jump", GAME, 0.0F, (mc, a) -> mc.options.keyJump.setDown(true));
         s.waitFor(name + "_in_air", GAME, 0.0F, 5.0F, mc -> !mc.player.onGround());
         s.action(name + "_release_jump", GAME, 0.0F, (mc, a) -> mc.options.keyJump.setDown(false));
         s.capture(this.prefix + name + "_jump_with_belt", GAME, 0.15F);
         s.waitFor(name + "_landed", GAME, 0.0F, 8.0F, mc -> mc.player.onGround());
      }

      bind(s, "mars");
      HageQa.drawBook(s, "dodge_book", "mars");

      for (boolean wearing : new boolean[]{false, true}) {
         String name = wearing ? "crimson_lion" : "base";
         s.command(name + "_equip_for_dodge", GAME, 0.0F, "clover squad set @p " + (wearing ? name : "none"));
         s.waitFor(
            name + "_dodge_outfit_ready",
            GAME,
            0.0F,
            10.0F,
            mc -> {
               CloverDodgePayload last = ClientDodge.accepted(mc.player);
               return mc.player.onGround()
                  && (last == null || mc.level.getGameTime() - last.startTick() >= 42L)
                  && ClientAppearances.effective(mc.player.getUUID()).squadRobe().equals(wearing ? "squad_crimson_lion" : "none");
            }
         );
         s.action(name + "_dodge_key", GAME, 0.0F, (mc, a) -> {
            CloverDodgePayload last = ClientDodge.accepted(mc.player);
            this.dodgeStart = last == null ? Long.MIN_VALUE : last.startTick();
            mc.options.keyLeft.setDown(true);
            ClientAudit.Script.tapKey(mc, ClientMarsDefense.DODGE);
         });
         s.waitFor(name + "_dodging", GAME, 0.0F, 5.0F, mc -> {
            CloverDodgePayload dodge = ClientDodge.accepted(mc.player);
            return dodge != null && dodge.startTick() > this.dodgeStart;
         });
         s.action(name + "_release_direction", GAME, 0.0F, (mc, a) -> mc.options.keyLeft.setDown(false));
         s.capture(this.prefix + name + "_combat_dodge", GAME, 0.15F);
         s.waitFor(name + "_dodge_recovery", GAME, 1.2F, 6.0F, mc -> mc.player.onGround());
      }

      bind(s, "asta");
      HageQa.drawBook(s, "five_leaf", "asta");
      s.waitFor(
         "asta_move_bar_ready",
         GAME,
         0.0F,
         10.0F,
         mc -> BattleMode.bar() != null
            && BattleMode.bar().look() != null
            && "asta".equals(BattleMode.bar().look().id())
            && CloverPages.unlocked(mc.player, "asta_demon_slayer_sword")
      );
      s.action("watch_real_weapon_mesh", GAME, 0.0F, (mc, a) -> CharacterRenderer.observeFighterWeapons((id, weapon) -> {
         if (id == mc.player.getId() && "demon_slayer_sword".equals(weapon)) {
            this.swordDraws++;
         }
      }));
      s.action("draw_demon_slayer_with_slot_one", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.slotKey(0)));
      s.waitFor(
         "sword_in_hand", GAME, 0.0F, 15.0F, mc -> CloverUnrealSword.held(mc.player) && CloverUnrealSword.combatStance(mc.player) && this.swordDraws > 0L
      );
      s.action(
         "record_native_sword",
         GAME,
         0.0F,
         (mc, audit) -> audit.log(
            "Asta sword held="
               + CloverUnrealSword.held(mc.player)
               + ", stance="
               + CloverUnrealSword.combatStance(mc.player)
               + ", drawn meshes="
               + this.swordDraws
               + ", last battle slot="
               + BattleMode.lastPressedSlot()
         )
      );
      ArrayList<String> strikes = new ArrayList<>(this.squads);
      strikes.addFirst("base");
      if (!strikes.contains("crimson_lion")) {
         strikes.add("crimson_lion");
      }

      for (String name : strikes) {
         boolean wearing = !name.equals("base");
         s.command(name + "_equip_for_sword", GAME, 0.0F, "clover squad set @p " + (wearing ? name : "none"));
         s.waitFor(
            name + "_sword_outfit_ready",
            GAME,
            0.0F,
            10.0F,
            mc -> ClientAppearances.effective(mc.player.getUUID()).squadRobe().equals(wearing ? "squad_" + name : "none")
         );
         s.capture(this.prefix + name + "_sword_held", GAME, 0.35F);
         s.action(name + "_sword_M1", GAME, 0.0F, (mc, a) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(name + "_sword_swing", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() >= 0);
         s.capture(this.prefix + name + "_sword_attack", GAME, 0.18F);
         s.capture(this.prefix + name + "_sword_followthrough", GAME, 0.37F);
         s.waitFor(name + "_sword_recovered", GAME, 0.15F, 6.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      }

      for (String squad : this.squads) {
         s.command(squad + "_equip_for_cast", GAME, 0.0F, "clover squad set @p " + squad);
         s.waitFor(squad + "_cast_robe_synced", GAME, 0.0F, 10.0F, mc -> ClientAppearances.effective(mc.player.getUUID()).squadRobe().equals("squad_" + squad));
         s.waitFor(squad + "_leap_slam", GAME, 0.0F, 60.0F, mc -> {
            long now = mc.level.getGameTime();
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
            if (cast == null) {
               if (now >= this.nextCastInput && mc.player.onGround()) {
                  HageQa.castPage(mc, "asta_demon_slayer_leap_slam");
                  this.nextCastInput = now + 12L;
               }

               return false;
            } else {
               return "asta_demon_slayer_leap_slam".equals(cast.moveId()) && now >= cast.startTick() + 7L;
            }
         });
         s.capture(this.prefix + squad + "_sword_cast", GAME, 0.0F);
         s.waitFor(squad + "_slam_finished", GAME, 0.1F, 12.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      }

      s.action("return_sword", GAME, 0.0F, (mc, audit) -> KeyMapping.click(BattleMode.slotKey(0).getKey()));
      s.waitFor("returned_to_book", GAME, 0.2F, 12.0F, mc -> !CloverUnrealSword.held(mc.player));
      s.action("restore_gear", GAME, 0.0F, (mc, audit) -> {
         CloverBookFloatRenderer.observeMotion(null);
         CharacterRenderer.observeFighterWeapons(null);
         if (BattleMode.on() != this.savedBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.savedHand);
            CloverMana.set(p, this.savedMana);
            return null;
         });
      });
   }

   private static void bind(ClientAudit.Script s, String edition) {
      s.action("close_book_before_" + edition, GAME, 0.0F, (mc, audit) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor("previous_book_at_belt_" + edition, GAME, 0.0F, 10.0F, mc -> !BattleMode.on() && !BattleMode.bookDrawn(mc.player));
      s.action("switch_to_" + edition, GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverGrimoires.Book book = CloverGrimoires.book(edition);
         CloverPlayerGrimoire.bind(p, book);
         if ("asta".equals(edition)) {
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
         }

         CloverPages.refresh(p);
         CloverMana.fill(p);
         return null;
      }));
      s.waitFor(edition + "_synced", GAME, 0.0F, 25.0F, mc -> available(mc, edition));
   }

   private static boolean available(Minecraft mc, String edition) {
      if (!CloverPlayerGrimoire.is(mc.player, edition)) {
         return false;
      } else if (!UnlockMoment.active()) {
         return true;
      } else {
         try {
            ClientAudit.Script.tapKey(mc, 257);
            return false;
         } catch (ReflectiveOperationException var3) {
            throw new IllegalStateException(var3);
         }
      }
   }
}
