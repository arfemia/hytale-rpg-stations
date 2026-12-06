package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.ziggfreed.rpgstations.asset.ActionInput;
import com.ziggfreed.rpgstations.asset.Custody;
import com.ziggfreed.rpgstations.asset.Ingredient;
import com.ziggfreed.rpgstations.asset.ProtectListAsset;
import com.ziggfreed.rpgstations.asset.StationAsset;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.ziggfreed.common.entity.ItemReadings;
import com.ziggfreed.common.match.ItemMatch;

/**
 * PURE, unit-testable decision cores for placed-input custody (design section 9.4, phase-2 leg
 * C): the placement-quantity math, the claim drain/peek engine (family-matched via an injected
 * live-resolver, mirroring {@code StationToolScaling}'s injected-shape pattern so nothing here
 * constructs a live {@code Item}/{@code AssetBuilderCodec}-backed engine type), the
 * placement-acceptance matchers, and the auto-return branch decision. Zero engine/store touch.
 */
final class StationCustody {

    private StationCustody() {
    }

    /**
     * How much of a {@code heldCount}-sized stack can move into a claim currently holding
     * {@code currentTotal}, capped at {@code maxQuantity}. Never negative, never more than either
     * the held count or the remaining headroom.
     */
    static int placeableQuantity(int currentTotal, int heldCount, int maxQuantity) {
        if (heldCount <= 0 || maxQuantity <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(heldCount, maxQuantity - currentTotal));
    }

    /**
     * The SOCKET-aware placement quantity: how much of a {@code heldCount}-sized stack one press
     * moves into a socket whose pile holds {@code pileTotal} while the whole block holds
     * {@code blockTotal}. The result is the smallest of: the press size ({@code placePerPress},
     * null = the whole held stack), the held count, the socket's remaining room
     * ({@code socketMaxQuantity - pileTotal}, already the min-of-caps per
     * {@link Custody.ResolvedSocket#maxQuantity()}), and the block's remaining room
     * ({@code custodyMaxQuantity - blockTotal} - the per-block total the custody-level cap holds
     * whatever the per-socket caps sum to). Never negative.
     */
    static int placeableQuantity(int pileTotal, int blockTotal, int heldCount,
            int socketMaxQuantity, int custodyMaxQuantity, @Nullable Integer placePerPress) {
        if (heldCount <= 0 || socketMaxQuantity <= 0 || custodyMaxQuantity <= 0) {
            return 0;
        }
        int press = placePerPress != null && placePerPress > 0 ? Math.min(placePerPress, heldCount) : heldCount;
        int socketRoom = socketMaxQuantity - pileTotal;
        int blockRoom = custodyMaxQuantity - blockTotal;
        return Math.max(0, Math.min(press, Math.min(socketRoom, blockRoom)));
    }

    /**
     * Peek: the total quantity in {@code claim}'s {@value StationCustodyClaim#MAIN_PILE} pile
     * matching {@code itemId} (exact) or {@code resourceTypeId} (family, tested per tallied item
     * id via {@code resourceTypesOf}), WITHOUT mutating. {@code claim} null (nothing placed yet)
     * is 0. The socket-addressed form is {@link #availableInPile} over
     * {@code claim.items(socketId)}.
     */
    static int available(@Nullable StationCustodyClaim claim, @Nullable String itemId,
            @Nullable String resourceTypeId, @Nonnull Function<String, String[]> resourceTypesOf) {
        return availableInPile(claim != null ? claim.items() : null, itemId, resourceTypeId, resourceTypesOf);
    }

    /** {@link #available(StationCustodyClaim, String, String, Function)} over ONE pile's live tally. */
    static int availableInPile(@Nullable Map<String, Integer> items, @Nullable String itemId,
            @Nullable String resourceTypeId, @Nonnull Function<String, String[]> resourceTypesOf) {
        return availableInPile(items,
                entryId -> matchesEntry(entryId, itemId, resourceTypeId, resourceTypesOf));
    }

