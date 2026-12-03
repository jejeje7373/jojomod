package net.arna.jcraft.common.minigame.card.texasholdem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.minigame.AbstractWager;
import net.arna.jcraft.common.minigame.ImmutableWager;
import net.arna.jcraft.common.minigame.Wager;
import net.arna.jcraft.common.minigame.card.Card;
import net.arna.jcraft.common.minigame.card.Rank;
import net.arna.jcraft.common.minigame.card.Suit;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

public final class Engine {
   public static final Comparator<Card> RANK_COMPARATOR = Rank.createComparator(true).reversed();
   public static final Comparator<Collection<Card>> HAND_COMPARATOR = (hand1, hand2) -> {
      Engine.HandEvaluator[] handEvaluators = Engine.HandEvaluator.values();

      for (int index = handEvaluators.length - 1; index >= 0; index--) {
         Optional<List<Rank>> hand1Val = handEvaluators[index].apply(hand1);
         Optional<List<Rank>> hand2Val = handEvaluators[index].apply(hand2);
         if (hand1Val.isEmpty() && hand2Val.isPresent()) {
            return 1;
         }

         if (hand1Val.isPresent() && hand2Val.isEmpty()) {
            return -1;
         }

         if (!hand1Val.isEmpty()) {
            List<Rank> hand1ranks = hand1Val.get();
            List<Rank> hand2ranks = hand2Val.get();
            if (hand1ranks.size() != hand2ranks.size()) {
               JCraft.LOGGER
                  .error(String.format("Hands %s and %s lead to differently sized results in evaluator %s!", hand1, hand2, handEvaluators[index].name()));
               return 0;
            }

            Iterator<Rank> hand1it = hand1ranks.iterator();
            Iterator<Rank> hand2it = hand2ranks.iterator();

            while (hand1it.hasNext()) {
               Rank current1 = hand1it.next();
               Rank current2 = hand2it.next();
               if (current1.pokerValue() < current2.pokerValue()) {
                  return 1;
               }

               if (current1.pokerValue() > current2.pokerValue()) {
                  return -1;
               }
            }

            return 0;
         }
      }

      JCraft.LOGGER.error(String.format("Hands %s and %s can't even be compared with HIGH_CARD!", hand1, hand2));
      return 0;
   };
   private final int playerCount;
   private final List<Wager> wagers;
   private final List<ImmutableWager> currentRaises;
   private final List<List<Card>> pockets;
   private Wager pot = new Wager();
   private boolean potChanged;
   private Phase phase = Phase.PRE_POCKET;
   private Integer bigBlindPlayer;
   private ImmutableWager bigBlind;
   private ImmutableWager currentRaise = ImmutableWager.EMPTY;
   private final List<Card> deck = Card.createPokerDeck();
   private final List<Card> burn = new ArrayList<>(3);
   private final List<Card> community = new ArrayList<>(5);

   public Engine(int playerCount) {
      if (playerCount < 2) {
         throw new IllegalArgumentException(String.format("At least 2 players are needed, %d is too few!", playerCount));
      } else if (playerCount > 22) {
         throw new IllegalArgumentException(String.format("%d is too many players!", playerCount));
      } else {
         this.playerCount = playerCount;
         this.wagers = new ArrayList<>(playerCount);
         this.resetPlayerWagers();
         this.pockets = new ArrayList<>(playerCount);
         this.resetPockets();
         this.currentRaises = new ArrayList<>(playerCount);
         this.resetPlayerCurrentRaises();
      }
   }

   public int playerCount() {
      return this.playerCount;
   }

   public void resetPlayerWagers() {
      this.wagers.clear();

      for (int player = 0; player < this.playerCount; player++) {
         this.wagers.add(new Wager());
      }
   }

   @NonNull
   public ImmutableWager getWager(int player) {
      return new ImmutableWager(this.wagers.get(player));
   }

   public void resetPlayerCurrentRaises() {
      this.currentRaises.clear();

      for (int player = 0; player < this.playerCount; player++) {
         this.currentRaises.add(ImmutableWager.EMPTY);
      }
   }

   public void raise(int player, @NonNull ImmutableWager raise) {
      if (raise == null) {
         throw new NullPointerException("raise is marked non-null but is null");
      } else if (!raise.expands(this.currentRaise)) {
         throw new IllegalArgumentException(String.format("%s is not an expansion of %s!", raise, this.currentRaise));
      } else {
         this.currentRaises.set(player, raise);
         this.currentRaise = raise;
         this.potChanged = true;
      }
   }

