package org.openphc.cce.common.repository;

import org.openphc.cce.common.entity.Deviation;
import org.openphc.cce.common.enums.DeviationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface DeviationRepository extends JpaRepository<Deviation, UUID> {

    /**
     * A step's deviations of the given types — at most one per type, by {@code deviation_step_type_key},
     * whose leading column serves this lookup.
     */
    List<Deviation> findByStepInstance_IdAndDeviationTypeIn(UUID stepInstanceId,
                                                             Collection<DeviationType> deviationTypes);

    /** The deviations of one type recorded against any of the given steps. */
    List<Deviation> findByStepInstance_IdInAndDeviationType(Collection<UUID> stepInstanceIds,
                                                            DeviationType deviationType);

    /**
     * Stamp a deviation with the intelligence event it raised, if it is still recorded and not yet
     * stamped.
     *
     * <p>A conditional {@code UPDATE}, not a save. The Step SLA Service can withdraw (delete) a
     * deviation while its trigger is being published. A save would then update 0 rows and fail the
     * whole transaction, losing the event log of a trigger already sent. Here a withdrawn deviation is
     * simply not stamped.
     *
     * @return 1 if stamped; 0 if the deviation is gone or already carries an event
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Deviation d SET d.intelligenceEventId = :eventId
            WHERE d.id = :deviationId AND d.intelligenceEventId IS NULL
            """)
    int stampIntelligenceEvent(@Param("deviationId") UUID deviationId, @Param("eventId") UUID eventId);
}
