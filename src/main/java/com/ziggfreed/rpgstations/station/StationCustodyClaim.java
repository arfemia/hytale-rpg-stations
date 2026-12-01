package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.ziggfreed.common.match.ItemMatch;
import com.ziggfreed.common.world.stash.BlockStash;
import com.ziggfreed.common.world.stash.StashPile;
import com.ziggfreed.rpgstations.asset.Custody;

/**
 * One block's placed-input custody claim, read as a VIEW over the block's persisted
 * {@link BlockStash}: WHO stood it up, WHAT its piles hold, keyed by socket id. Each socket's
 * contents live in the stash pile under that socket's id (insertion-ordered per pile,
 * oldest-placed-first - the drain order {@link StationCustody#drain} walks), and each pile records
 * its OWN owner (the first contributor), so a shared station can hold several players' materials
 * side by side without ever co-mingling them. A socket-less custody keeps its whole tally under
 * the one reserved {@value #MAIN_PILE} pile - the degenerate case every pre-socket stash already
 * is. The backing stash lives on the block's own chunk section (ziggfreed-common's
 * {@code BlockStashes} store, registered by the library at setup) and is saved and loaded WITH the
 * chunk, so placed input survives a disconnect, a restart and a chunk unload alike; each pile's
 * metadata-preserving {@code Unique} stack rides the stash's engine-codec item leaf and survives
 * the same way.
 *
 * <p><b>A claim is materialized fresh per touch</b> ({@code StationService#custodyClaimAt} resolves
 * the section live, never through a write-through cache). <b>Whoever mutates, marks:</b> a call
 * site that adds, drains, removes a pile or swaps a unique stack calls {@link #markDirty()} once
 * when done, or the change survives only until the section's next unload (the {@code BlockStashes}
 * dirty contract). Removing a whole claim goes through {@code BlockStashes.removeStashAt}, which
 * marks the section itself.
 *
 * <p>The display props' identities ({@code Ref}/{@code NetworkId}) are deliberately NOT here: a
 * network id is per-world and never boot-stable, so they live in {@code StationService}'s volatile
 * per-socket display side map and are respawned from the persisted stash on the block's first
 * touch after a restart.
 */
final class StationCustodyClaim {

    /**
     * The one reserved pile id a socket-less station's whole tally lives under - the SAME id
     * {@link Custody#effectiveSockets()} synthesizes for its degenerate socket, so today's shape
     * IS the one-socket case of the multi-pile layout.
     */
    static final String MAIN_PILE = Custody.MAIN_SOCKET_ID;

    /** The stash {@code Tag} prefix that marks a stash as this mod's, ahead of any other consumer's. */
    static final String TAG_PREFIX = "rpgstations:";

    /**
     * The stash-level owner: whoever stood the claim up (its first placer). Per-pile ownership is
     * {@link #pileOwner}; this is the fallback identity for a pile that recorded none, and the
     * anchor-claim / degenerate ownership gates' comparand.
     */
    @Nonnull final UUID ownerId;
    @Nonnull final String stationId;
    @Nonnull final String actionId;

    /**
     * The block this claim lives at (the SAME coordinates its block key encodes, stashed directly
     * rather than re-parsed out of the block-key string) - needed by the press-F RETRIEVAL path
     * ({@code StationService#retrieveCustody}), which is entered from the display ENTITY's own
     * interaction (no block-coordinate packet field to read, unlike every other custody call site
     * which already has {@code blockX}/{@code blockY}/{@code blockZ} in hand from the interaction
     * that triggered it).
     */
    final int blockX;
    final int blockY;
    final int blockZ;

    /** The live persisted stash this view reads and writes. */
    @Nonnull
    private final BlockStash stash;

    /** Flags the owning chunk section for a save; a no-op for a detached (test-built) view. */
    @Nonnull
    private final Runnable dirtyMarker;

    /**
     * A DETACHED view over a fresh stash, for the pure decision-core tests (and nothing else in
     * production): the same real {@link BlockStash} storage type, with nowhere to mark dirty.
     */
    StationCustodyClaim(@Nonnull UUID ownerId, @Nonnull String stationId, @Nonnull String actionId,
            int blockX, int blockY, int blockZ) {
        this(ownerId, stationId, actionId, blockX, blockY, blockZ,
                detachedStash(ownerId, stationId, actionId), () -> { });
    }

    private static BlockStash detachedStash(@Nonnull UUID ownerId, @Nonnull String stationId,
            @Nonnull String actionId) {
        BlockStash stash = new BlockStash();
        stampNewStash(stash, ownerId, stationId, actionId);
        return stash;
    }

    private StationCustodyClaim(@Nonnull UUID ownerId, @Nonnull String stationId, @Nonnull String actionId,
            int blockX, int blockY, int blockZ, @Nonnull BlockStash stash, @Nonnull Runnable dirtyMarker) {
        this.ownerId = ownerId;
        this.stationId = stationId;
        this.actionId = actionId;
        this.blockX = blockX;
        this.blockY = blockY;
        this.blockZ = blockZ;
        this.stash = stash;
        this.dirtyMarker = dirtyMarker;
    }

