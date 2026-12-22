package com.ziggfreed.rpgstations.progression;

import javax.annotation.Nonnull;

import com.ziggfreed.common.objectives.producer.WorkStationPayload;
import com.ziggfreed.rpgstations.api.event.StationCycleCompletedEvent;

/**
 * What rides with a {@code WORK_STATION} moment beyond the station id the moment targets: the api
 * cycle event itself, exactly as {@link StationProgressProducers} saw it, so a listener keying
 * per action, per cycle index or per contribution channel reads those off the event instead of
 * re-deriving them. It is the library's {@link WorkStationPayload}, so a CommonLib bonus row of the
 * {@code WorkStation} moment answers a finished cycle too. Read on the world thread, inside the dispatch that produced it.
 *
 * @param event the completed real cycle this moment counts
 */
public record StationWorkPayload(@Nonnull StationCycleCompletedEvent event) implements WorkStationPayload {
}