   public void raiseCallFoldFinished() {
      for (int player = 0; player < this.playerCount; player++) {
         this.wagers.set(player, Wager.sum(this.wagers.get(player), this.currentRaises.get(player)));
      }

      this.resetPlayerCurrentRaises();
   }

   public void resetPockets() {
      this.pockets.clear();

      for (int player = 0; player < this.playerCount; player++) {
         this.pockets.add(new ArrayList<>(2));
      }
   }

   public void calculatePot() {
      this.pot = Wager.sum(Wager.sum(this.wagers), Wager.sum(this.currentRaises));
      this.pot.sort();
   }

   @NonNull
   public ImmutableWager getPot() {
      if (this.potChanged) {
         this.calculatePot();
         this.potChanged = false;
      }

      return new ImmutableWager(this.pot);
   }

   @NonNull
   public Optional<ImmutableWager> getBigBlind() {
      return this.bigBlind == null ? Optional.empty() : Optional.of(this.bigBlind);
   }

   public boolean setBigBlind(int player, @NonNull AbstractWager bigBlind) {
      if (bigBlind == null) {
         throw new NullPointerException("bigBlind is marked non-null but is null");
      } else if (this.bigBlind != null) {
         return false;
      } else {
         this.bigBlind = new ImmutableWager(bigBlind);
         this.bigBlindPlayer = player;
         this.raise(this.bigBlindPlayer, this.bigBlind);
         return true;
      }
   }

   public void dealPockets() {
      if (this.bigBlindPlayer == null) {
         throw new IllegalStateException("Big Blind wasn't set!");
      } else if (this.phase != Phase.PRE_POCKET) {
         throw new IllegalStateException("Wrong phase " + this.phase.name() + " to deal pockets!");
      } else {
         this.phase = Phase.POCKET;
         Collections.shuffle(this.deck);
         int smallBlindPlayer = this.bigBlindPlayer == 0 ? this.playerCount - 1 : this.bigBlindPlayer - 1;

         for (int i = 0; i < 2 * this.playerCount; i++) {
            this.pockets.get((smallBlindPlayer + i) % this.playerCount).add(this.deck.remove(this.deck.size() - 1));
         }

         this.phase = Phase.PRE_FLOP;
      }
   }

   public List<Card> viewCommunity() {
      return Collections.unmodifiableList(this.community);
   }

   public void dealFlop() {
      if (this.phase != Phase.PRE_FLOP) {
         throw new IllegalStateException("Wrong phase " + this.phase.name() + " to deal flop!");
      } else {
         this.phase = Phase.FLOP;
         this.burn.add(this.deck.remove(this.deck.size() - 1));

         for (int i = 0; i < 3; i++) {
            this.community.add(this.deck.remove(this.deck.size() - 1));
         }

         this.phase = Phase.PRE_TURN;
      }
   }

   public void dealTurn() {
      if (this.phase != Phase.PRE_TURN) {
         throw new IllegalStateException("Wrong phase " + this.phase.name() + " to deal turn!");
      } else {
         this.phase = Phase.TURN;
         this.burn.add(this.deck.remove(this.deck.size() - 1));
         this.community.add(this.deck.remove(this.deck.size() - 1));
         this.phase = Phase.PRE_RIVER;
      }
   }

   public void dealRiver() {
      if (this.phase != Phase.PRE_RIVER) {
         throw new IllegalStateException("Wrong phase " + this.phase.name() + " to deal river!");
      } else {
         this.phase = Phase.RIVER;
         this.burn.add(this.deck.remove(this.deck.size() - 1));
         this.community.add(this.deck.remove(this.deck.size() - 1));
         this.phase = Phase.PRE_END;
      }
   }

   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         ListIterator<Wager> wagersIt = this.wagers.listIterator();

         for (Tag wagerTag : tag.getList("wagers", 10)) {
            wagersIt.next().readFromNbt((CompoundTag)wagerTag);
         }

         ListIterator<ImmutableWager> currentRaisesIt = this.currentRaises.listIterator();

         for (Tag currentRaiseTag : tag.getList("current_raises", 10)) {
            Wager currentRaise = new Wager();
            currentRaise.readFromNbt((CompoundTag)currentRaiseTag);
            currentRaisesIt.next();
            currentRaisesIt.set(new ImmutableWager(currentRaise));
         }