    /**
     * The claim view over one resolved stash, or {@code null} when the stash is absent, belongs to
     * another consumer (a {@code Tag} this mod did not write), or records no readable owner at all
     * (neither a stash-level owner nor any pile's). {@code dirtyMarker} is what
     * {@link #markDirty()} runs - the caller binds it to the stash's own section.
     */
    @Nullable
    static StationCustodyClaim of(@Nullable BlockStash stash, int blockX, int blockY, int blockZ,
            @Nonnull Runnable dirtyMarker) {
        if (stash == null) {
            return null;
        }
        String tag = stash.getTag();
        String stationId = stationIdOfTag(tag);
        String actionId = actionIdOfTag(tag);
        if (stationId == null || actionId == null) {
            return null;
        }
        UUID owner = parseUuid(stash.getOwner());
        if (owner == null) {
            Map<String, StashPile> piles = stash.getPiles();
            if (piles != null) {
                for (StashPile pile : piles.values()) {
                    owner = pile != null ? parseUuid(pile.getOwner()) : null;
                    if (owner != null) {
                        break;
                    }
                }
            }
        }
        if (owner == null) {
            return null;
        }
        return new StationCustodyClaim(owner, stationId, actionId, blockX, blockY, blockZ, stash, dirtyMarker);
    }

    // ==================== the stash Tag (station/action + pattern identity, restart-stable) ====================
    //
    // Three tag shapes, all under the one TAG_PREFIX (so the foreign-consumer refusal treats every
    // one of them as ours):
    //   rpgstations:<station>/<action>                            - plain custody (the classic tag)
    //   rpgstations:<station>/<action>|pattern=<patternId>/<v>    - custody at a pattern-activated anchor
    //   rpgstations:|pattern=<patternId>/<v>                      - an activated anchor nobody engaged yet
    // The pattern segment records WHICH pattern stands at the anchor and in WHICH variant (the
    // orientation index), so a break re-walk and a revert can answer both across restarts with no
    // stored membership.

    /** The separator that opens the pattern segment of a stash {@code Tag}. */
    static final String PATTERN_SEGMENT = "|pattern=";

    /** True when the tag is this mod's (any of its shapes); false for null or another consumer's. */
    static boolean isOurTag(@Nullable String tag) {
        return tag != null && tag.startsWith(TAG_PREFIX);
    }

    /** The {@code Tag} value a claim's stash carries: this mod's prefix plus the owning station and action ids. */
    @Nonnull
    static String encodeTag(@Nonnull String stationId, @Nonnull String actionId) {
        return TAG_PREFIX + stationId + "/" + actionId;
    }

    /** The tag's custody half (everything before any pattern segment; the whole tag when none). */
    @Nonnull
    private static String custodyHalf(@Nonnull String tag) {
        int at = tag.indexOf(PATTERN_SEGMENT);
        return at >= 0 ? tag.substring(0, at) : tag;
    }

    /** The tag's pattern segment including its separator, or {@code ""} when none. */
    @Nonnull
    static String patternSegmentOf(@Nullable String tag) {
        if (tag == null) {
            return "";
        }
        int at = tag.indexOf(PATTERN_SEGMENT);
        return at >= 0 ? tag.substring(at) : "";
    }

    /** The station id a stash {@code Tag} encodes, or {@code null} for a tag this mod did not write. */
    @Nullable
    static String stationIdOfTag(@Nullable String tag) {
        if (tag == null || !tag.startsWith(TAG_PREFIX)) {
            return null;
        }
        String custody = custodyHalf(tag);
        int slash = custody.indexOf('/', TAG_PREFIX.length());
        if (slash <= TAG_PREFIX.length()) {
            return null;
        }
        return custody.substring(TAG_PREFIX.length(), slash);
    }

    /** The action id a stash {@code Tag} encodes, or {@code null} for a tag this mod did not write. */
    @Nullable
    static String actionIdOfTag(@Nullable String tag) {
        if (stationIdOfTag(tag) == null) {
            return null;
        }
        String custody = custodyHalf(tag);
        String actionId = custody.substring(custody.indexOf('/', TAG_PREFIX.length()) + 1);
        return actionId.isBlank() ? null : actionId;
    }

    /** The pattern id a stash {@code Tag}'s pattern segment names (lowercase), or {@code null} when none. */
    @Nullable
    static String patternIdOfTag(@Nullable String tag) {
        if (!isOurTag(tag)) {
            return null;
        }
        String segment = patternSegmentOf(tag);
        if (segment.isEmpty()) {
            return null;
        }
        String body = segment.substring(PATTERN_SEGMENT.length());
        int slash = body.indexOf('/');
        String patternId = slash >= 0 ? body.substring(0, slash) : body;
        return patternId.isBlank() ? null : patternId.toLowerCase(java.util.Locale.ROOT);
    }

