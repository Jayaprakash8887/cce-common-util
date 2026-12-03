package org.openphc.cce.common.repository;

import org.openphc.cce.common.entity.Deviation;
import org.openphc.cce.common.enums.DeviationType;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
