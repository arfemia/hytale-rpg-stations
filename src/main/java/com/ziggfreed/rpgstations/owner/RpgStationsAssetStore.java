package com.ziggfreed.rpgstations.owner;

import com.ziggfreed.common.asset.AbstractKeyedAssetConfig;

/**
 * The {@code pack < owner} fold of one of this mod's asset kinds (the engine settings, the station extensions), keyed
 * by lowercase id: the shipped and pack {@code Server/RpgStations/**} files as the pack layer, the server owner's file
 * ({@link RpgStationsOwnerFile}) as the owner layer, each owner entry decoded leaf by leaf against the pack's own entry.
 * It is what the owner form edits; the runtime keeps reading the kind's own catalog, which is refolded from this fold
 * after every read.
 *
 * @param <A> the asset kind
 */
public final class RpgStationsAssetStore<A> extends AbstractKeyedAssetConfig<A> {

    public RpgStationsAssetStore() {
        super();
    }
}
