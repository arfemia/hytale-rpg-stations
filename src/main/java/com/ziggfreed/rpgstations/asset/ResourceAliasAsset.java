package com.ziggfreed.rpgstations.asset;

import java.util.Locale;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.assetstore.codec.AssetBuilderCodec;
import com.hypixel.hytale.assetstore.map.DefaultAssetMap;
import com.hypixel.hytale.assetstore.map.JsonAssetWithMap;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;

/**
 * One file of the server-wide RESOURCE ALIASES: items that count as one more native resource family
 * at every custody station (one that holds its material in a pile or socket), so a station that takes "any log of this family" (a derived recipe's
 * {@code ResourceTypeId} input) also takes, and works as that family, an item whose own asset names
 * no such family. Loaded from {@code Server/RpgStations/ResourceAliases/<Name>.json} (Pattern A, id =
 * lowercased filename).
 *
 * <pre>{@code
 * { "Match": [ "Wood_Azure_Trunk", "Wood_Ice_Trunk" ], "CountsAs": [ "Wood_Lightwood_Trunk" ] }
 * }</pre>
 *
 * <p>This is how a third party's (or a vanilla) item joins a station's derived recipe with no copy of
 * the item: the item asset is never touched, and what it is worked INTO is whatever the family's own
 * native recipes make. Every loaded file counts and the files ADD UP; a later layer's file of the same
 * name replaces the earlier one, which is how an alias is taken back.
 */
public final class ResourceAliasAsset implements JsonAssetWithMap<String, DefaultAssetMap<String, ResourceAliasAsset>> {

    private String id;
    private AssetExtraInfo.Data data;

    @Nullable private String[] match;
    @Nullable private String[] countsAs;

    public static final AssetBuilderCodec<String, ResourceAliasAsset> CODEC = AssetBuilderCodec.builder(
                    ResourceAliasAsset.class,
                    ResourceAliasAsset::new,
                    Codec.STRING,
                    (a, id) -> a.id = id == null ? null : id.toLowerCase(Locale.ROOT),
                    a -> a.id,
                    (a, extra) -> a.data = extra,
                    a -> a.data)
            .append(new KeyedCodec<>("Name", Codec.STRING, false),
                    (a, name) -> { /* no-op - id already comes from the filename */ },
                    a -> a.id)
            .documentation("Ignored - the alias id comes from the asset filename, not this key. Kept as a schema field for editor display only.").add()
            .appendInherited(new KeyedCodec<>("Match", new ArrayCodec<>(Codec.STRING, String[]::new), false),
                    (a, v) -> a.match = v, a -> a.match, (a, p) -> a.match = p.match)
            .documentation("The items this file adds a family to: each entry is an exact item id, a name pattern with * (matched along the item's own id), or a set key (ItemTag:Type=Ore, BlockFamily:Hard_Wood). An empty list matches nothing.").add()
            .appendInherited(new KeyedCodec<>("CountsAs", new ArrayCodec<>(Codec.STRING, String[]::new), false),
                    (a, v) -> a.countsAs = v, a -> a.countsAs, (a, p) -> a.countsAs = p.countsAs)
            .documentation("The native resource family ids (as an item's own ResourceTypes name them, such as Wood_Lightwood_Trunk) each matched item counts as at every station, beside the ones its asset names. Every station that holds its material in custody (the Sawmill's pile, a table's socket) takes the item wherever it takes that family and works it as that family.").add()
            .build();

    public ResourceAliasAsset() {
    }

    /** Java-side construction path; sets the same fields the codec fills. */
    @Nonnull
    public static ResourceAliasAsset of(@Nonnull String id, @Nullable String[] match, @Nullable String[] countsAs) {
        ResourceAliasAsset a = new ResourceAliasAsset();
        a.id = id.toLowerCase(Locale.ROOT);
        a.match = match;
        a.countsAs = countsAs;
        return a;
    }

    @Override
    public String getId() {
        return id;
    }

    /** The match keys, in authored order; null or empty matches nothing. */
    @Nullable
    public String[] getMatch() {
        return match;
    }

    /** The resource family ids a matched item also counts as; null or empty adds nothing. */
    @Nullable
    public String[] getCountsAs() {
        return countsAs;
    }
}