         this.potChanged = true;
         CompoundTag bigBlindTag = tag.getCompound("big_blind");
         Wager bigBlind = new Wager();
         bigBlind.readFromNbt(bigBlindTag);
         this.bigBlind = new ImmutableWager(bigBlind);
         this.bigBlindPlayer = tag.getInt("big_blind_player");
         CompoundTag currentRaiseTag = tag.getCompound("current_raise");
         Wager currentRaise = new Wager();
         currentRaise.readFromNbt(currentRaiseTag);
         this.currentRaise = new ImmutableWager(currentRaise);
         this.resetPockets();
         Iterator<List<Card>> pocketsIt = this.pockets.iterator();

         for (Tag pocketTag : tag.getList("pockets", 9)) {
            List<Card> pocket = pocketsIt.next();

            for (Tag card : (ListTag)pocketTag) {
               pocket.add(Card.decode(((IntTag)card).getAsInt()));
            }
         }

         for (Tag burnCardTag : tag.getList("burn", 3)) {
            this.burn.add(Card.decode(((IntTag)burnCardTag).getAsInt()));
         }

         for (Tag communityCardTag : tag.getList("community", 3)) {
            this.community.add(Card.decode(((IntTag)communityCardTag).getAsInt()));
         }

         for (Tag deckCardTag : tag.getList("deck", 3)) {
            this.deck.add(Card.decode(((IntTag)deckCardTag).getAsInt()));
         }