    /**
     * The predicate core of {@link #availableInPile(Map, String, String, Function)}: total quantity
     * of the pile entries {@code matches} accepts. The id/family form above and the full
     * ingredient-route form ({@link #ingredientEntryMatcher}, which also speaks the Tags and
     * match-any routes) both count through here.
     */
    static int availableInPile(@Nullable Map<String, Integer> items, @Nonnull Predicate<String> matches) {
        if (items == null) {
            return 0;
        }
        int total = 0;
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            if (e.getValue() != null && matches.test(e.getKey())) {
                total += e.getValue();
            }
        }
        return total;
    }

    /**
     * Drain up to {@code quantity} of {@code itemId}/{@code resourceTypeId} from {@code claim}'s
     * {@value StationCustodyClaim#MAIN_PILE} pile, oldest-placed-first
     * ({@link StationCustodyClaim}'s insertion order); zeroed entries are removed (no dangling
     * zero-quantity items). {@code drainedOut}, when non-null, accumulates the REAL item ids
     * actually removed (for the session item ledger - mirrors
     * {@code StationService#tallyResourceConsumption}'s "tally the real drained ids" convention).
     * Returns the amount actually drained (0..quantity; less than {@code quantity} means the
     * claim ran short - the caller stops the session {@code OUT_OF_INPUTS}, never partial-consumes
     * a cycle). The socket-addressed form is {@link #drainFromPile} over {@code claim.items(socketId)} - one pile per call, so a drain can never cross a
     * socket boundary.
     */
    static int drain(@Nullable StationCustodyClaim claim, @Nullable String itemId, @Nullable String resourceTypeId,
            int quantity, @Nonnull Function<String, String[]> resourceTypesOf,
            @Nullable Map<String, Integer> drainedOut) {
        return drainFromPile(claim != null ? claim.items() : null, itemId, resourceTypeId, quantity,
                resourceTypesOf, drainedOut);
    }

    /** {@link #drain(StationCustodyClaim, String, String, int, Function, Map)} over ONE pile's live tally. */
    static int drainFromPile(@Nullable Map<String, Integer> items, @Nullable String itemId, @Nullable String resourceTypeId,
            int quantity, @Nonnull Function<String, String[]> resourceTypesOf,
            @Nullable Map<String, Integer> drainedOut) {
        return drainFromPile(items,
                entryId -> matchesEntry(entryId, itemId, resourceTypeId, resourceTypesOf),
                quantity, drainedOut);
    }

    /**
     * The predicate core of {@link #drainFromPile(Map, String, String, int, Function, Map)}:
     * oldest-placed-first over the entries {@code matches} accepts, same removal/tally contract.
     * The full ingredient-route form drains through here with {@link #ingredientEntryMatcher}.
     */
    static int drainFromPile(@Nullable Map<String, Integer> items, @Nonnull Predicate<String> matches,
            int quantity, @Nullable Map<String, Integer> drainedOut) {
        if (items == null || quantity <= 0) {
            return 0;
        }
        int remaining = quantity;
        Iterator<Map.Entry<String, Integer>> it = items.entrySet().iterator();
        while (it.hasNext() && remaining > 0) {
            Map.Entry<String, Integer> e = it.next();
            Integer have = e.getValue();
            if (have == null || have <= 0 || !matches.test(e.getKey())) {
                continue;
            }
            int take = Math.min(have, remaining);
            remaining -= take;
            if (drainedOut != null) {
                drainedOut.merge(e.getKey(), take, Integer::sum);
            }
            if (take >= have) {
                it.remove();
            } else {
                e.setValue(have - take);
            }
        }
        return quantity - remaining;
    }

    /**
     * PURE: the OLDEST-placed pile entry {@code matches} accepts (the one a drain would take
     * first), or null when the pile holds none - what the factor context's item leaf reads for a
     * count pile, where the "piece" is a bare stack of that material.
     */
    @Nullable
    static String firstMatchingInPile(@Nullable Map<String, Integer> items, @Nonnull Predicate<String> matches) {
        if (items == null) {
            return null;
        }
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && e.getValue() > 0 && matches.test(e.getKey())) {
                return e.getKey();
            }
        }
        return null;
    }

    /**
     * PURE (the custody consume fix): is a pile's metadata-bearing {@code Unique} stack DRAINED -
     * present on the pile while the tally holds none of its item any more? A consume that took
     * the last of that item took the piece itself, so the stack must go with it (or it would be
     * handed back as a piece that no longer exists); and a pile saved with a dangling stack reads
     * as holding nothing until the next touch clears it. False when there is no unique stack, or
     * the tally still counts at least one of its item.
     */
    static boolean uniqueDrained(@Nullable String uniqueItemId, @Nullable Map<String, Integer> items) {
        if (uniqueItemId == null || uniqueItemId.isBlank()) {
            return false;
        }
        if (items == null) {
            return true;
        }
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0 && ItemMatch.itemId(uniqueItemId, e.getKey())) {
                return false;
            }
        }
        return true;
    }

    /**
     * PURE (the ritual queue, {@code Work.Queue}): the NEXT filled Item socket in authored order -
     * the first whose pile still counts something - or null when every socket is empty and the
     * queue is done. {@code filled} answers per socket id (the live caller reads the claim).
     */
    @Nullable
    static String nextFilledSocket(@Nonnull List<Custody.ResolvedSocket> sockets, @Nonnull Predicate<String> filled) {
        for (Custody.ResolvedSocket socket : sockets) {
            if (socket.itemRoute() && filled.test(socket.id())) {
                return socket.id();
            }
        }
        return null;
    }

    private static boolean matchesEntry(@Nonnull String entryItemId, @Nullable String wantItemId,
            @Nullable String wantResourceTypeId, @Nonnull Function<String, String[]> resourceTypesOf) {
        if (wantItemId != null && !wantItemId.isBlank()) {
            return ItemMatch.itemId(wantItemId, entryItemId);
        }
        return ItemMatch.resourceFamily(wantResourceTypeId, resourceTypesOf.apply(entryItemId));
    }

    /**
     * The FULL ingredient-route pile-entry matcher: which tallied item ids one {@link Ingredient}
     * accepts, all four routes - exact {@code ItemId}, {@code ResourceTypeId} family,
     * {@code Tags}, and the route-less MATCH-ANY (which accepts every entry). The identity
     * resolvers are injected so the availability count, the exact-set check and the drain all
     * answer through ONE matcher and stay unit-testable without a live asset map. Route pick when
     * several are somehow authored (validator-flagged content) keeps the shipped order: family,
     * then exact id, then tags.
     */
    @Nonnull
    static Predicate<String> ingredientEntryMatcher(@Nonnull Ingredient in,
            @Nonnull Function<String, String[]> resourceTypesOf,
            @Nonnull Function<String, Map<String, String[]>> tagsOf) {
        if (in.hasResourceRoute()) {
            return entryId -> ItemMatch.resourceFamily(in.getResourceTypeId(), resourceTypesOf.apply(entryId));
        }
        if (in.hasItemRoute()) {
            return entryId -> ItemMatch.itemId(in.getItemId(), entryId);
        }
        if (in.hasTagsRoute()) {
            return entryId -> ItemMatch.tags(in.getTags(), tagsOf.apply(entryId));
        }
        return entryId -> true; // match-any: the "whatever is in the pot" row
    }

    /**
     * PURE (the {@code IsExactSet} knob): do the pile(s) this conversion's inputs draw from hold
     * NOTHING beyond those inputs? Inputs are grouped by their resolved socket
     * ({@link #socketIdFor}: the entry's own {@code Socket}, else the first Item socket), and for
     * each drawn pile the check is twofold: the pile's TOTAL quantity equals the summed needs
     * addressed to it (no extra quantity), and every item id present matches at least one of the
     * inputs drawing from it (no foreign material). Piles no input draws from are never consulted -
     * extras elsewhere never block. Availability (each input individually satisfied) is the
     * caller's own preceding check, not repeated here.
     */
    static boolean exactSetSatisfied(@Nonnull StationAsset.Conversion c,
            @Nonnull Function<String, Map<String, Integer>> pileOf,
            @Nonnull List<Custody.ResolvedSocket> sockets,
            @Nonnull Function<String, String[]> resourceTypesOf,
            @Nonnull Function<String, Map<String, String[]>> tagsOf) {
        Ingredient[] inputs = c.getInput();
        if (inputs == null || inputs.length == 0) {
            return false;
        }
        Map<String, List<Ingredient>> bySocket = new LinkedHashMap<>();
        Map<String, Integer> needBySocket = new LinkedHashMap<>();
        for (Ingredient in : inputs) {
            if (in == null) {
                continue;
            }
            String socketId = socketIdFor(in.getSocket(), null, sockets);
            bySocket.computeIfAbsent(socketId, k -> new ArrayList<>()).add(in);
            needBySocket.merge(socketId, in.effectiveQuantity(), Integer::sum);
        }
        for (Map.Entry<String, List<Ingredient>> drawn : bySocket.entrySet()) {
            Map<String, Integer> pile = pileOf.apply(drawn.getKey());
            int total = 0;
            if (pile != null) {
                for (Integer q : pile.values()) {
                    total += q != null ? q : 0;
                }
            }
            if (total != needBySocket.getOrDefault(drawn.getKey(), 0)) {
                return false;
            }
            if (pile == null) {
                continue; // total 0 == need 0: an all-match-any zero-need group, vacuously exact
            }
            for (String entryId : pile.keySet()) {
                boolean matched = false;
                for (Ingredient in : drawn.getValue()) {
                    if (ingredientEntryMatcher(in, resourceTypesOf, tagsOf).test(entryId)) {
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * PURE (decision 74): does {@code Custody.SingleFamily} allow this material into the claim?
     *
     * <p>{@code singleFamily} false (the default) always allows - materials mix freely. When true,
     * an EMPTY claim allows anything the ordinary acceptance matcher passed, and a non-empty claim
     * locks to the FIRST-placed item ({@link StationCustodyClaim#items()} is insertion-ordered, so
     * the first key IS the first placement): the candidate is allowed only when it shares a resource
     * -type FAMILY with that item, or is literally the same item id. That is the exclusivity a
     * per-family quantity map could not express - "50 oak OR 50 pine, never 100 mixed" - and it
     * lifts by itself the moment the claim empties.
     *
     * <p>An item with NO resource types falls back to exact-id equality, so a family-less material
     * still locks its claim to itself rather than accidentally admitting everything.
     */
    static boolean acceptsFamily(boolean singleFamily, @Nullable StationCustodyClaim claim,
            @Nullable String candidateItemId, @Nullable String[] candidateResourceTypeIds,
            @Nonnull Function<String, String[]> resourceTypesOf) {
        return pileAcceptsFamily(singleFamily, claim != null ? claim.items() : null,
                candidateItemId, candidateResourceTypeIds, resourceTypesOf);
    }

    /**
     * {@link #acceptsFamily(boolean, StationCustodyClaim, String, String[], Function)} over ONE
     * pile's tally - the per-socket form (decision 89: {@code SingleFamily} is scoped to a
     * socket's own pile, so the meat rack locking to beef never stops the herb basket taking
     * thyme).
     */
    static boolean pileAcceptsFamily(boolean singleFamily, @Nullable Map<String, Integer> items,
            @Nullable String candidateItemId, @Nullable String[] candidateResourceTypeIds,
            @Nonnull Function<String, String[]> resourceTypesOf) {
        if (!singleFamily || items == null || items.isEmpty()) {
            return true;
        }
        String lockedItemId = items.keySet().iterator().next();
        if (lockedItemId.equalsIgnoreCase(candidateItemId)) {
            return true;
        }
        String[] lockedFamilies = resourceTypesOf.apply(lockedItemId);
        if (lockedFamilies == null || lockedFamilies.length == 0 || candidateResourceTypeIds == null) {
            return false;
        }
        for (String locked : lockedFamilies) {
            for (String candidate : candidateResourceTypeIds) {
                if (locked != null && locked.equalsIgnoreCase(candidate)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * THE acceptance rule of the shared matcher, the one every {@code ActionInput} site applies (an
     * action's {@code Select}, a {@code Custody.Input}, a socket's {@code Match}, a fallback's
     * {@code Input}): an absent or catch-all matcher accepts everything, an authored route set
     * accepts what a route matches, and either way the {@code Except} hole is carved out of the
     * answer. So a catch-all with an {@code Except} accepts everything BUT the hole, which is what
     * lets a station refuse a short list of ids without listing everything it takes.
     *
     * <p>{@code heldResourceTypeIds} is the material's WHOLE resolved family set; a caller holding
     * one family passes a one-element array. {@code heldQuality} is the native {@code ItemQuality}
     * id the material carries (the stack's own, else its item's; null for a block or an unreadable
     * one, which no {@code Quality} route matches).
     */
    static boolean accepts(@Nullable ActionInput matcher, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction, @Nullable String heldQuality) {
        if (matcher == null) {
            return true;
        }
        if (!matcher.isCatchAll()
                && !routesMatch(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction, heldQuality)) {
            return false;
        }
        // The Except holes: a material the routes (or the catch-all) accept is refused when any
        // nested exclusion's ROUTES match it too. An absent Except excludes nothing, and so does a
        // route-less entry: it matches no route, so it carves no hole (the validator warns
        // EXCEPT_CATCH_ALL, since such an entry does nothing).
        return !exceptRefuses(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction, heldQuality);
    }

    /** {@link #accepts(ActionInput, String, String[], Map, String, String)} for a material with no quality reading. */
    static boolean accepts(@Nullable ActionInput matcher, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction) {
        return accepts(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction, null);
    }

    /**
     * The hole alone: does any of {@code matcher}'s {@code Except} entries match the material? What
     * turns a placement's generic "no place for that" into the Protected refusal, and what a
     * derived acceptance (a {@code Custody.Input} or a socket {@code Match} that authors ONLY an
     * {@code Except}) carves out of the rows and routes the station would otherwise accept. A null
     * matcher, or one with no entry, refuses nothing.
     */
    static boolean exceptRefuses(@Nullable ActionInput matcher, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction, @Nullable String heldQuality) {
        ActionInput[] excepts = matcher != null ? matcher.getExcepts() : null;
        if (excepts == null) {
            return false;
        }
        for (ActionInput except : excepts) {
            if (except != null
                    && routesMatch(except, heldItemId, heldResourceTypeIds, heldTags, heldFunction, heldQuality)) {
                return true;
            }
        }
        return false;
    }

    /** {@link #exceptRefuses(ActionInput, String, String[], Map, String, String)} for a material with no quality reading. */
    static boolean exceptRefuses(@Nullable ActionInput matcher, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction) {
        return exceptRefuses(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction, null);
    }

    /**
     * PURE: is the material on the server-wide protect-list at this station and action? Every
     * file in {@code lists} that applies here ({@link ProtectListAsset#appliesTo}: its
     * {@code Stations} and {@code Actions} scope) is asked, and ANY of them protecting the material
     * refuses it, so the files add up rather than replace each other. A file protects what one of
     * its {@code Protects} entries' routes match, minus that entry's {@code Except} holes
     * ({@link #matchesInput}); an entry authoring no route protects nothing. An empty list
     * protects nothing.
     */
    static boolean isProtected(@Nonnull Iterable<ProtectListAsset> lists, @Nullable String stationId,
            @Nullable String actionId, @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds,
            @Nullable Map<String, String[]> heldTags, @Nullable String heldFunction, @Nullable String heldQuality) {
        for (ProtectListAsset list : lists) {
            if (list == null || list.getProtects() == null || !list.appliesTo(stationId, actionId)) {
                continue;
            }
            for (ActionInput entry : list.getProtects()) {
                if (entry != null && matchesInput(entry, heldItemId, heldResourceTypeIds, heldTags, heldFunction,
                        heldQuality)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** {@link #isProtected(Iterable, String, String, String, String[], Map, String, String)} with no quality reading. */
    static boolean isProtected(@Nonnull Iterable<ProtectListAsset> lists, @Nullable String stationId,
            @Nullable String actionId, @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds,
            @Nullable Map<String, String[]> heldTags, @Nullable String heldFunction) {
        return isProtected(lists, stationId, actionId, heldItemId, heldResourceTypeIds, heldTags, heldFunction, null);
    }

    /**
     * Does a stack carry per-instance data a COUNT pile cannot keep? Reads the stack and asks
     * {@link #carriesInstanceData(double, boolean, Set, boolean)}. A stack whose durability or
     * quality cannot be read is treated as bare on that axis, and the metadata read still decides.
     */
    static boolean carriesInstanceData(@Nullable ItemStack stack) {
        if (stack == null) {
            return false;
        }
        double maxDurability = 0.0;
        boolean unbreakable = true;
        try {
            maxDurability = stack.getMaxDurability();
            unbreakable = stack.isUnbreakable();
        } catch (Throwable ignored) {
            // Unreadable durability: bare on that axis, the metadata keys below still decide.
        }
        boolean requalified = false;
        try {
            requalified = stack.getQualityIndex() != stack.getItem().getQualityIndex();
        } catch (Throwable ignored) {
            // Unreadable quality: bare on that axis, the metadata keys below still decide.
        }
        return carriesInstanceData(maxDurability, unbreakable, ItemReadings.metadataKeys(stack), requalified);
    }

    /** {@link #carriesInstanceData(double, boolean, Set, boolean)} for a stack at its item's own quality. */
    static boolean carriesInstanceData(double maxDurability, boolean unbreakable,
            @Nullable Set<String> metadataKeys) {
        return carriesInstanceData(maxDurability, unbreakable, metadataKeys, false);
    }

    /**
     * PURE, over the raw readings: does a stack carry per-instance data a COUNT pile cannot keep? A
     * count pile stores ids and counts only, so a stack that tracks durability (a positive maximum
     * on a breakable item, worn or not), carries metadata, or was given a quality other than its
     * item's ({@code requalified}) would come back as a bare fresh stack: a free repair, a lost
     * enhancement, or a lost quality that then merges with plain stacks. Such a stack is refused
     * by every socket whose capacity is above one; a single-item socket keeps the real stack and
     * takes it. Metadata keys the reader could not inspect ({@code null}) count as carried, so an
     * unreadable stack is refused.
     */
    static boolean carriesInstanceData(double maxDurability, boolean unbreakable,
            @Nullable Set<String> metadataKeys, boolean requalified) {
        if (requalified) {
            return true;
        }
        if (maxDurability > 0 && !unbreakable) {
            return true;
        }
        return metadataKeys == null || !metadataKeys.isEmpty();
    }

    /**
     * The ROUTES half of {@link #accepts}: a matcher that authors at least one route, its
     * {@code Except} hole applied ({@code ActionInput}'s ItemId/ResourceTypeId/Tags/Function/Quality
     * routes, match = ANY route satisfied, the {@code Tool}/{@code ActionInput} convention). A
     * catch-all answers false here, because no route matched; a SITE never asks this directly, it
     * asks {@link #accepts}, which is where a catch-all means "everything". Kept as its own seam
     * so the route parity with {@link #matchesIngredient} stays pinned
     * ({@code IngredientActionInputRouteParityTest}). SMOKE-FIX S4: the {@code Function} route
     * matches here too (the anvil's {@code Custody.Input:{"Function":"Weapon"}} accepts a held
     * weapon for placement, as selection accepts it).
     */
    static boolean matchesInput(@Nonnull ActionInput matcher, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction, @Nullable String heldQuality) {
        if (!routesMatch(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction, heldQuality)) {
            return false;
        }
        return !exceptRefuses(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction, heldQuality);
    }

    /** {@link #matchesInput(ActionInput, String, String[], Map, String, String)} for a material with no quality reading. */
    static boolean matchesInput(@Nonnull ActionInput matcher, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction) {
        return matchesInput(matcher, heldItemId, heldResourceTypeIds, heldTags, heldFunction, null);
    }

    /** One matcher's five routes alone (match = ANY), the {@code Except} hole not yet applied. */
    private static boolean routesMatch(@Nonnull ActionInput matcher, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags,
            @Nullable String heldFunction, @Nullable String heldQuality) {
        if (ItemMatch.any(matcher.getItemId(), matcher.getTags(), matcher.getResourceTypeId(),
                heldItemId, heldTags, heldResourceTypeIds)) {
            return true;
        }
        String wantFunction = matcher.getFunction();
        if (wantFunction != null && !wantFunction.isBlank() && wantFunction.equalsIgnoreCase(heldFunction)) {
            return true;
        }
        return qualityMatches(matcher.getQuality(), heldQuality);
    }

    /**
     * PURE, the {@code Quality} route: is {@code heldQuality} one of the authored quality ids,
     * without regard to case? No authored id, or no quality to read (a block, an unreadable
     * stack), matches nothing.
     */
    static boolean qualityMatches(@Nullable String[] wantQuality, @Nullable String heldQuality) {
        if (wantQuality == null || heldQuality == null || heldQuality.isBlank()) {
            return false;
        }
        String held = heldQuality.trim();
        for (String want : wantQuality) {
            if (want != null && !want.isBlank() && want.trim().equalsIgnoreCase(held)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The no-explicit-{@code Input} fallback: does {@code heldItemId}/{@code heldResourceTypeIds}
     * satisfy ANY resolved {@code Recipe.Conversions} entry's input (the sawmill's "logs by
     * ResourceTypeId family" - zero extra authoring on top of the existing {@code Recipe} group)?
     * The tag-less overload for callers with no resolved tag map; the engine passes the held
     * item's live raw tags through the 4-arg form so a {@code Tags}-route input accepts too.
     */
    static boolean matchesAnyConversionInput(@Nonnull StationAsset.Conversion[] conversions,
            @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds) {
        return matchesAnyConversionInput(conversions, heldItemId, heldResourceTypeIds, null);
    }

    /** {@link #matchesAnyConversionInput(StationAsset.Conversion[], String, String[])} with the held item's raw tags. */
    static boolean matchesAnyConversionInput(@Nonnull StationAsset.Conversion[] conversions,
            @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds,
            @Nullable Map<String, String[]> heldTags) {
        for (StationAsset.Conversion c : conversions) {
            if (matchesConversionInput(c, heldItemId, heldResourceTypeIds, heldTags)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The SINGLE-conversion half of {@link #matchesAnyConversionInput} (extracted for decision 66's
     * picker preview, which needs to know WHICH conversion a material satisfies rather than merely
     * whether any does): does {@code heldItemId}/{@code heldResourceTypeIds} satisfy ANY of this
     * conversion's inputs? A multi-input conversion accepts each of its materials into custody
     * independently (a station holding "2 planks + 1 nail" is loaded one material at a time), so the
     * match is ANY-of, never all-of. A null conversion or one with no input never matches.
     */
    static boolean matchesConversionInput(@Nullable StationAsset.Conversion conversion,
            @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds) {
        return matchesConversionInput(conversion, heldItemId, heldResourceTypeIds, null);
    }

    /** {@link #matchesConversionInput(StationAsset.Conversion, String, String[])} with the held item's raw tags. */
    static boolean matchesConversionInput(@Nullable StationAsset.Conversion conversion,
            @Nullable String heldItemId, @Nullable String[] heldResourceTypeIds,
            @Nullable Map<String, String[]> heldTags) {
        if (conversion == null || conversion.getInput() == null) {
            return false;
        }
        for (Ingredient in : conversion.getInput()) {
            if (matchesIngredient(in, heldItemId, heldResourceTypeIds, heldTags)) {
                return true;
            }
        }
        return false;
    }

    /**
     * PURE: does {@code heldItemId}/{@code heldResourceTypeIds} satisfy ONE {@link Ingredient}? The
     * tag-less overload; a {@code Tags}-route ingredient never matches through it (the caller has
     * no tag identity to test), and a route-less MATCH-ANY ingredient matches everything.
     */
    static boolean matchesIngredient(@Nullable Ingredient in, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds) {
        return matchesIngredient(in, heldItemId, heldResourceTypeIds, null);
    }

    /**
     * PURE: does a held/placed material satisfy ONE {@link Ingredient}? An ingredient authors at
     * most one of {@code ResourceTypeId} (a native family - the sawmill's "any Trunk of this
     * species"), {@code ItemId} (exact) or {@code Tags} (native item tags); NONE authored is the
     * match-any input, which accepts everything. The family route wins when several are somehow
     * present (validator-flagged content), matching the pre-array loop byte for byte; the
     * comparing itself is ziggfreed-common's {@link ItemMatch}.
     */
    static boolean matchesIngredient(@Nullable Ingredient in, @Nullable String heldItemId,
            @Nullable String[] heldResourceTypeIds, @Nullable Map<String, String[]> heldTags) {
        if (in == null) {
            return false;
        }
        if (in.hasResourceRoute()) {
            return ItemMatch.resourceFamily(in.getResourceTypeId(), heldResourceTypeIds);
        }
        if (in.hasItemRoute()) {
            return ItemMatch.itemId(in.getItemId(), heldItemId);
        }
        if (in.hasTagsRoute()) {
            return ItemMatch.tags(in.getTags(), heldTags);
        }
        return true; // match-any
    }

    // ==================== per-socket ownership + sharing (decision 82: one owner per pile) ====================

    /**
     * PURE: may {@code player} add material to a socket's pile? A NON-EMPTY pile belongs to
     * exactly one player and only that player tops it up - {@code Share.Place} never opens
     * co-mingling. An EMPTY (or absent) pile is open to the stash's own owner always, and to
     * anyone else only under {@code Share.Place} (the first contributor then owns it until it
     * drains empty again). A non-empty pile that recorded no owner of its own falls back to the
     * stash owner; a stash with no owner at all (a fresh block) is open - placing is what creates
     * it.
     */
    static boolean canPlace(boolean sharePlace, @Nullable UUID stashOwner, @Nullable UUID pileOwner,
            boolean pileEmpty, @Nonnull UUID player) {
        if (!pileEmpty) {
            UUID owner = pileOwner != null ? pileOwner : stashOwner;
            return owner == null || player.equals(owner);
        }
        if (stashOwner == null || player.equals(stashOwner)) {
            return true;
        }
        return sharePlace;
    }

    /**
     * PURE: may {@code player} engage work that would consume from a socket's pile?
     * {@code owner} is the pile's EFFECTIVE owner (its own recorded one, else the stash's). An
     * empty pile gates nothing (there is nothing foreign to consume); a foreign non-empty pile
     * needs {@code Share.Use}.
     */
    static boolean canUse(boolean shareUse, @Nullable UUID owner, boolean pileEmpty, @Nonnull UUID player) {
        return pileEmpty || owner == null || player.equals(owner) || shareUse;
    }

    /**
     * PURE: may {@code player} take a socket's pile back out (press-F retrieval on its display
     * prop)? {@code owner} is the pile's effective owner; {@code Share.Reclaim} relaxes the
     * owner-only rule for that socket.
     */
    static boolean canReclaim(boolean shareReclaim, @Nullable UUID owner, @Nonnull UUID player) {
        return owner == null || player.equals(owner) || shareReclaim;
    }

    // ==================== placement routing (authored socket order) ====================

    /** Why a press placed nothing, most specific first - drives the keyed refusal toast. */
    enum PlacementDenial {
        /**
         * The material is protected: on the server-wide protect-list, or in the hole an Except carves
         * out of what a socket accepts. The most specific reason, and the one that survives a
         * socket-less custody's generic mapping, so a player is told the station will not take
         * the piece rather than that they hold nothing it works with.
         */
        PROTECTED,
        /** A socket accepted the material but its pile belongs to someone else (or Share.Place denied a fresh pile). */
        NOT_SHARED,
        /** A socket accepted the material but has no room left (its own cap, or the block total). */
        FULL,
        /** No Item socket accepts this material at all. */
        WRONG_INPUT
    }

    /** The routing answer: the receiving socket + quantity, or the most specific denial seen. */
    record PlacementRoute(@Nullable Custody.ResolvedSocket socket, int quantity,
            @Nullable PlacementDenial denial) {

        boolean placed() {
            return socket != null && quantity > 0;
        }
    }

    /**
     * PURE placement routing (decision 91/92): offer a held stack to {@code sockets} in AUTHORED
     * ORDER and return the FIRST Item socket that (a) accepts the material ({@code matches} - the
     * caller injects the live matcher: the socket's own {@code Match} when authored, else the
     * derived-from-recipe acceptance), (b) passes its pile's single-family lock, (c) passes the
     * per-pile ownership/share rule ({@link #canPlace}), and (d) has capacity left
     * ({@link #placeableQuantity(int, int, int, int, int, Integer)}'s min of press size, socket
     * room and block room). When nothing places, the returned denial is the most SPECIFIC reason
     * any socket got close: a share refusal outranks a full socket outranks nothing-matched.
     * Block-route sockets never receive placements and are skipped.
     */
    @Nonnull
    static PlacementRoute routePlacement(@Nonnull List<Custody.ResolvedSocket> sockets,
            @Nullable StationCustodyClaim claim, @Nonnull UUID player,
            @Nullable String heldItemId, int heldCount, @Nullable String[] heldResourceTypeIds,
            int custodyMaxQuantity,
            @Nonnull Predicate<Custody.ResolvedSocket> matches,
            @Nonnull Function<String, String[]> resourceTypesOf) {
        return routePlacement(sockets, claim, player, heldItemId, heldCount, heldResourceTypeIds, custodyMaxQuantity,
                matches, resourceTypesOf, StationCustodyHeap.Allowance.NONE, null);
    }

    /**
     * {@link #routePlacement} for a placer who may heap ({@code Work.Heap}, {@code heap}): a single-item
     * socket whose pile is full of its first piece still takes a further piece of the very same item, at or under the
     * allowance's quality ceiling ({@code heldQuality}, the value {@code hytale:item_quality} reads), while the heap is
     * short of its most ({@link StationCustodyHeap#room}). The heap's further pieces take no block room.
     */
    @Nonnull
    static PlacementRoute routePlacement(@Nonnull List<Custody.ResolvedSocket> sockets,
            @Nullable StationCustodyClaim claim, @Nonnull UUID player,
            @Nullable String heldItemId, int heldCount, @Nullable String[] heldResourceTypeIds,
            int custodyMaxQuantity,
            @Nonnull Predicate<Custody.ResolvedSocket> matches,
            @Nonnull Function<String, String[]> resourceTypesOf,
            @Nonnull StationCustodyHeap.Allowance heap, @Nullable Double heldQuality) {
        PlacementDenial denial = null;
        int blockTotal = claim != null ? claim.totalQuantity() : 0;
        for (Custody.ResolvedSocket socket : sockets) {
            if (!socket.itemRoute()) {
                continue;
            }
            Map<String, Integer> pileItems = claim != null ? claim.items(socket.id()) : null;
            if (!matches.test(socket)
                    || !pileAcceptsFamily(socket.singleFamily(), pileItems, heldItemId, heldResourceTypeIds,
                            resourceTypesOf)) {
                denial = mostSpecific(denial, PlacementDenial.WRONG_INPUT);
                continue;
            }
            UUID stashOwner = claim != null ? claim.ownerId : null;
            UUID pileOwner = claim != null ? claim.pileOwner(socket.id()) : null;
            boolean pileEmpty = pileItems == null || pileItems.isEmpty();
            if (!canPlace(socket.sharePlace(), stashOwner, pileOwner, pileEmpty, player)) {
                denial = mostSpecific(denial, PlacementDenial.NOT_SHARED);
                continue;
            }
            int pileTotal = claim != null ? claim.totalQuantity(socket.id()) : 0;
            int quantity = placeableQuantity(pileTotal, blockTotal, heldCount,
                    socket.maxQuantity(), custodyMaxQuantity, socket.placePerPress());
            if (quantity <= 0) {
                if (claim != null && heapPieceFits(heap, claim, socket, pileItems, pileTotal, heldItemId, heldQuality)) {
                    return new PlacementRoute(socket, 1, null);
                }
                denial = mostSpecific(denial, PlacementDenial.FULL);
                continue;
            }
            return new PlacementRoute(socket, quantity, null);
        }
        return new PlacementRoute(null, 0, denial);
    }

    /**
     * Does one further piece of {@code heldItemId} join the heap {@code claim}'s pile of {@code socket} already
     * keeps (its first piece is the pile's real unique stack)? False for a placer who may not heap, a socket that holds
     * more than one piece the classic way, or a pile with no real first piece.
     */
    static boolean heapPieceFits(@Nonnull StationCustodyHeap.Allowance heap, @Nonnull StationCustodyClaim claim,
            @Nonnull Custody.ResolvedSocket socket, @Nullable Map<String, Integer> pileItems, int pileTotal,
            @Nullable String heldItemId, @Nullable Double heldQuality) {
        if (!heap.heaps() || socket.maxQuantity() != 1) {
            return false;
        }
        ItemStack first = claim.uniqueStack(socket.id());
        return StationCustodyHeap.room(heap, socket.maxQuantity(), first != null ? first.getItemId() : null,
                pileItems, pileTotal, heldItemId, heldQuality) > 0;
    }

    /** The more specific of two denial reasons (enum order IS the precedence order). */
    @Nullable
    private static PlacementDenial mostSpecific(@Nullable PlacementDenial current, @Nonnull PlacementDenial seen) {
        if (current == null) {
            return seen;
        }
        return seen.ordinal() < current.ordinal() ? seen : current;
    }

    // ==================== block sockets (the world block IS the state) ====================

    /**
     * PURE: the world position a Block socket's {@code At} offset addresses from the station block
     * at {@code (x, y, z)}, composed with the station block's own facing exactly as
     * {@code Custody.Display} offsets are ({@link StationBlockFacing#rotateOffset}: authored
     * {@code +Z} = the block's front, {@code Y} vertical). Block yaw is a discrete quarter turn,
     * so the rotated components round back onto exact cells.
     */
    @Nonnull
    static int[] blockSocketTarget(int x, int y, int z, int atX, int atY, int atZ, double blockYawRadians) {
        double[] rotated = StationBlockFacing.rotateOffset(atX, atY, atZ, blockYawRadians);
        return new int[] {
                x + (int) Math.round(rotated[0]),
                y + (int) Math.round(rotated[1]),
                z + (int) Math.round(rotated[2])};
    }

    /**
     * PURE: does the block standing at a socket's target cell satisfy the socket's {@code Match}?
     * {@code baseItemId} is the world block's BASE item id (a state variant already normalized to
     * the block that authored the family); null, blank, or the engine's empty key means no block
     * stands there and nothing matches - a catch-all {@code Match} still needs a real block. The
     * identity resolvers are injected ({@code resourceTypesOf}/{@code tagsOf} answer for the base
     * id) so this stays testable without a live asset map; the match itself is the ONE
     * {@link #accepts} rule every other {@code ActionInput} site uses, so a catch-all
     * {@code Match} with an {@code Except} takes any block but the hole (the Function and Quality
     * routes read null - a block has no held-item function and carries no stack quality).
     */
    static boolean blockSocketMatches(@Nullable String baseItemId, @Nullable ActionInput match,
            @Nonnull Function<String, String[]> resourceTypesOf,
            @Nonnull Function<String, Map<String, String[]>> tagsOf) {
        if (baseItemId == null || baseItemId.isBlank() || "Empty".equalsIgnoreCase(baseItemId)) {
            return false;
        }
        return accepts(match, baseItemId, resourceTypesOf.apply(baseItemId), tagsOf.apply(baseItemId), null);
    }

    // ==================== socket addressing defaults ====================

    /**
     * PURE: the socket id a custody-routed Consume/Produce entry resolves to - the entry's own
     * {@code Socket} when authored, else the phase's group-level one, else the FIRST authored Item
     * socket ({@value StationCustodyClaim#MAIN_PILE} for a degenerate custody). Lowercased, the
     * one socket-id case rule.
     */
    @Nonnull
    static String socketIdFor(@Nullable String entrySocket, @Nullable String groupSocket,
            @Nonnull List<Custody.ResolvedSocket> sockets) {
        String authored = entrySocket != null && !entrySocket.isBlank() ? entrySocket : groupSocket;
        if (authored != null && !authored.isBlank()) {
            return authored.toLowerCase(Locale.ROOT);
        }
        return firstItemSocketId(sockets);
    }

    /** PURE: the first authored Item socket's id, else {@value StationCustodyClaim#MAIN_PILE}. */
    @Nonnull
    static String firstItemSocketId(@Nonnull List<Custody.ResolvedSocket> sockets) {
        for (Custody.ResolvedSocket socket : sockets) {
            if (socket.itemRoute()) {
                return socket.id();
            }
        }
        return StationCustodyClaim.MAIN_PILE;
    }
}
