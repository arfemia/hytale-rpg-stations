package com.ziggfreed.rpgstations.station;

import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.ziggfreed.common.match.ItemMatch;

/**
 * The PURE rules of a custody heap ({@code Work.Heap}): several pieces of ONE item kept in a
 * single-item socket, each as its own real stack, so wear and stamps travel with every piece.
 *
 * <p><b>The shape.</b> The first piece is the pile's ordinary unique stack, placed the classic way.
 * Each further piece is counted into the pile's tally AND kept as its own stack in the pile's
 * further-stacks leaf, oldest first. A further stack stands for a piece only while the tally still
 * counts it ({@link #countedExtras}): a drain that takes some of the heap leaves the tally short, and
 * the stacks past what it still counts are the ones it consumed, taken off the pile for the refund
 * ledger and the consumption report. So the tally stays the one truth every count-based path reads
 * (availability, the drain, the batch's feed), and the stacks are only ever what hands a piece back.
 *
 * <p><b>Who heaps, and onto what</b> ({@link #room}): a placer the heap's gate passes, reading more
 * than one piece of room, places a further piece of the VERY item their own non-empty single-item
 * pile already keeps as its real stack, at or under the quality ceiling, while the heap is short of
 * its most. Anyone else meets the classic one-piece socket: a second player is already turned away
 * by a pile's one-owner rule, and a placer the gate refuses finds the socket full.
 *
 * <p><b>The block cap</b> ({@link #capUnits}): a heap counts as ONE placement against the
 * custody-level {@code MaxQuantity}, so a station of three single-item sockets holds three heaps.
 *
 * <p><b>The work</b> ({@link #batchWithHeap}): the Convert beat at a heaped socket runs at least one
 * conversion per piece, the batch machinery's own count with the heap's pieces as its floor, held to
 * what the pile feeds and the worker's bag has room for like any batch.
 */
final class StationCustodyHeap {

    private StationCustodyHeap() {
    }

    /**
     * What one placer may heap at one press: the most pieces a heap holds, the first included (1 or
     * less heaps nothing), and the highest quality value a further piece may carry (null = any).
     */
    record Allowance(int max, @Nullable Double qualityMax) {

        /** Nobody heaps: the classic one-piece socket. */
        static final Allowance NONE = new Allowance(0, null);

        /** True when this placer may heap at all. */
        boolean heaps() {
            return max > 1;
        }
    }

    /**
     * PURE: how many of the further stacks, in order, the tally still counts beside the first piece:
     * the longest prefix whose quantities sum to at most {@code roomBeside} (the tally of the heap's
     * item less the first piece's own quantity). A non-positive room counts none; a stack of no
     * positive quantity counts as one.
     */
    static int countedExtras(int roomBeside, @Nonnull int[] extraQuantities) {
        int left = roomBeside;
        int counted = 0;
        for (int quantity : extraQuantities) {
            int q = Math.max(1, quantity);
            if (q > left) {
                break;
            }
            left -= q;
            counted++;
        }
        return counted;
    }

    /**
     * PURE: how many pieces a further placement moves onto this socket's pile as a heap: 1, or 0
     * when the heap does not apply. It applies when {@code allowance} heaps, the socket is a
     * single-item one ({@code socketCapacity} 1), the pile keeps a real first piece
     * ({@code pileFirstItemId}) of the very item offered ({@code candidateItemId}, case-insensitive)
     * and nothing else ({@code pileItems}), the candidate's quality ({@code candidateQuality}, the
     * value {@code hytale:item_quality} reads) is known and at or under the ceiling when one is set,
     * and the pile ({@code pileTotal} pieces) is short of the allowance's most. Ownership is the
     * router's own rule ({@code StationCustody#canPlace}), asked before this.
     */
    static int room(@Nonnull Allowance allowance, int socketCapacity, @Nullable String pileFirstItemId,
            @Nullable Map<String, Integer> pileItems, int pileTotal, @Nullable String candidateItemId,
            @Nullable Double candidateQuality) {
        if (!allowance.heaps() || socketCapacity != 1 || pileFirstItemId == null || pileFirstItemId.isBlank()
                || candidateItemId == null || !ItemMatch.itemId(pileFirstItemId, candidateItemId)) {
            return 0;
        }
        if (!holdsOnly(pileItems, pileFirstItemId)) {
            return 0;
        }
        if (allowance.qualityMax() != null
                && (candidateQuality == null || candidateQuality > allowance.qualityMax())) {
            return 0;
        }
        return pileTotal < allowance.max() ? 1 : 0;
    }

    /** PURE: does {@code pileItems} count nothing but {@code itemId} (and at least one of it)? */
    static boolean holdsOnly(@Nullable Map<String, Integer> pileItems, @Nonnull String itemId) {
        if (pileItems == null || pileItems.isEmpty()) {
            return false;
        }
        boolean any = false;
        for (Map.Entry<String, Integer> e : pileItems.entrySet()) {
            if (e.getValue() == null || e.getValue() <= 0) {
                continue;
            }
            if (!ItemMatch.itemId(itemId, e.getKey())) {
                return false;
            }
            any = true;
        }
        return any;
    }

    /**
     * PURE: what a pile counts against the custody-level {@code MaxQuantity}: its tally with the
     * heap's further pieces ({@code countedExtrasQuantity}) taken off, so a heap counts as the one
     * placement its first piece made. Never negative.
     */
    static int capUnits(int tally, int countedExtrasQuantity) {
        return Math.max(0, tally - Math.max(0, countedExtrasQuantity));
    }

    /**
     * PURE: the conversions a Convert beat runs at a socket holding a heap of {@code heapPieces}
     * pieces (0 for a pile that is no heap): the resolved {@code batch}, never fewer than the
     * heap's pieces, so the whole heap converts in one go. The feed and room clamps still apply.
     */
    static int batchWithHeap(int batch, int heapPieces) {
        return Math.max(batch, heapPieces);
    }

    /** The quantities of {@code stacks}' readings, in order, for {@link #countedExtras}. */
    @Nonnull
    static int[] quantities(@Nonnull List<Integer> stackQuantities) {
        int[] out = new int[stackQuantities.size()];
        for (int i = 0; i < out.length; i++) {
            Integer q = stackQuantities.get(i);
            out[i] = q != null ? q : 1;
        }
        return out;
    }
}