    /** The variant index a stash {@code Tag}'s pattern segment recorded, or {@code null} when absent/unparseable. */
    @Nullable
    static Integer patternVariantOfTag(@Nullable String tag) {
        if (patternIdOfTag(tag) == null) {
            return null;
        }
        String body = patternSegmentOf(tag).substring(PATTERN_SEGMENT.length());
        int slash = body.indexOf('/');
        if (slash < 0 || slash + 1 >= body.length()) {
            return null;
        }
        try {
            return Integer.parseInt(body.substring(slash + 1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * {@code existingTag} with its pattern segment set to {@code (patternId, variantIndex)}: a
     * null/blank/foreign existing tag yields the pattern-only shape (no custody half yet); one of
     * ours keeps its custody half and replaces any prior segment.
     */
    @Nonnull
    static String withPatternSegment(@Nullable String existingTag, @Nonnull String patternId, int variantIndex) {
        String segment = PATTERN_SEGMENT + patternId.toLowerCase(java.util.Locale.ROOT) + "/" + variantIndex;
        if (!isOurTag(existingTag)) {
            return TAG_PREFIX + segment;
        }
        return custodyHalf(existingTag) + segment;
    }

    /** {@code tag} with its pattern segment removed (the plain custody tag; the prefix alone when custody-less). */
    @Nonnull
    static String withoutPatternSegment(@Nonnull String tag) {
        return custodyHalf(tag);
    }

    /**
     * The PATTERN-ONLY shape of {@code tag} (the prefix plus its pattern segment, custody half
     * dropped): what a pattern-activated anchor's stash demotes to when its last pile drains -
     * the structure mark must outlive the custody record, or a later ring break could no longer
     * revert the build. The caller ensures a segment exists ({@link #patternIdOfTag} non-null).
     */
    @Nonnull
    static String demotedToPatternOnly(@Nonnull String tag) {
        return TAG_PREFIX + patternSegmentOf(tag);
    }

    @Nullable
    private static UUID parseUuid(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    // ==================== per-socket piles ====================

    /** The pile under this socket id, or {@code null} when nothing was ever placed there. */
    @Nullable
    StashPile pile(@Nonnull String socketId) {
        return stash.pile(socketId);
    }

    /**
     * The live, mutable per-socket tally the drain/available cores iterate and mutate. A socket
     * with no pile answers a FRESH empty map (a drain over it removes nothing, an available over
     * it counts nothing) - reading never mints a pile in the persisted stash.
     */
    @Nonnull
    Map<String, Integer> items(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        return pile != null ? pile.itemsMutable() : new LinkedHashMap<>();
    }

    /**
     * Adds {@code quantity} of {@code itemId} to the socket's pile, creating it on first use.
     * {@code adder} non-null stamps the pile's owner when the pile is EMPTY (or never recorded
     * one) - the first-contributor-owns rule, which is also what re-opens a pile the moment it
     * drains empty; pass {@code null} to leave ownership untouched (a refund back into a pile must
     * never re-own it).
     */
    void addTo(@Nonnull String socketId, @Nullable UUID adder, @Nonnull String itemId, int quantity) {
        if (quantity <= 0) {
            return;
        }
        StashPile pile = stash.ensurePile(socketId);
        Map<String, Integer> items = pile.getItems();
        boolean wasEmpty = items == null || items.isEmpty();
        if (adder != null && (wasEmpty || pile.getOwner() == null)) {
            pile.setOwner(adder.toString());
        }
        pile.itemsMutable().merge(itemId, quantity, Integer::sum);
    }

    /** The socket pile's recorded owner, falling back to the stash-level {@link #ownerId} for a pile that recorded none; null when the pile is absent. */
    @Nullable
    UUID pileOwner(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        if (pile == null) {
            return null;
        }
        UUID owner = parseUuid(pile.getOwner());
        return owner != null ? owner : ownerId;
    }

    /** The socket pile's item count (its unique stack not double-counted; the tally already carries it). */
    int totalQuantity(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        return pile != null ? tallyOf(pile) : 0;
    }

    /** The socket pile's item ids and counts as kept (null for an absent pile); read only, never written through. */
    @Nullable
    Map<String, Integer> pileItems(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        return pile != null ? pile.getItems() : null;
    }

    /** True when the socket's pile holds no items (absent piles included). */
    boolean isEmpty(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        Map<String, Integer> items = pile != null ? pile.getItems() : null;
        return items == null || items.isEmpty();
    }

    /** Every pile id currently in the stash, in insertion order. */
    @Nonnull
    List<String> pileIds() {
        Map<String, StashPile> piles = stash.getPiles();
        return piles != null ? List.copyOf(piles.keySet()) : List.of();
    }

    /** The pile ids OWNED by {@code player} (a pile that recorded no owner counts as the stash owner's). */
    @Nonnull
    List<String> pileIdsOwnedBy(@Nonnull UUID player) {
        List<String> out = new ArrayList<>();
        for (String socketId : pileIds()) {
            if (player.equals(pileOwner(socketId))) {
                out.add(socketId);
            }
        }
        return out;
    }

    /** Removes the socket's pile outright (the caller has settled its contents and marks dirty). */
    void removePile(@Nonnull String socketId) {
        Map<String, StashPile> piles = stash.getPiles();
        if (piles != null) {
            piles.remove(socketId);
        }
    }

    /** True while ANY pile remains in the stash (empty ones included - a standing pile keeps its record). */
    boolean hasAnyPile() {
        Map<String, StashPile> piles = stash.getPiles();
        return piles != null && !piles.isEmpty();
    }

    /**
     * The socket pile's metadata-bearing unique stack (see {@link #uniqueStack()}), or null. A
     * stack the tally no longer counts ({@link StationCustody#uniqueDrained}: the piece was
     * consumed, or a pile saved with the stack dangling) reads as absent here - a Unique-only pile
     * holds nothing, hands nothing back, and its stale leaf goes with the pile when the pile is
     * removed or the next placement replaces it.
     */
    @Nullable
    ItemStack uniqueStack(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        ItemStack unique = pile != null ? pile.getUnique() : null;
        if (unique == null) {
            return null;
        }
        return StationCustody.uniqueDrained(uniqueItemId(unique), pile.getItems()) ? null : unique;
    }

    /** Sets/replaces the socket pile's metadata-preserving unique stack (creating the pile on first use). */
    void setUniqueStack(@Nonnull String socketId, @Nullable ItemStack stack) {
        stash.ensurePile(socketId).setUnique(stack);
    }

    /**
     * Takes the socket pile's unique stack OFF the pile when a drain has emptied the tally of its
     * item (the custody consume fix: the piece is destroyed, so the stack that WAS the piece goes
     * with it), answering the stack taken so the caller can ledger it for a refund. Null when the
     * pile keeps its unique stack, or never had one. The caller marks dirty.
     */
    @Nullable
    ItemStack takeUniqueIfDrained(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        ItemStack unique = pile != null ? pile.getUnique() : null;
        if (unique == null || !StationCustody.uniqueDrained(uniqueItemId(unique), pile.getItems())) {
            return null;
        }
        pile.setUnique(null);
        // A heap's further stacks went with the last of its item too (a caller that ledgers them
        // takes them first, through takeHeapDrained), so none outlives the piece it stood beside.
        pile.setUniques(null);
        return unique;
    }

    /** The unique stack's item id, read through a guard so a stack the engine cannot read never breaks a drain. */
    @Nullable
    private static String uniqueItemId(@Nonnull ItemStack unique) {
        try {
            return unique.getItemId();
        } catch (Throwable t) {
            return null;
        }
    }

    /** A stack's quantity, read through a guard; an unreadable stack counts as one. */
    private static int quantityOf(@Nonnull ItemStack stack) {
        try {
            return Math.max(1, stack.getQuantity());
        } catch (Throwable t) {
            return 1;
        }
    }

    // ==================== the heap (Work.Heap): further real stacks beside the unique one ====================
    //
    // The pile's tally counts every piece of the heap; its Uniques leaf keeps each further piece as
    // its own real stack, oldest first, beside the unique stack (the first piece). A further stack
    // stands for a piece only while the tally still counts it (StationCustodyHeap#countedExtras), so
    // a drain that took part of the heap leaves the stacks past the tally as the ones it consumed.

    /**
     * The heap's further real stacks the tally still counts, oldest first, beside the unique stack;
     * empty for a pile that keeps none, or whose first piece is gone.
     */
    @Nonnull
    List<ItemStack> heapStacks(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        if (pile == null) {
            return List.of();
        }
        List<ItemStack> extras = pile.getUniques();
        ItemStack unique = extras.isEmpty() ? null : uniqueStack(socketId);
        if (unique == null) {
            return List.of();
        }
        int counted = countedHeap(pile, unique, extras, 0);
        return List.copyOf(extras.subList(0, counted));
    }

    /** How many pieces the socket's heap holds, its first included; 0 when the pile is no heap. */
    int heapPieces(@Nonnull String socketId) {
        List<ItemStack> extras = heapStacks(socketId);
        return extras.isEmpty() ? 0 : 1 + extras.size();
    }

    /**
     * Keeps one more real stack in the socket's heap, after the caller counted it into the tally
     * ({@link #addTo}): any stack the tally no longer counts (a drain's leftover) is dropped first,
     * so the new piece is never hidden behind a stale one. The caller marks dirty.
     */
    void addHeapStack(@Nonnull String socketId, @Nonnull ItemStack stack) {
        StashPile pile = stash.ensurePile(socketId);
        ItemStack unique = uniqueStack(socketId);
        List<ItemStack> extras = pile.getUniques();
        int kept = unique == null ? 0 : countedHeap(pile, unique, extras, quantityOf(stack));
        List<ItemStack> next = new ArrayList<>(extras.subList(0, kept));
        next.add(stack);
        pile.setUniques(next);
    }

    /**
     * Takes the heap's real stacks a drain consumed OFF the pile: those past what the tally still
     * counts (every one, once the first piece is gone as well), answered in pile order for the refund
     * ledger and the consumption report. Empty when the drain took none. The caller marks dirty.
     */
    @Nonnull
    List<ItemStack> takeHeapDrained(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        if (pile == null) {
            return List.of();
        }
        List<ItemStack> extras = pile.getUniques();
        if (extras.isEmpty()) {
            return List.of();
        }
        int kept = heapStacks(socketId).size();
        if (kept >= extras.size()) {
            return List.of();
        }
        List<ItemStack> taken = List.copyOf(extras.subList(kept, extras.size()));
        pile.setUniques(extras.subList(0, kept));
        return taken;
    }

    /**
     * How many of {@code extras} the pile's tally counts beside {@code unique}, holding back
     * {@code reserved} pieces of room for a stack the caller has counted but not yet kept.
     */
    private static int countedHeap(@Nonnull StashPile pile, @Nonnull ItemStack unique,
            @Nonnull List<ItemStack> extras, int reserved) {
        String itemId = uniqueItemId(unique);
        int tally = 0;
        Map<String, Integer> items = pile.getItems();
        if (itemId != null && items != null) {
            for (Map.Entry<String, Integer> e : items.entrySet()) {
                if (e.getValue() != null && e.getValue() > 0 && ItemMatch.itemId(itemId, e.getKey())) {
                    tally += e.getValue();
                }
            }
        }
        List<Integer> quantities = new ArrayList<>(extras.size());
        for (ItemStack extra : extras) {
            quantities.add(quantityOf(extra));
        }
        return StationCustodyHeap.countedExtras(tally - quantityOf(unique) - reserved,
                StationCustodyHeap.quantities(quantities));
    }

    /**
     * One concrete {@link ItemStack} per tallied item id of ONE socket's pile - prefers its unique
     * stack (metadata preserved) while the tally still counts it; a drained unique stack is not
     * handed back (see {@link #uniqueStack(String)}). A heap hands back its unique stack and every
     * further real stack the tally counts, each as itself, and anything the tally counts beyond
     * them as bare stacks, so no piece of a heap is ever lost.
     */
    @Nonnull
    List<ItemStack> toItemStacks(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        if (pile == null) {
            return List.of();
        }
        ItemStack unique = uniqueStack(socketId);
        List<ItemStack> heap = unique != null ? heapStacks(socketId) : List.of();
        if (unique != null && !heap.isEmpty()) {
            List<ItemStack> out = new ArrayList<>(1 + heap.size());
            out.add(unique);
            out.addAll(heap);
            Map<String, Integer> rest = StationCustodyLedger.countsBesidePieces(
                    pile.getItems() != null ? pile.getItems() : Map.of(), out);
            for (Map.Entry<String, Integer> e : rest.entrySet()) {
                if (e.getValue() != null && e.getValue() > 0) {
                    out.add(new ItemStack(e.getKey(), e.getValue()));
                }
            }
            return out;
        }
        if (unique != null) {
            return List.of(unique);
        }
        Map<String, Integer> items = pile.getItems();
        if (items == null) {
            return List.of();
        }
        List<ItemStack> out = new ArrayList<>(items.size());
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0) {
                out.add(new ItemStack(e.getKey(), e.getValue()));
            }
        }
        return out;
    }

    // ==================== the doneness window record (decision 87) ====================
    //
    // ONE ready window per stash, recorded on persisted leaves so it survives a restart exactly
    // like the pile it watches: the stash-level ProgressGameTime is the window's (re)start in
    // WORLD GAME TIME, and the windowed pile carries StationDoneness.BATCHES_KEY in its
    // PendingCycles map (the pile holding the key IS the windowed pile; the value is how many
    // produce batches landed while the window was open). The stash-level LastGameTime leaf is
    // deliberately NOT touched here - it is reserved for the unattended pass's last-settled
    // catch-up clock. Whoever mutates, marks (the standing dirty contract).

    /** The open window's start in world game-time ms (stash {@code ProgressGameTime}), or null when no window. */
    @Nullable
    Long donenessWindowStart() {
        return stash.getProgressGameTime();
    }

    /** Clears the window's start stamp (the batches key goes separately, with its pile). */
    void clearDonenessWindowStamp() {
        stash.setProgressGameTime(null);
    }

    /** Closes the whole window: the start stamp AND every pile's batches key (overdone marks stay). */
    void clearDonenessWindow() {
        stash.setProgressGameTime(null);
        Map<String, StashPile> piles = stash.getPiles();
        if (piles == null) {
            return;
        }
        for (StashPile pile : piles.values()) {
            Map<String, Integer> pending = pile != null ? pile.getPendingCycles() : null;
            if (pending != null) {
                pending.remove(StationDoneness.BATCHES_KEY);
            }
        }
    }

    /**
     * The socket id of the pile carrying the open window's {@link StationDoneness#BATCHES_KEY},
     * or null when no pile does. A stash whose start stamp survived without any keyed pile (a
     * gathered pile, a demoted stash) has no window - the settle self-heals the stale stamp.
     */
    @Nullable
    String donenessWindowSocketId() {
        Map<String, StashPile> piles = stash.getPiles();
        if (piles == null) {
            return null;
        }
        for (Map.Entry<String, StashPile> e : piles.entrySet()) {
            StashPile pile = e.getValue();
            Map<String, Integer> pending = pile != null ? pile.getPendingCycles() : null;
            if (pending != null && pending.containsKey(StationDoneness.BATCHES_KEY)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** The open window's produced-batch count on this socket's pile (0 when it carries none). */
    int donenessBatches(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        Map<String, Integer> pending = pile != null ? pile.getPendingCycles() : null;
        Integer batches = pending != null ? pending.get(StationDoneness.BATCHES_KEY) : null;
        return batches != null && batches > 0 ? batches : 0;
    }

    /**
     * Records one produced batch landing in {@code socketId}'s pile and (re)stamps the window
     * start to {@code nowGameMs}: a stash holds ONE window, so a batches key standing on a
     * DIFFERENT pile moves here (last producer wins), and a standing overdone mark on this pile is
     * cleared (fresh output supersedes the collapsed look). Returns the new batch count - {@code 1}
     * means the window just OPENED (the caller fires the ready moment/flip on exactly that).
     */
    int noteDonenessBatch(@Nonnull String socketId, long nowGameMs) {
        boolean freshWindow = stash.getProgressGameTime() == null;
        Map<String, StashPile> piles = stash.getPiles();
        if (piles != null) {
            for (Map.Entry<String, StashPile> e : piles.entrySet()) {
                if (e.getValue() == null) {
                    continue;
                }
                // A different pile's key moves here (one window per stash); a stale key on THIS
                // pile with no open stamp is a closed window's leftover, reset rather than resumed.
                if (!e.getKey().equals(socketId) || freshWindow) {
                    Map<String, Integer> pending = e.getValue().getPendingCycles();
                    if (pending != null) {
                        pending.remove(StationDoneness.BATCHES_KEY);
                    }
                }
            }
        }
        Map<String, Integer> pending = stash.ensurePile(socketId).pendingCyclesMutable();
        pending.remove(StationDoneness.OVERDONE_KEY);
        int batches = pending.merge(StationDoneness.BATCHES_KEY, 1, Integer::sum);
        stash.setProgressGameTime(nowGameMs);
        return batches;
    }

    /** True when this socket's pile wears the collapsed-overdone mark (drives the Overdone resting look). */
    boolean donenessOverdoneMarked(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        Map<String, Integer> pending = pile != null ? pile.getPendingCycles() : null;
        return pending != null && pending.containsKey(StationDoneness.OVERDONE_KEY);
    }

    /** True when ANY pile wears the collapsed-overdone mark. */
    boolean anyDonenessOverdoneMarked() {
        Map<String, StashPile> piles = stash.getPiles();
        if (piles == null) {
            return false;
        }
        for (String socketId : piles.keySet()) {
            if (socketId != null && donenessOverdoneMarked(socketId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Commits an expired window's collapse on {@code socketId}'s pile: the whole counted tally is
     * REPLACED by {@code replacement} (the pile's owner and {@code Unique} stack untouched), the
     * batches key comes off, the overdone mark goes on, and the window's start stamp clears. The
     * caller marks dirty and handles the block flip/moment.
     */
    void settleDonenessOverdone(@Nonnull String socketId, @Nonnull Map<String, Integer> replacement) {
        StashPile pile = stash.ensurePile(socketId);
        Map<String, Integer> items = pile.itemsMutable();
        items.clear();
        items.putAll(replacement);
        Map<String, Integer> pending = pile.pendingCyclesMutable();
        pending.remove(StationDoneness.BATCHES_KEY);
        pending.put(StationDoneness.OVERDONE_KEY, 1);
        stash.setProgressGameTime(null);
    }

    // ==================== the unattended record (decision 90) ====================
    //
    // The stash-level LastGameTime leaf is the unattended pass's catch-up clock (when this block
    // was last settled, in WORLD GAME TIME), and the produce pile's PendingCycles carries the
    // accrued settled-cycle counts under StationUnattended.ACCRUAL_KEY_PREFIX - deliberately
    // outside the reserved "doneness:" namespace, so the two records share a pile without ever
    // sharing a key. Whoever mutates, marks (the standing dirty contract).

    /** The unattended catch-up clock in world game-time ms (stash {@code LastGameTime}), or null before the first stamp. */
    @Nullable
    Long unattendedLastGameTime() {
        return stash.getLastGameTime();
    }

    /** (Re)stamps the unattended catch-up clock; null clears it. The caller marks dirty. */
    void setUnattendedLastGameTime(@Nullable Long gameTimeMs) {
        stash.setLastGameTime(gameTimeMs);
    }

    /**
     * The socket pile's live {@code PendingCycles} map (a socket with no pile answers a fresh
     * empty map - reading never mints a pile in the persisted stash, mirroring {@link #items}).
     */
    @Nonnull
    Map<String, Integer> pendingCycles(@Nonnull String socketId) {
        StashPile pile = stash.pile(socketId);
        return pile != null ? pile.pendingCyclesMutable() : new LinkedHashMap<>();
    }

    /** Accrues {@code count} onto {@code key} in the socket pile's {@code PendingCycles} (creating the pile on first use). */
    void accruePendingCycles(@Nonnull String socketId, @Nonnull String key, int count) {
        if (count <= 0) {
            return;
        }
        stash.ensurePile(socketId).pendingCyclesMutable().merge(key, count, Integer::sum);
    }

    /**
     * Takes EVERY unattended accrual key off the given sockets' piles, answering the removed
     * key-to-count map in pile-then-key insertion order - the gather's one consume-the-record
     * read. Doneness keys (and any other namespace) stay untouched. The caller marks dirty when
     * the answer is non-empty.
     */
    @Nonnull
    Map<String, Integer> drainAccruedCycles(@Nonnull List<String> socketIds) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String socketId : socketIds) {
            StashPile pile = stash.pile(socketId);
            Map<String, Integer> pending = pile != null ? pile.getPendingCycles() : null;
            if (pending == null || pending.isEmpty()) {
                continue;
            }
            Iterator<Map.Entry<String, Integer>> it = pending.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Integer> e = it.next();
                if (StationUnattended.isAccrualKey(e.getKey())) {
                    if (e.getValue() != null && e.getValue() > 0) {
                        out.merge(e.getKey(), e.getValue(), Integer::sum);
                    }
                    it.remove();
                }
            }
        }
        return out;
    }

    // ==================== the unattended load stamp (Work.Unattended.Requires / MaxQuantity) ====================
    //
    // What a LOAD decided about unattended work, stamped as it was placed and kept on the pile it went into under
    // the reserved "unattended:" PendingCycles keys (outside the "accrual:" and "doneness:" namespaces, so a gather
    // and a ready window never touch it): ARMED once a loader the action's gate passes for placed material, and LEFT,
    // the input units the unattended pass may still spend. ONE stamp per stash: a new stamp moves it to the pile the
    // newest load went into. It lives as long as the pile does, so it goes with a stash that is emptied and removed.

    /** The reserved {@code PendingCycles} key of the armed mark (value 1). */
    static final String UNATTENDED_ARMED_KEY = "unattended:armed";

    /** The reserved {@code PendingCycles} key of the input units unattended work may still spend. */
    static final String UNATTENDED_LEFT_KEY = "unattended:left";

    /**
     * Stamps a load onto {@code socketId}'s pile: ARMED, and {@code left} input units for unattended work (null = no
     * allowance, the whole pile). Any stamp another pile carried moves here. The caller marks dirty.
     */
    void stampUnattendedLoad(@Nonnull String socketId, @Nullable Integer left) {
        clearUnattendedStamp();
        Map<String, Integer> pending = stash.ensurePile(socketId).pendingCyclesMutable();
        pending.put(UNATTENDED_ARMED_KEY, 1);
        if (left != null) {
            pending.put(UNATTENDED_LEFT_KEY, Math.max(0, left));
        }
    }

    /** True when a load armed this stash for unattended work. */
    boolean unattendedArmed() {
        return unattendedStampValue(UNATTENDED_ARMED_KEY) != null;
    }

    /** The input units unattended work may still spend, or null when no load set an allowance (the whole pile). */
    @Nullable
    Integer unattendedLeft() {
        return unattendedStampValue(UNATTENDED_LEFT_KEY);
    }

    /**
     * Sets the allowance to {@code left} on whichever pile carries the stamp, or on {@code socketId}'s when none
     * does (an allowance first set by the pass itself, for a pile loaded before the action asked one). The caller
     * marks dirty when it matters.
     */
    void setUnattendedLeft(@Nonnull String socketId, int left) {
        String holder = unattendedStampSocket();
        stash.ensurePile(holder != null ? holder : socketId).pendingCyclesMutable()
                .put(UNATTENDED_LEFT_KEY, Math.max(0, left));
    }

    @Nullable
    private Integer unattendedStampValue(@Nonnull String key) {
        String holder = unattendedStampSocket(key);
        if (holder == null) {
            return null;
        }
        Integer value = stash.pile(holder).getPendingCycles().get(key);
        return value != null && value >= 0 ? value : null;
    }

    @Nullable
    private String unattendedStampSocket() {
        String armed = unattendedStampSocket(UNATTENDED_ARMED_KEY);
        return armed != null ? armed : unattendedStampSocket(UNATTENDED_LEFT_KEY);
    }

    @Nullable
    private String unattendedStampSocket(@Nonnull String key) {
        Map<String, StashPile> piles = stash.getPiles();
        if (piles == null) {
            return null;
        }
        for (Map.Entry<String, StashPile> e : piles.entrySet()) {
            Map<String, Integer> pending = e.getValue() != null ? e.getValue().getPendingCycles() : null;
            if (pending != null && pending.containsKey(key)) {
                return e.getKey();
            }
        }
        return null;
    }

    private void clearUnattendedStamp() {
        Map<String, StashPile> piles = stash.getPiles();
        if (piles == null) {
            return;
        }
        for (StashPile pile : piles.values()) {
            Map<String, Integer> pending = pile != null ? pile.getPendingCycles() : null;
            if (pending != null) {
                pending.remove(UNATTENDED_ARMED_KEY);
                pending.remove(UNATTENDED_LEFT_KEY);
            }
        }
    }

    /** True when any of the given sockets' piles carries an unattended accrual key. */
    boolean carriesAccruedCycles(@Nonnull List<String> socketIds) {
        for (String socketId : socketIds) {
            StashPile pile = stash.pile(socketId);
            Map<String, Integer> pending = pile != null ? pile.getPendingCycles() : null;
            if (pending == null) {
                continue;
            }
            for (Map.Entry<String, Integer> e : pending.entrySet()) {
                if (StationUnattended.isAccrualKey(e.getKey()) && e.getValue() != null && e.getValue() > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    // ==================== the degenerate (main-pile) view ====================

    /** The live, mutable {@value #MAIN_PILE} tally - the socket-less view the pure decision cores default to. */
    @Nonnull
    Map<String, Integer> items() {
        return stash.ensurePile(MAIN_PILE).itemsMutable();
    }

    /** Adds to the {@value #MAIN_PILE} pile as the stash owner (the socket-less placement shape). */
    void add(@Nonnull String itemId, int quantity) {
        addTo(MAIN_PILE, ownerId, itemId, quantity);
    }

    /**
     * The item count across EVERY pile - the per-block total the custody-level {@code MaxQuantity}
     * caps - with each heap counted as the one placement its first piece made
     * ({@link StationCustodyHeap#capUnits}: its further pieces never take block room).
     */
    int totalQuantity() {
        Map<String, StashPile> piles = stash.getPiles();
        if (piles == null) {
            return 0;
        }
        int total = 0;
        for (Map.Entry<String, StashPile> e : piles.entrySet()) {
            StashPile pile = e.getValue();
            if (pile == null) {
                continue;
            }
            int heapQuantity = 0;
            if (e.getKey() != null && !pile.getUniques().isEmpty()) {
                for (ItemStack extra : heapStacks(e.getKey())) {
                    heapQuantity += quantityOf(extra);
                }
            }
            total += StationCustodyHeap.capUnits(tallyOf(pile), heapQuantity);
        }
        return total;
    }

    /** True when NO pile holds any item. */
    boolean isEmpty() {
        Map<String, StashPile> piles = stash.getPiles();
        if (piles == null) {
            return true;
        }
        for (StashPile pile : piles.values()) {
            Map<String, Integer> items = pile != null ? pile.getItems() : null;
            if (items != null && !items.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static int tallyOf(@Nonnull StashPile pile) {
        Map<String, Integer> items = pile.getItems();
        if (items == null) {
            return 0;
        }
        int total = 0;
        for (Integer q : items.values()) {
            if (q != null) {
                total += q;
            }
        }
        return total;
    }

    /**
     * The real, metadata-bearing placed stack of the {@value #MAIN_PILE} pile (the engine-codec
     * {@code Unique} leaf, so durability and any prior enhancement survive a restart with the
     * stash), or {@code null} for a bulk fungible-resource claim.
     */
    @Nullable
    ItemStack uniqueStack() {
        return uniqueStack(MAIN_PILE);
    }

    /** Sets/replaces the {@value #MAIN_PILE} pile's metadata-preserving unique stack (the Stamp step's commit phase writes the mutated result back here). */
    void setUniqueStack(@Nullable ItemStack stack) {
        setUniqueStack(MAIN_PILE, stack);
    }

    /**
     * Flags the owning chunk section as needing a save. Call ONCE after a batch of in-place
     * mutations (adds, a drain, a pile removal, a unique-stack swap) - without it the engine has
     * no reason to write the section out, and the mutation survives only until the section's next
     * unload.
     */
    void markDirty() {
        dirtyMarker.run();
    }

    /** One concrete {@link ItemStack} per tallied item id across EVERY pile, for the drop-everything paths (a block break). */
    @Nonnull
    List<ItemStack> toItemStacks() {
        List<ItemStack> out = new ArrayList<>();
        for (String socketId : pileIds()) {
            out.addAll(toItemStacks(socketId));
        }
        return out;
    }

    /**
     * The identity stamp for a stash minted by {@code StationService#ensureClaimAt}: this mod's
     * tag plus the stash-level owner, so a freshly created stash always records enough to survive
     * a save and to resolve back into a claim. Piles are minted by the first {@link #addTo} into
     * each socket, which is also what records each pile's own owner. A pattern segment already on
     * the stash (a pattern-activated anchor being engaged for the first time) is PRESERVED - the
     * custody half is written in front of it, never over it.
     */
    static void stampNewStash(@Nonnull BlockStash stash, @Nonnull UUID ownerId,
            @Nonnull String stationId, @Nonnull String actionId) {
        stash.setTag(encodeTag(stationId, actionId) + patternSegmentOf(stash.getTag()));
        stash.setOwner(ownerId.toString());
    }
}
