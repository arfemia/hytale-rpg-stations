package com.ziggfreed.rpgstations.station;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.ziggfreed.common.match.MatchKey;
import com.ziggfreed.rpgstations.asset.ResourceAliasAsset;

/**
 * The RUNTIME AUTHORITY for the server-wide resource aliases: every folded {@link ResourceAliasAsset},
 * keyed by lowercased asset id, the fold shape {@link ProtectListCatalog} keeps. Every file counts, so
 * a pack's aliases add to the jar's; the one replacement is by id, which the asset store performs when
 * a later layer ships the same file name.
 *
 * <p>{@link #extraTypesOf} is the one question the stations ask: which native resource families does
 * this item count as BEYOND the ones its own asset names. It is read by {@code StationService
 * #liveResourceTypeIdsOf}, the single funnel every custody acceptance (the bag route's own game resource check does not read aliases), selection and drain reads an item's
 * families through, so an aliased item is taken, matched and consumed exactly as a native member of
 * the family, with nothing copied and nothing consumed twice.
 */
public final class ResourceAliasCatalog {

    private static final ResourceAliasCatalog INSTANCE = new ResourceAliasCatalog();

    private final ConcurrentHashMap<String, ResourceAliasAsset> aliases = new ConcurrentHashMap<>();

    private ResourceAliasCatalog() {
    }

    @Nonnull
    public static ResourceAliasCatalog getInstance() {
        return INSTANCE;
    }

    /** Folds {@code layer} (keyed lowercase by the caller); a same-id entry replaces the one already held. */
    public void fold(@Nonnull Map<String, ResourceAliasAsset> layer, boolean replace) {
        if (replace) {
            aliases.clear();
        }
        aliases.putAll(layer);
    }

    @Nonnull
    public Map<String, ResourceAliasAsset> all() {
        return Collections.unmodifiableMap(aliases);
    }

    public int size() {
        return aliases.size();
    }

    /**
     * The resource family ids {@code itemId} counts as through the folded files, in file-id then authored
     * order, empty when none matches. Never null.
     */
    @Nonnull
    public List<String> extraTypesOf(@Nullable String itemId) {
        if (itemId == null || itemId.isBlank() || aliases.isEmpty()) {
            return List.of();
        }
        String lower = itemId.toLowerCase(Locale.ROOT);
        List<String> out = null;
        for (ResourceAliasAsset alias : sortedAliases()) {
            if (!matches(alias, itemId, lower)) {
                continue;
            }
            String[] counts = alias.getCountsAs();
            if (counts == null) {
                continue;
            }
            for (String type : counts) {
                if (type != null && !type.isBlank()) {
                    if (out == null) {
                        out = new ArrayList<>();
                    }
                    out.add(type.trim());
                }
            }
        }
        return out == null ? List.of() : out;
    }

    private List<ResourceAliasAsset> sortedAliases() {
        List<ResourceAliasAsset> list = new ArrayList<>(aliases.values());
        list.sort((a, b) -> String.valueOf(a.getId()).compareTo(String.valueOf(b.getId())));
        return list;
    }

    private static boolean matches(@Nonnull ResourceAliasAsset alias, @Nonnull String itemId, @Nonnull String lower) {
        String[] keys = alias.getMatch();
        if (keys == null) {
            return false;
        }
        for (String key : keys) {
            if (key != null && !key.isBlank() && MatchKey.parse(key).matches(itemId, lower)) {
                return true;
            }
        }
        return false;
    }
}
