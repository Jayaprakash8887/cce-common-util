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

    /** The deviations of one type recorded against any of the given steps. */
    List<Deviation> findByStepInstance_IdInAndDeviationType(Collection<UUID> stepInstanceIds,
                                                            DeviationType deviationType);
}
