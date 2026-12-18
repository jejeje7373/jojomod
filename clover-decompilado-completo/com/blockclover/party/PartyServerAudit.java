package com.blockclover.party;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldevent.WorldEvents;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class PartyServerAudit {
   static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final boolean ONLY_B = "B".equals(System.getenv("CLOVER_QA_PARTY_PART"));
   private static final boolean ONLY_W = "W".equals(System.getenv("CLOVER_QA_PARTY_PART"));
   private static final Pattern WAVE2_EVENT_MOVES = Pattern.compile(
      "^(vanilla_diamond_sword_hit|vanilla_sword_sweep|vanilla_bow_arrow|vanilla_splash_slowness|vanilla_lingering_harming_cloud|vanilla_bite_of_the_attackers_wolf|vanilla_sword_on_their_tamed_wolf|mars_talos_puppet_cluster|yuno_towering_tornado|revchi_iron_chain_binding|lotus_smoke_garden|magna_exploding_fireball_left_behind|mimosa_flowerbud_shot|noelle_water_shield|lotus_hermits_thick_smoke)$"
   );
   private static final Path RESTART = DIR.resolve("restart.json");
   private static final List<String> ROLES = List.of("A", "B", "C");
   private static final String CONNECT = "connect";
   private static String savedOfflineKeyB = "";
   private static final List<PartyServerAudit.Step> STEPS = new ArrayList<>();
   private static final Map<String, Object> checks = new LinkedHashMap<>();
   private static final Map<String, UUID> ids = new HashMap<>();
   private static final Map<String, Integer> seenNotices = new HashMap<>();
   private static MinecraftServer server;
   private static int at = -1;
   private static int since;
   private static boolean finished;
   private static String partyId = "";

   private PartyServerAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         boolean second = Files.exists(RESTART);
         if (second) {
            Map<?, ?> saved = read(RESTART);
            partyId = (String)saved.get("party");
            savedOfflineKeyB = saved.get("offlineKeyB") instanceof String s ? s : "";
            ((Map)saved.get("ids")).forEach((k, v) -> ids.put(k, UUID.fromString((String)v)));
            ((Map)saved.get("checks")).forEach((k, v) -> checks.put(k, v));
         }

         write(DIR.resolve(second ? "ready2" : "ready"), "ok");
         if (ONLY_W) {
            scriptWave2(second);
         } else {
            script(second);
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && !STEPS.isEmpty()) {
            try {
               tick();
            } catch (RuntimeException var2) {
               BlockClover.LOGGER.error("Party QA", var2);
               checks.put("exception", "FAIL " + var2);
               finish();
            }
         }
      });
   }

   private static void tick() {
      if (at < 0) {
         at = 0;
         begin();
      }

      PartyServerAudit.Step s = STEPS.get(at);
      since++;
      boolean ok = since >= s.min && s.ok.getAsBoolean();
      if (ok || since >= s.max) {
         String views = "A=" + view("A") + " B=" + view("B") + " C=" + view("C");
         checks.put(s.name, ok ? "pass" : "FAIL " + views);
         BlockClover.LOGGER.info("Party QA {}: {} after {} ticks", new Object[]{s.name, ok ? "pass" : "FAIL " + views, since});
         if (++at == STEPS.size()) {
            finish();
         } else if (!finished) {
            begin();
         }
      }
   }

   private static void begin() {
      since = 0;

      for (String r : ROLES) {
         seenNotices.put(r, notices(r).size());
      }

      STEPS.get(at).act.run();
   }

   private static void script(boolean second) {
      String a = "A";
      String b = "B";
      String c = "C";
      String tA = "PartyQaA:true";
      String tB = "PartyQaB:true";
      String tC = "PartyQaC:true";
      UUID stranger = UUID.fromString("00000000-0000-4000-8000-00000000beef");
      step("three_clients_join" + (second ? "_again" : ""), 60, 6000, () -> ROLES.forEach(r -> cmd(r, "connect")), () -> {
         for (String r : ROLES) {
            ServerPlayer p = player(r);
            if (p == null || !Boolean.TRUE.equals(view(r).get("connected"))) {
               return false;
            }

            ids.put(r, p.getUUID());
            p.setGameMode(GameType.SURVIVAL);
            CloverStats.setRace(p, "human", "commoner");
         }

         return true;
      });
      if (!second && !ONLY_B) {
         step(
            "invite_reaches_only_the_target",
            5,
            200,
            () -> send(a, PartyPayloads.Action.INVITE, b),
            () -> list(b, "in").equals(List.of("PartyQaA"))
               && list(a, "out").equals(List.of("PartyQaB"))
               && list(c, "in").isEmpty()
               && seconds(b) > 50
               && seconds(b) <= 60
               && book().incoming(ids.get(b), now()).size() == 1
         );
         step(
            "accept_forms_the_party_by_y_key",
            5,
            200,
            () -> cmd(b, "key_accept"),
            () -> party(a, tA, tB)
               && party(b, tA, tB)
               && party(c)
               && leads(a, a, b)
               && list(b, "in").isEmpty()
               && list(a, "out").isEmpty()
               && told(a, "toast.joined")
               && told(b, "toast.you_joined")
         );
         step("non_leader_cannot_invite", 10, 200, () -> send(b, PartyPayloads.Action.INVITE, c), () -> told(b, "result.not_leader") && list(c, "in").isEmpty());
         step("third_player_is_invited", 5, 200, () -> send(a, PartyPayloads.Action.INVITE, c), () -> list(c, "in").equals(List.of("PartyQaA")));
         step(
            "third_player_joins",
            5,
            200,
            () -> send(c, PartyPayloads.Action.ACCEPT, a),
            () -> party(a, tA, tB, tC) && party(b, tA, tB, tC) && party(c, tA, tB, tC) && leads(a, a, b, c)
         );

         for (PartyPayloads.Action act : List.of(PartyPayloads.Action.KICK, PartyPayloads.Action.PROMOTE, PartyPayloads.Action.DISBAND)) {
            step(
               "non_leader_cannot_" + act.name().toLowerCase(Locale.ROOT),
               10,
               60,
               () -> send(b, act, c),
               () -> told(b, "result.not_leader") && party(a, tA, tB, tC) && party(c, tA, tB, tC) && leads(a, a, b, c)
            );
         }

         step("make_leader", 5, 60, () -> send(a, PartyPayloads.Action.PROMOTE, b), () -> leads(b, a, b, c) && told(c, "toast.leader"));
         step("old_leader_cannot_kick", 10, 60, () -> send(a, PartyPayloads.Action.KICK, c), () -> told(a, "result.not_leader") && party(c, tA, tB, tC));
         step("lead_handed_back", 5, 60, () -> send(b, PartyPayloads.Action.PROMOTE, a), () -> leads(a, a, b, c));
         step(
            "two_kicks_at_once_keep_both_truces",
            5,
            60,
            () -> {
               send(a, PartyPayloads.Action.KICK, b);
               send(a, PartyPayloads.Action.KICK, c);
            },
            () -> party(a)
               && party(b)
               && party(c)
               && told(b, "toast.kicked_you")
               && told(c, "toast.kicked_you")
               && !Parties.canHarm(player(a), player(b))
               && !blow(a, b)
               && !blow(a, c)
         );
         step("invite_to_decline", 5, 200, () -> send(a, PartyPayloads.Action.INVITE, b), () -> list(b, "in").size() == 1);
         step(
            "decline_by_sneak_y_key", 5, 200, () -> cmd(b, "key_deny"), () -> list(b, "in").isEmpty() && list(a, "out").isEmpty() && told(a, "toast.declined")
         );
         step(
            "resend_refused_in_the_cooldown",
            10,
            60,
            () -> send(a, PartyPayloads.Action.INVITE, b),
            () -> told(a, "result.cooldown") && list(b, "in").isEmpty()
         );
         step("declined_wait", 640, 650, () -> {}, () -> true);
         step("resent_invite_arrives_after_30_s", 5, 60, () -> send(a, PartyPayloads.Action.INVITE, b), () -> list(b, "in").size() == 1);
         step("cancel", 5, 60, () -> send(a, PartyPayloads.Action.CANCEL, b), () -> list(b, "in").isEmpty() && list(a, "out").isEmpty());
         step(
            "cancel_does_not_reset_the_wait",
            10,
            60,
            () -> send(a, PartyPayloads.Action.INVITE, b),
            () -> told(a, "result.cooldown") && list(b, "in").isEmpty()
         );
         step("invite_before_block", 5, 60, () -> send(c, PartyPayloads.Action.INVITE, b), () -> list(b, "in").size() == 1);
         step(
            "block_hides_the_open_invite",
            15,
            60,
            () -> send(b, PartyPayloads.Action.BLOCK, c),
            () -> list(b, "in").isEmpty()
               && list(b, "blocked").equals(List.of("PartyQaC"))
               && list(c, "out").equals(List.of("PartyQaB"))
               && list(c, "blocked").isEmpty()
               && fresh(c).isEmpty()
         );
         step(
            "blocked_sender_is_told_the_invite_is_open",
            10,
            60,
            () -> send(c, PartyPayloads.Action.INVITE, b),
            () -> told(c, "result.already_invited") && list(b, "in").isEmpty()
         );
         step("blocker_cannot_invite_either", 10, 60, () -> send(b, PartyPayloads.Action.INVITE, c), () -> told(b, "result.blocked") && list(c, "in").isEmpty());
         step("blocked_sender_cancels", 5, 60, () -> send(c, PartyPayloads.Action.CANCEL, b), () -> list(c, "out").isEmpty());
         step("block_before_the_invite", 5, 60, () -> send(a, PartyPayloads.Action.BLOCK, b), () -> list(a, "blocked").equals(List.of("PartyQaB")));
         step(
            "blocked_sender_sees_a_normal_invite",
            20,
            60,
            () -> send(b, PartyPayloads.Action.INVITE, a),
            () -> fresh(b).equals(List.of("blockclover.party.toast.invited"))
               && list(b, "out").equals(List.of("PartyQaA"))
               && list(a, "in").isEmpty()
               && fresh(a).isEmpty()
         );
         step(
            "hidden_invite_cannot_be_accepted",
            10,
            60,
            () -> send(a, PartyPayloads.Action.ACCEPT, b),
            () -> told(a, "result.no_invite") && party(a) && party(b)
         );
         step("unblock", 5, 60, () -> {
            send(a, PartyPayloads.Action.UNBLOCK, b);
            send(b, PartyPayloads.Action.UNBLOCK, c);
         }, () -> list(a, "blocked").isEmpty() && list(b, "blocked").isEmpty());
         step("hidden_invite_cancelled", 5, 60, () -> send(b, PartyPayloads.Action.CANCEL, a), () -> list(b, "out").isEmpty() && list(a, "in").isEmpty());
         step("spectator_gets_not_now", 10, 60, () -> {
            player(b).setGameMode(GameType.SPECTATOR);
            send(b, PartyPayloads.Action.INVITE, c);
         }, () -> told(b, "result.not_now") && list(c, "in").isEmpty());
         step(
            "spectator_is_not_invitable", 10, 60, () -> send(c, PartyPayloads.Action.INVITE, b), () -> told(c, "result.not_online") && list(b, "in").isEmpty()
         );
         step("dead_player_gets_not_now", 20, 100, () -> {
            player(b).setGameMode(GameType.SURVIVAL);
            cmd(b, "stay_dead true");
            player(b).kill(player(b).level());
            send(b, PartyPayloads.Action.INVITE, c);
         }, () -> told(b, "result.not_now") && list(c, "in").isEmpty());
         step("respawned", 5, 200, () -> cmd(b, "stay_dead false"), () -> player(b).isAlive());
         step("wait_for_a_to_b", 640, 650, () -> {}, () -> true);
         step("size_two", 30, 80, () -> size(2), () -> book().size() == 2);
         step("two_invites_out", 5, 60, () -> {
            send(a, PartyPayloads.Action.INVITE, b);
            send(a, PartyPayloads.Action.INVITE, c);
         }, () -> list(b, "in").size() == 1 && list(c, "in").size() == 1 && list(a, "out").size() == 2);
         step(
            "full_party_drops_the_other_invite",
            5,
            60,
            () -> send(b, PartyPayloads.Action.ACCEPT, a),
            () -> party(a, tA, tB) && list(c, "in").isEmpty() && list(a, "out").isEmpty()
         );
         step("full_party_cannot_invite", 10, 60, () -> send(a, PartyPayloads.Action.INVITE, c), () -> told(a, "result.full") && list(c, "in").isEmpty());
         step("size_four_again", 30, 80, () -> size(4), () -> book().size() == 4);
         step(
            "member_disconnects",
            10,
            200,
            () -> cmd(b, "disconnect"),
            () -> player(b) == null
               && party(a, tA, "PartyQaB:false")
               && uuid(a, "leader").equals(ids.get(a))
               && book().partyOf(ids.get(a)).map(p -> p.leader().equals(ids.get(a)) && p.members().equals(List.of(ids.get(a), ids.get(b)))).orElse(false)
         );
         step("member_reconnects_into_the_party", 10, 1200, () -> cmd(b, "connect"), () -> party(a, tA, tB) && party(b, tA, tB) && leads(a, a, b));
         step("wait_for_a_to_c", 640, 650, () -> {}, () -> true);
         step("back_in_invite_c", 5, 60, () -> send(a, PartyPayloads.Action.INVITE, c), () -> list(c, "in").size() == 1);
         step("back_in_c_joins", 5, 60, () -> send(c, PartyPayloads.Action.ACCEPT, a), () -> party(c, tA, tB, tC));
         step(
            "leader_disconnects_and_keeps_the_lead",
            1100,
            1110,
            () -> cmd(a, "disconnect"),
            () -> party(b, "PartyQaA:false", tB, tC) && uuid(b, "leader").equals(ids.get(a))
         );
         step(
            "lead_passes_after_60_s",
            1,
            240,
            () -> {},
            () -> uuid(b, "leader").equals(ids.get(b)) && uuid(c, "leader").equals(ids.get(b)) && party(c, "PartyQaA:false", tB, tC)
         );
         step("old_leader_returns_as_member", 10, 1200, () -> cmd(a, "connect"), () -> party(a, tA, tB, tC) && leads(b, a, b, c));
         step(
            "kick",
            5,
            200,
            () -> send(b, PartyPayloads.Action.KICK, c),
            () -> party(c)
               && party(a, tA, tB)
               && party(b, tA, tB)
               && told(c, "toast.kicked_you")
               && told(a, "toast.kicked")
               && !Parties.canHarm(player(b), player(c))
         );
         step(
            "leave_ends_a_party_of_two",
            5,
            60,
            () -> send(a, PartyPayloads.Action.LEAVE, a),
            () -> party(a) && party(b) && book().parties().isEmpty() && told(b, "toast.left")
         );
         step("a_invites_b_again", 5, 60, () -> send(a, PartyPayloads.Action.INVITE, b), () -> list(b, "in").size() == 1);
         step("b_accepts_again", 5, 60, () -> send(b, PartyPayloads.Action.ACCEPT, a), () -> party(a, tA, tB));
         step("outsider_c_gets_a_card", 5, 60, () -> send(a, PartyPayloads.Action.INVITE, c), () -> list(c, "in").equals(List.of("PartyQaA")));
         step(
            "promote_clears_the_outsiders_card",
            5,
            60,
            () -> send(a, PartyPayloads.Action.PROMOTE, b),
            () -> leads(b, a, b) && list(c, "in").isEmpty() && list(a, "out").isEmpty()
         );
         step("leader_b_invites_outsider_c", 5, 60, () -> send(b, PartyPayloads.Action.INVITE, c), () -> list(c, "in").equals(List.of("PartyQaB")));
         step(
            "disband_clears_the_outsiders_card",
            5,
            60,
            () -> send(b, PartyPayloads.Action.DISBAND, b),
            () -> party(a)
               && party(b)
               && list(c, "in").isEmpty()
               && list(b, "out").isEmpty()
               && told(a, "toast.disbanded")
               && !Parties.canHarm(player(a), player(b))
         );
         step("truces_over", 110, 120, () -> {}, () -> Parties.canHarm(player(a), player(b)) && Parties.canHarm(player(b), player(c)));
         step("invite_to_expire", 5, 60, () -> send(c, PartyPayloads.Action.INVITE, a), () -> list(a, "in").equals(List.of("PartyQaC")));
         step("accept_refused_in_a_fight", 10, 60, () -> {
            blow(b, a);
            send(a, PartyPayloads.Action.ACCEPT, c);
         }, () -> told(a, "result.fighting") && list(a, "in").equals(List.of("PartyQaC")) && party(a) && party(c));
         step(
            "invite_expires_after_60_s",
            1150,
            1320,
            () -> {},
            () -> list(a, "in").isEmpty() && list(c, "out").isEmpty() && book().incoming(ids.get(a), now()).isEmpty()
         );
         step(
            "expired_invite_cannot_be_accepted",
            10,
            60,
            () -> send(a, PartyPayloads.Action.ACCEPT, c),
            () -> (told(a, "result.no_invite") || told(a, "result.expired")) && party(a) && party(c)
         );
         step(
            "ignored_invite_has_the_cooldown",
            10,
            60,
            () -> send(c, PartyPayloads.Action.INVITE, a),
            () -> told(c, "result.cooldown") && list(a, "in").isEmpty()
         );
         step("garbage_action_ids_ignored", 20, 60, () -> {
            for (int id : new int[]{-1, 11, 999, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
               cmd(a, "raw " + id + " " + ids.get(b));
            }
         }, () -> fresh(a).isEmpty() && untouched());

         for (PartyPayloads.Action act : List.of(
            PartyPayloads.Action.INVITE,
            PartyPayloads.Action.ACCEPT,
            PartyPayloads.Action.DECLINE,
            PartyPayloads.Action.CANCEL,
            PartyPayloads.Action.KICK,
            PartyPayloads.Action.PROMOTE,
            PartyPayloads.Action.BLOCK,
            PartyPayloads.Action.UNBLOCK
         )) {
            step(
               "unknown_target_" + act.name().toLowerCase(Locale.ROOT),
               15,
               60,
               () -> cmd(a, "send " + act + " " + stranger + " 1"),
               PartyServerAudit::untouched
            );
         }

         step("cannot_invite_yourself", 10, 60, () -> send(a, PartyPayloads.Action.INVITE, a), () -> told(a, "result.self") && untouched());
         step("bucket_refills", 60, 70, () -> {}, () -> true);
         step(
            "burst_of_50_is_rate_limited",
            40,
            60,
            () -> cmd(a, "send INVITE " + ids.get(b) + " 50"),
            () -> fresh(a).size() >= 10 && fresh(a).size() <= 12 && list(b, "in").size() == 1
         );
         step("sender_still_works_after_the_burst", 5, 60, () -> send(b, PartyPayloads.Action.ACCEPT, a), () -> party(a, tA, tB) && leads(a, a, b));
         step("c_blocks_a_before_the_restart", 5, 60, () -> send(c, PartyPayloads.Action.BLOCK, a), () -> list(c, "blocked").equals(List.of("PartyQaA")));
         STEPS.add(new PartyServerAudit.Step("server_stops_for_the_restart", 1, 40, PartyServerAudit::restart, () -> true));
      } else {
         if (second) {
            step(
               "restart_keeps_the_party",
               5,
               100,
               () -> {},
               () -> party(a, tA, tB)
                  && party(b, tA, tB)
                  && party(c)
                  && leads(a, a, b)
                  && Parties.partyId(player(a)).map(UUID::toString).orElse("").equals(partyId)
            );
            step("restart_keeps_the_block_list", 5, 100, () -> {}, () -> list(c, "blocked").equals(List.of("PartyQaA")) && list(a, "blocked").isEmpty());
            step(
               "block_still_works_after_the_restart",
               10,
               60,
               () -> send(a, PartyPayloads.Action.INVITE, c),
               () -> told(a, "toast.invited") && list(c, "in").isEmpty() && list(a, "out").equals(List.of("PartyQaC"))
            );
            step("hidden_invite_taken_back", 5, 60, () -> send(a, PartyPayloads.Action.CANCEL, c), () -> list(a, "out").isEmpty());
         } else {
            step("b_invited", 5, 60, () -> send(a, PartyPayloads.Action.INVITE, b), () -> list(b, "in").size() == 1);
            step("b_in_the_party", 5, 60, () -> send(b, PartyPayloads.Action.ACCEPT, a), () -> party(a, tA, tB));
         }

         STEPS.add(
            new PartyServerAudit.Step(
               "friendly_fire_table", 1, 108000, () -> PartyFriendlyFire.begin(server, true), () -> PartyFriendlyFire.tick(player(a), player(b), player(c))
            )
         );
         step("truce_for_5_s_after_leaving", 2, 60, () -> {
            player(b).invulnerableTime = 0;
            send(b, PartyPayloads.Action.LEAVE, b);
         }, () -> party(a) && party(b) && !Parties.canHarm(player(a), player(b)) && Parties.canHarm(player(a), player(c)) && !blow(a, b));
         step("truce_ends", 95, 200, () -> {}, () -> Parties.canHarm(player(a), player(b)) && blow(a, b));
         STEPS.add(
            new PartyServerAudit.Step(
               "b_can_be_hurt_again_after_leaving",
               1,
               6000,
               () -> PartyFriendlyFire.begin(server, false),
               () -> PartyFriendlyFire.tick(player(a), player(b), player(c))
            )
         );
      }
   }

   private static void scriptWave2(boolean second) {
      String a = "A";
      String b = "B";
      String c = "C";
      String tA = "PartyQaA:true";
      String tB = "PartyQaB:true";
      String tC = "PartyQaC:true";
      if (second) {
         step("wave2_ac_rejoin_b_stays_offline", 60, 6000, () -> {
            cmd(a, "connect");
            cmd(c, "connect");
         }, () -> {
            for (String r : List.of(a, c)) {
               ServerPlayer p = player(r);
               if (p == null || !Boolean.TRUE.equals(view(r).get("connected"))) {
                  return false;
               }

               p.setGameMode(GameType.SURVIVAL);
            }

            return player(b) == null;
         });
         step(
            "wave2_offline_member_keeps_saved_portrait_after_restart",
            20,
            200,
            () -> {},
            () -> party(a, tA, "PartyQaB:false", tC) && portraitMatches(a, ids.get(b), savedOfflineKeyB, true) && topRightFramesCheck(a, 2)
         );
         step("wave2_capture_offline_after_restart", 130, 240, () -> {}, () -> true);
         step(
            "wave2_take_offline_after_restart_shot",
            5,
            120,
            () -> cmd(a, "capture wave2_offline_after_restart"),
            () -> captured(a, "wave2_offline_after_restart")
         );
      } else {
         step("wave2_three_clients_join", 60, 6000, () -> ROLES.forEach(r -> cmd(r, "connect")), () -> {
            for (String r : ROLES) {
               ServerPlayer p = player(r);
               if (p == null || !Boolean.TRUE.equals(view(r).get("connected"))) {
                  return false;
               }

               ids.put(r, p.getUUID());
               p.setGameMode(GameType.SURVIVAL);
               CloverStats.setLevel(p, 10);
            }

            return true;
         });
         step(
            "wave2_portraits_near_distinct_looks",
            20,
            200,
            () -> {
               CloverStats.setRace(player(a), "devil", "commoner");
               CloverAppearances.set(player(a), CloverAppearanceRules.defaults().with("hairColor", "black").with("eyeColor", "amber"));
               Squads.set(player(a), "black_bulls");
               CloverStats.setRace(player(b), "witch", "noble");
               CloverAppearances.set(player(b), CloverAppearanceRules.defaults().with("hairColor", "silver").with("eyeColor", "violet"));
               Squads.set(player(b), null);
               CloverStats.setRace(player(c), "elf", "royal");
               CloverAppearances.set(player(c), CloverAppearanceRules.defaults().with("hairColor", "blonde").with("eyeColor", "green"));
               Squads.set(player(c), "golden_dawn");
            },
            () -> {
               String keyA = keyStr(PlayerPortraitKey.of(player(a)));
               String keyB = keyStr(PlayerPortraitKey.of(player(b)));
               String keyC = keyStr(PlayerPortraitKey.of(player(c)));
               return !keyA.equals(keyB)
                  && !keyB.equals(keyC)
                  && portraitMatches(a, ids.get(a), keyA, false)
                  && portraitMatches(a, ids.get(b), keyB, false)
                  && portraitMatches(a, ids.get(c), keyC, false);
            }
         );
         step("wave2_portrait_synced_when_far_away", 30, 160, () -> {
            ServerPlayer pb = player(b);
            pb.teleportTo(pb.level(), pb.getX() + 260.0, pb.getY(), pb.getZ(), Set.of(), 0.0F, 0.0F, true);
         }, () -> player(a).distanceTo(player(b)) > 200.0F && portraitMatches(a, ids.get(b), keyStr(PlayerPortraitKey.of(player(b))), false));
         step("wave2_portrait_synced_and_live_updated_across_dimensions", 30, 200, () -> {
            ServerPlayer pb = player(b);
            ServerLevel otherDim = player(a).level() == server.overworld() ? server.getLevel(HageWorld.LEVEL) : server.overworld();
            if (otherDim == null) {
               throw new IllegalStateException("Target dimension missing");
            } else {
               pb.teleportTo(otherDim, 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
               CloverAppearance updated = CloverAppearances.stored(pb).with("hairColor", "rose_pink");
               CloverAppearances.set(pb, updated);
               savedOfflineKeyB = keyStr(PlayerPortraitKey.of(pb));
            }
         }, () -> !player(b).level().dimension().equals(player(a).level().dimension()) && portraitMatches(a, ids.get(b), savedOfflineKeyB, false));
         step("wave2_return_b_to_overworld", 20, 160, () -> {
            ServerPlayer pa = player(a);
            player(b).teleportTo(pa.level(), pa.getX() + 3.0, pa.getY(), pa.getZ(), Set.of(), 0.0F, 0.0F, true);
         }, () -> player(b).level() == player(a).level());
         step(
            "wave2_world_event_enlist_ab_without_party",
            20,
            200,
            () -> {
               WorldEvents.qaStartRally(server, "herd_break", 9001L, 12000);
               cmd(a, "cmd cloverevent join");
               cmd(b, "cmd cloverevent join");
            },
            () -> !Parties.together(player(a), player(b))
               && WorldEvents.allied(player(a), player(b))
               && !WorldEvents.allied(player(a), player(c))
               && !Parties.canHarm(player(a), player(b))
               && Parties.canHarm(player(a), player(c))
               && player(a).isAlliedTo(player(b))
               && !player(a).isAlliedTo(player(c))
               && eventAllied(a, ids.get(b))
               && !eventAllied(a, ids.get(c))
               && eventAllied(b, ids.get(a))
         );
         step(
            "wave2_pvp_escape_enlist_refused_for_c",
            15,
            160,
            () -> {
               blow(c, a);
               cmd(c, "cmd cloverevent join");
            },
            () -> !WorldEvents.allied(player(a), player(c))
               && !WorldEvents.allied(player(b), player(c))
               && fresh(c).contains("worldevent.blockclover.pvp_combat")
         );
         STEPS.add(
            new PartyServerAudit.Step(
               "wave2_world_event_friendly_fire_and_heals_without_party",
               1,
               24000,
               () -> PartyFriendlyFire.begin(server, true, WAVE2_EVENT_MOVES),
               () -> PartyFriendlyFire.tick(player(a), player(b), player(c))
            )
         );
         step("wave2_world_event_leave_starts_5s_truce", 10, 120, () -> {
            player(b).invulnerableTime = 0;
            cmd(b, "cmd cloverevent leave");
         }, () -> !WorldEvents.allied(player(a), player(b)) && !Parties.canHarm(player(a), player(b)) && !blow(a, b) && !eventAllied(b, ids.get(a)));
         step("wave2_world_event_truce_ends_and_damage_resumes", 105, 220, () -> {}, () -> Parties.canHarm(player(a), player(b)) && blow(a, b));
         step("wave2_clear_rally", 10, 60, WorldEvents::qaClearRally, () -> true);
         step("wave2_pvp_cooldown_before_party", 210, 220, () -> {}, () -> true);
         step("wave2_form_party_abc", 15, 160, () -> {
            send(a, PartyPayloads.Action.INVITE, b);
            send(a, PartyPayloads.Action.INVITE, c);
         }, () -> list(b, "in").equals(List.of("PartyQaA")) && list(c, "in").equals(List.of("PartyQaA")));
         step("wave2_b_accept_party", 15, 160, () -> send(b, PartyPayloads.Action.ACCEPT, a), () -> party(a, tA, tB) && party(b, tA, tB));
         step(
            "wave2_c_accept_party",
            15,
            160,
            () -> send(c, PartyPayloads.Action.ACCEPT, a),
            () -> party(a, tA, tB, tC) && party(b, tA, tB, tC) && party(c, tA, tB, tC)
         );
         step(
            "wave2_top_right_frames_and_8_member_config",
            30,
            200,
            () -> size(8),
            () -> num(a, "partySize") == 8
               && topRightFramesCheck(a, 2)
               && portraitMatches(a, ids.get(b), savedOfflineKeyB, true)
               && portraitMatches(a, ids.get(c), keyStr(PlayerPortraitKey.of(player(c))), true)
         );
         step("wave2_capture_hud_top_right", 10, 120, () -> cmd(a, "capture wave2_hud_top_right"), () -> captured(a, "wave2_hud_top_right"));
         step("wave2_open_party_tab_and_capture", 20, 160, () -> cmd(a, "open_party"), () -> true);
         step("wave2_capture_party_tab", 10, 120, () -> cmd(a, "capture wave2_party_tab"), () -> captured(a, "wave2_party_tab"));
         step("wave2_close_party_tab_and_restore_size", 10, 80, () -> {
            cmd(a, "close_screen");
            size(4);
         }, () -> book().size() == 4);
         step("wave2_b_disconnects_before_restart", 10, 200, () -> cmd(b, "disconnect"), () -> player(b) == null && party(a, tA, "PartyQaB:false", tC));
         STEPS.add(new PartyServerAudit.Step("wave2_server_stops_for_restart", 1, 40, PartyServerAudit::restart, () -> true));
      }
   }

   private static String keyStr(PlayerPortraitKey key) {
      return key.lo() + ":" + key.hi();
   }

   private static boolean portraitMatches(String role, UUID subject, String expectedLoHi, boolean requireReady) {
      if (view(role).get("portraits") instanceof Map<?, ?> map) {
         if (map.get(subject.toString()) instanceof String s) {
            return requireReady ? s.equals(expectedLoHi + ":true") : s.startsWith(expectedLoHi + ":");
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean eventAllied(String role, UUID other) {
      return view(role).get("eventAllied") instanceof Map<?, ?> map ? Boolean.TRUE.equals(map.get(other.toString())) : false;
   }

   private static int num(String role, String key) {
      return view(role).get(key) instanceof Number n ? n.intValue() : -1;
   }

   private static boolean captured(String role, String name) {
      return list(role, "captures").contains(name);
   }

   private static boolean topRightFramesCheck(String role, int expectedVisible) {
      if (num(role, "partyFramesBottom") == 0 && num(role, "partyFramesVisible") == expectedVisible) {
         if (view(role).get("partyFramesRect") instanceof String rect && !rect.isEmpty()) {
            String[] parts = rect.split(",");
            if (parts.length != 4) {
               return false;
            } else {
               int x = Integer.parseInt(parts[0]);
               int y = Integer.parseInt(parts[1]);
               int w = Integer.parseInt(parts[2]);
               int h = Integer.parseInt(parts[3]);
               int cols = num(role, "screenCols");
               int rows = num(role, "screenRows");
               return cols > 0 && rows > 0 && x + w == cols - 6 && y >= 6 && y + h <= rows - 10;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void step(String name, int min, int max, Runnable act, BooleanSupplier ok) {
      STEPS.add(new PartyServerAudit.Step(name, min, max, act, ok));
   }

   private static boolean blow(String from, String to) {
      ServerPlayer hit = player(to);
      float health = hit.getHealth();
      hit.invulnerableTime = 0;
      hit.hurtServer(hit.level(), hit.damageSources().playerAttack(player(from)), 1.0F);
      return hit.getHealth() < health;
   }

   private static void size(int size) {
      ConfigValue<Integer> value = (ConfigValue<Integer>)CloverServerConfig.SPEC.getValues().get(List.of("parties", "size"));
      value.set(size);
   }

   private static PartyBook book() {
      PartyBook book = Parties.book();
      if (book == null) {
         throw new IllegalStateException("No party book");
      } else {
         return book;
      }
   }

   private static long now() {
      return System.currentTimeMillis();
   }

   private static ServerPlayer player(String role) {
      return server.getPlayerList().getPlayerByName("PartyQa" + role);
   }

   private static void send(String role, PartyPayloads.Action action, String target) {
      cmd(role, "send " + action + " " + ids.get(target) + " 1");
   }

   private static Map<?, ?> view(String role) {
      try {
         Path file = DIR.resolve("view_" + role + ".json");
         Map<?, ?> view = Files.exists(file) ? (Map)new Gson().fromJson(Files.readString(file), Map.class) : null;
         return view == null ? Map.of() : view;
      } catch (IOException var3) {
         return Map.of();
      }
   }

   private static List<?> list(String role, String key) {
      return view(role).get(key) instanceof List<?> l ? l : List.of("?");
   }

   private static int seconds(String role) {
      return list(role, "seconds").stream().mapToInt(s -> ((Number)s).intValue()).max().orElse(-1);
   }

   private static UUID uuid(String role, String key) {
      return view(role).get(key) instanceof String s ? UUID.fromString(s) : new UUID(1L, 1L);
   }

   private static boolean party(String role, String... members) {
      return list(role, "members").equals(Arrays.asList(members));
   }

   private static boolean leads(String leader, String... members) {
      PartyBook.Party p = book().partyOf(ids.get(leader)).orElse(null);
      return p != null
         && p.leader().equals(ids.get(leader))
         && p.members().equals(Arrays.stream(members).map(ids::get).toList())
         && Arrays.stream(members).allMatch(m -> uuid(m, "leader").equals(ids.get(leader)));
   }

   private static List<?> notices(String role) {
      return view(role).get("notices") instanceof List<?> l ? l : List.of();
   }

   private static List<?> fresh(String role) {
      List<?> all = notices(role);
      return all.subList(Math.min(all.size(), seenNotices.getOrDefault(role, 0)), all.size());
   }

   private static boolean told(String role, String key) {
      return fresh(role).contains("blockclover.party." + key);
   }

   private static boolean untouched() {
      return player("A") != null
         && book().parties().isEmpty()
         && book().blocks().isEmpty()
         && ROLES.stream().allMatch(r -> party(r) && list(r, "in").isEmpty() && list(r, "out").isEmpty() && list(r, "blocked").isEmpty());
   }

   private static void cmd(String role, String line) {
      try {
         Files.writeString(DIR.resolve("cmd_" + role + ".txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static Map<?, ?> read(Path file) {
      try {
         return (Map<?, ?>)new Gson().fromJson(Files.readString(file), Map.class);
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   static void write(Path file, String text) {
      try {
         Files.createDirectories(file.toAbsolutePath().getParent());
         Files.writeString(file, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void restart() {
      Map<String, Object> saved = new LinkedHashMap<>();
      saved.put("party", Parties.partyId(player("A")).map(UUID::toString).orElse("none"));
      saved.put("offlineKeyB", savedOfflineKeyB);
      saved.put("ids", ids.entrySet().stream().collect(Collectors.toMap(Entry::getKey, e -> ((UUID)e.getValue()).toString())));
      saved.put("checks", checks);
      write(RESTART, new GsonBuilder().setPrettyPrinting().create().toJson(saved));
      report("passed");
      finished = true;
      server.halt(false);
   }

   private static void finish() {
      finished = true;
      boolean passed = checks.values().stream().allMatch("pass"::equals) && PartyFriendlyFire.passed();
      report(passed ? "passed" : "failed");
      write(DIR.resolve("done"), "ok");
      server.halt(false);
   }

   private static void report(String status) {
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", status);
      report.put("passed", checks.values().stream().filter("pass"::equals).count());
      report.put("checks", checks);
      report.put("friendly_fire", PartyFriendlyFire.rows());
      write(
         Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json")),
         new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(report)
      );
   }

   private record Step(String name, int min, int max, Runnable act, BooleanSupplier ok) {
   }
}