         this.phase = Phase.values()[tag.getInt("phase")];
      }
   }

   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         ListTag wagersTag = new ListTag();

         for (Wager wager : this.wagers) {
            CompoundTag wagerTag = new CompoundTag();
            wager.writeToNbt(wagerTag);
            wagersTag.add(wagerTag);
         }

         tag.put("wagers", wagersTag);
         ListTag currentRaisesTag = new ListTag();

         for (ImmutableWager currentRaise : this.currentRaises) {
            CompoundTag currentRaiseTag = new CompoundTag();
            currentRaise.writeToNbt(currentRaiseTag);
            currentRaisesTag.add(currentRaiseTag);
         }

         tag.put("current_raises", currentRaisesTag);
         CompoundTag bigBlindTag = new CompoundTag();
         this.bigBlind.writeToNbt(bigBlindTag);
         tag.put("big_blind", bigBlindTag);
         tag.put("big_blind_player", IntTag.valueOf(this.bigBlindPlayer));
         CompoundTag currentRaiseTag = new CompoundTag();
         this.currentRaise.writeToNbt(currentRaiseTag);
         tag.put("current_raise", currentRaiseTag);
         ListTag pocketsTag = new ListTag();

         for (List<Card> pocket : this.pockets) {
            ListTag pocketTag = new ListTag();

            for (Card card : pocket) {
               pocketTag.add(IntTag.valueOf(card.encode()));
            }

            pocketsTag.add(pocketTag);
         }

         tag.put("pockets", pocketsTag);
         ListTag burnTag = new ListTag();

         for (Card card : this.burn) {
            burnTag.add(IntTag.valueOf(card.encode()));
         }

         tag.put("burn", burnTag);
         ListTag communityTag = new ListTag();

         for (Card card : this.community) {
            communityTag.add(IntTag.valueOf(card.encode()));
         }

         tag.put("community", communityTag);
         ListTag deckTag = new ListTag();

         for (Card card : this.deck) {
            deckTag.add(IntTag.valueOf(card.encode()));
         }

         tag.put("deck", deckTag);
         tag.put("phase", IntTag.valueOf(this.phase.ordinal()));
      }
   }

   @Override
   public String toString() {
      StringBuilder sb = new StringBuilder(this.getClass().getSimpleName());
      sb.append("{playerCount=").append(this.playerCount);
      sb.append(", wagers=").append(this.wagers);
      sb.append(", currentRaises=").append(this.currentRaises);
      sb.append(", pockets=").append(this.pockets);
      sb.append(", pot=").append(this.pot);
      sb.append(", potChanged=").append(this.potChanged);
      sb.append(", phase=").append(this.phase);
      sb.append(", bigBlindPlayer=").append(this.bigBlindPlayer);
      sb.append(", bigBlind=").append(this.bigBlind);
      sb.append(", currentRaise=").append(this.currentRaise);
      sb.append(", deck=").append(this.deck);
      sb.append(", burn=").append(this.burn);
      sb.append(", community=").append(this.community);
      sb.append('}');
      return sb.toString();
   }

   public Phase getPhase() {
      return this.phase;
   }

   public static enum HandEvaluator implements Function<Collection<Card>, Optional<List<Rank>>> {
      HIGH_CARD(cards -> Optional.of(cards.stream().sorted(Engine.RANK_COMPARATOR).limit(5L).map(Card::rank).toList())),
      PAIR(cards -> {
         List<Card> sorted = new ArrayList<>(cards);
         sorted.sort(Engine.RANK_COMPARATOR);
         LinkedList<Rank> ranks = new LinkedList<>();
         Iterator<Card> it = sorted.iterator();
         Card latest = it.next();

         while (it.hasNext()) {
            Card current = it.next();
            if (latest.rank() == current.rank()) {
               cards2Ranks(sorted, ranks);
               ranks.remove(latest.rank());
               ranks.remove(current.rank());
               ranks.removeLast();
               ranks.removeLast();
               ranks.addFirst(current.rank());
               break;
            }

            latest = current;
         }

         return ranks.isEmpty() ? Optional.empty() : Optional.of(ranks);
      }),
      TWO_PAIRS(cards -> {
         Optional<List<Rank>> firstPair = PAIR.evaluator.apply(cards);
         if (firstPair.isEmpty()) {
            return Optional.empty();
         } else {
            List<Rank> ranks = null;
            Iterator<Rank> it = firstPair.get().iterator();
            Rank highestPair = it.next();
            Rank latest = it.next();

            while (it.hasNext()) {
               Rank current = it.next();
               if (latest == current) {
                  ranks = firstPair.get();
                  if (current == highestPair) {
                     ranks.remove(current);
                  } else {
                     ranks.remove(latest);
                     ranks.remove(current);
                     ranks.add(1, current);
                  }
                  break;
               }

               latest = current;
            }

            if (ranks == null) {
               List<Card> sorted = new ArrayList<>(cards);
               sorted.sort(Engine.RANK_COMPARATOR);
               if (sorted.get(4).rank() == sorted.get(5).rank() || sorted.get(5).rank() == sorted.get(6).rank()) {
                  ranks = firstPair.get();
                  ranks.remove(3);
                  ranks.remove(2);
                  ranks.add(1, sorted.get(5).rank());
               }
            }

            return Optional.ofNullable(ranks);
         }
      }),
      THREE_OF_A_KIND(cards -> {
         List<Card> sorted = new ArrayList<>(cards);
         sorted.sort(Engine.RANK_COMPARATOR);
         LinkedList<Rank> ranks = new LinkedList<>();
         Iterator<Card> it = sorted.iterator();
         Card secondToLatest = it.next();
         Card latest = it.next();

         while (it.hasNext()) {
            Card current = it.next();
            if (secondToLatest.rank() == latest.rank() && latest.rank() == current.rank()) {
               cards2Ranks(sorted, ranks);
               ranks.remove(secondToLatest.rank());
               ranks.remove(latest.rank());
               ranks.remove(current.rank());
               ranks.removeLast();
               ranks.removeLast();
               ranks.addFirst(current.rank());
               break;
            }

            secondToLatest = latest;
            latest = current;
         }

         return ranks.isEmpty() ? Optional.empty() : Optional.of(ranks);
      }),
      STRAIGHT(cards -> {
         List<Card> sorted = new ArrayList<>(cards);
         sorted.sort(Engine.RANK_COMPARATOR);
         boolean[] ranks = new boolean[13];

         for (Card card : sorted) {
            ranks[card.rank().pokerValue() - 1] = true;
         }

         int highest;
         for (highest = ranks.length - 1; highest > 3; highest--) {
            boolean match = true;

            for (int i = 0; i < 5; i++) {
               match &= ranks[highest - i];
            }

            if (match) {
               break;
            }
         }

         if (highest <= 3) {
            return Optional.empty();
         } else {
            return highest == 12 ? Optional.of(List.of(Rank.AS)) : Optional.of(List.of(Rank.values()[highest + 1]));
         }
      }),
      FLUSH(cards -> {
         List<Card> sorted = new ArrayList<>(cards);
         sorted.sort(Engine.RANK_COMPARATOR);
         int[] counts = new int[4];

         for (Card card : sorted) {
            counts[card.suit().ordinal()]++;
         }

         List<Rank> ranks = null;

         for (Suit suit : Suit.values()) {
            if (counts[suit.ordinal()] >= 5) {
               ranks = new LinkedList<>();

               for (Card card : sorted) {
                  if (card.suit() == suit) {
                     ranks.add(card.rank());
                     if (ranks.size() == 5) {
                        return Optional.ofNullable(ranks);
                     }
                  }
               }
               break;
            }
         }

         return Optional.ofNullable(ranks);
      }),
      FULL_HOUSE(
         cards -> {
            Optional<List<Rank>> threeOfAKind = THREE_OF_A_KIND.evaluator.apply(cards);
            if (threeOfAKind.isEmpty()) {
               return Optional.empty();
            } else {
               List<Rank> ranks = null;
               if (threeOfAKind.get().get(1) == threeOfAKind.get().get(2)) {
                  ranks = threeOfAKind.get();
                  ranks.remove(1);
               }

               if (ranks == null) {
                  List<Card> sorted = new ArrayList<>(cards);
                  sorted.sort(Engine.RANK_COMPARATOR);
                  if (sorted.get(4).rank() == sorted.get(5).rank() && sorted.get(3).rank() != sorted.get(4).rank()
                     || sorted.get(5).rank() == sorted.get(6).rank()) {
                     ranks = threeOfAKind.get();
                     ranks.remove(2);
                     ranks.add(1, sorted.get(5).rank());
                  }
               }

               return Optional.ofNullable(ranks);
            }
         }
      ),
      FOUR_OF_A_KIND(cards -> {
         List<Card> sorted = new ArrayList<>(cards);
         sorted.sort(Engine.RANK_COMPARATOR);
         Rank fourKind = sorted.get(3).rank();
         Rank highest = sorted.get(0).rank() == fourKind ? sorted.get(4).rank() : sorted.get(0).rank();
         int count = 0;

         for (Card card : sorted) {
            if (card.rank() == fourKind) {
               count++;
            }
         }

         return count >= 4 ? Optional.of(List.of(fourKind, highest)) : Optional.empty();
      }),
      STRAIGHT_FLUSH(cards -> {
         List<Card> sorted = new ArrayList<>(cards);
         sorted.sort(Engine.RANK_COMPARATOR);
         boolean[] ranks = new boolean[13];

         for (Card card : sorted) {
            ranks[card.rank().pokerValue() - 1] = true;
         }

         int highest;
         label69:
         for (highest = ranks.length - 1; highest > 3; highest--) {
            boolean matchStraight = true;

            for (int i = 0; i < 5; i++) {
               matchStraight &= ranks[highest - i];
            }

            if (matchStraight) {
               for (Suit suit : Suit.values()) {
                  boolean matchFlush = true;

                  for (int i = 0; i < 5; i++) {
                     int rank = highest == 12 && i == 0 ? 0 : highest - i + 1;
                     matchFlush &= sorted.contains(new Card(suit, Rank.values()[rank]));
                     if (!matchFlush) {
                        break;
                     }
                  }

                  if (matchFlush) {
                     break label69;
                  }
               }
            }
         }

         if (highest <= 3) {
            return Optional.empty();
         } else {
            return highest == 12 ? Optional.of(List.of(Rank.AS)) : Optional.of(List.of(Rank.values()[highest + 1]));
         }
      });

      private final Function<Collection<Card>, Optional<List<Rank>>> evaluator;

      private HandEvaluator(@NonNull final Function<Collection<Card>, Optional<List<Rank>>> evaluator) {
         this.evaluator = Objects.requireNonNull(evaluator);
      }

      private static void checkCollection(@NonNull Collection<Card> cards) {
         if (cards == null) {
            throw new NullPointerException("cards is marked non-null but is null");
         } else if (cards.size() != 7) {
            throw new IllegalArgumentException("Can only evaluate a number of 7 cards!");
         }
      }

      private static void cards2Ranks(@NonNull List<Card> sorted, @NonNull List<Rank> empty) {
         if (sorted == null) {
            throw new NullPointerException("sorted is marked non-null but is null");
         } else if (empty == null) {
            throw new NullPointerException("empty is marked non-null but is null");
         } else {
            for (Card card : sorted) {
               empty.add(card.rank());
            }
         }
      }

      public Optional<List<Rank>> apply(@NonNull Collection<Card> cards) {
         if (cards == null) {
            throw new NullPointerException("cards is marked non-null but is null");
         } else {
            checkCollection(cards);
            return this.evaluator.apply(cards);
         }
      }
   }
}
