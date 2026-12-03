package org.openphc.cce.common.deviation;

import tools.jackson.databind.ObjectMapper;
import org.openphc.cce.common.entity.Deviation;
import org.openphc.cce.common.entity.StepInstance;
import org.openphc.cce.common.enums.DeviationType;
import org.openphc.cce.common.repository.DeviationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class DeviationRecorder {

    private static final Logger log = LoggerFactory.getLogger(DeviationRecorder.class);

    private final DeviationRepository deviationRepository;
    private final ObjectMapper objectMapper;

    public DeviationRecorder(DeviationRepository deviationRepository,
                            ObjectMapper objectMapper) {
        this.deviationRepository = deviationRepository;
        this.objectMapper = objectMapper;
    }

    /** One deviation to record: this step, this type, no metadata. */
    public record PendingDeviation(StepInstance step, DeviationType deviationType) {}

    /**
     * Record a deviation for a step, with no metadata.
     *
     * <p>Which types reach here depends on the caller: the Matcher Service records only
     * {@link DeviationType#ORDER_VIOLATION}, detected from the event itself, while the time-driven
     * {@code OVERDUE} and {@code MISSED} deviations come from the Step SLA Service, which owns the
     * thresholds that produce them.
     */
    public Deviation recordDeviation(StepInstance step, DeviationType deviationType) {
        return recordDeviation(step, deviationType, null);
    }

    /**
     * Record a deviation and persist it, with caller-supplied metadata.
     *
     * <h2>No existence check</h2>
     * A step has at most one deviation per type, and every caller already guarantees it before calling:
     * an {@code OVERDUE} or {@code MISSED} is raised only when its {@code sla_status} write succeeds,
     * which {@link org.openphc.cce.common.enums.SlaStatus#canReplace} allows once, and an
     * {@code ORDER_VIOLATION} when a step completes, which it does once, or later when a predecessor's
     * event shows it was done after the step, and then only after the caller found no
     * {@code ORDER_VIOLATION} on the step. So nothing here looks for an existing row first. The {@code deviation_step_type_key} unique constraint is the guarantee: a
     * duplicate means one of those rules broke, and it fails the transaction rather than being quietly
     * skipped. A pre-check would not have stopped two concurrent inserts anyway — both would find
     * nothing.
     *
     * <p>Intelligence evaluation is deliberately not performed here; the caller fires it for the
     * deviation returned.
     *
     * @param metadata deviation-type-specific detail, or null. An empty map is stored as null rather
     *                 than as an empty JSON object, so a metadata-less deviation reads the same however
     *                 it was recorded.
     * @return the newly inserted deviation
     */
    public Deviation recordDeviation(StepInstance step, DeviationType deviationType,
                                     Map<String, Object> metadata) {
        if (metadata != null && metadata.isEmpty()) {
            metadata = null;
        }

        Deviation deviation = Deviation.builder()
                .stepInstance(step)
                .deviationType(deviationType)
                .detectedAt(OffsetDateTime.now(ZoneOffset.UTC))
                .metadata(metadata != null ? objectMapper.valueToTree(metadata) : null)
                .build();

        deviation = deviationRepository.save(deviation);

        log.info("Recorded {} deviation: deviationId={}, stepId={}, actionId={}",
                deviationType, deviation.getId(), step.getId(), step.getActionId());

        return deviation;
    }

    /**
     * Record a batch of deviations, with no metadata — {@link #recordDeviation(StepInstance, DeviationType)}
     * for many steps at once, and with the same reliance on the unique constraint.
     *
     * <p>One {@code saveAll}, so Hibernate sends the inserts as one JDBC batch at commit rather than
     * one statement each.
     *
     * @return the newly inserted deviations, in the order given
     */
    public List<Deviation> recordDeviations(List<PendingDeviation> pendingDeviations) {
        if (pendingDeviations.isEmpty()) {
            return List.of();
        }

        OffsetDateTime detectedAt = OffsetDateTime.now(ZoneOffset.UTC);
        List<Deviation> toInsert = pendingDeviations.stream()
                .map(pending -> Deviation.builder()
                        .stepInstance(pending.step())
                        .deviationType(pending.deviationType())
                        .detectedAt(detectedAt)
                        .build())
                .toList();

        List<Deviation> inserted = deviationRepository.saveAll(toInsert);
        for (Deviation deviation : inserted) {
            log.info("Recorded {} deviation: deviationId={}, stepId={}, actionId={}",
                    deviation.getDeviationType(), deviation.getId(), deviation.getStepInstance().getId(),
                    deviation.getStepInstance().getActionId());
        }
        return inserted;
    }

    // ── Withdrawing a deviation ──

    /**
     * The deviations of the given types recorded against a step — at most one per type.
     */
    public List<Deviation> findDeviations(StepInstance step, Collection<DeviationType> deviationTypes) {
        if (deviationTypes.isEmpty()) {
            return List.of();
        }
        return deviationRepository.findByStepInstance_IdAndDeviationTypeIn(step.getId(), deviationTypes);
    }

    /** The deviations of one type recorded against any of the given steps. */
    public List<Deviation> findDeviations(Collection<StepInstance> steps, DeviationType deviationType) {
        if (steps.isEmpty()) {
            return List.of();
        }
        return deviationRepository.findByStepInstance_IdInAndDeviationType(
                steps.stream().map(StepInstance::getId).toList(), deviationType);
    }

    /**
     * Withdraw a step's deviations of the given types: the verdict they stood for was reached before
     * the evidence that overturns it had arrived.
     *
     * @return the deviations withdrawn
     * @see #withdrawDeviation
     */
    public List<Deviation> withdrawDeviations(StepInstance step, Collection<DeviationType> deviationTypes,
                                              String reason) {
        List<Deviation> withdrawn = findDeviations(step, deviationTypes);
        for (Deviation deviation : withdrawn) {
            withdrawDeviation(deviation, reason);
        }
        return withdrawn;
    }

    /**
     * Withdraw a deviation that a later-arriving event has shown never happened — work judged late or
     * out of order only because its event was delivered late.
     *
     * <h2>A delete, not a status</h2>
     * The row is deleted. A deviation is a statement that something went wrong; one that did not go
     * wrong is not a deviation in some other state. Most readers already treat "no row" as "no
     * deviation": Insights, the ClickHouse rollups that read {@code deviations FINAL}, and the unique
     * {@code (step_instance_id, deviation_type)} key. The delete reaches ClickHouse through CDC:
     * {@code deviation} is {@code REPLICA IDENTITY FULL}, so Debezium's delete event carries the whole
     * old row, which the {@code deviations} ReplacingMergeTree takes as {@code _is_deleted = 1} in the
     * same partition as the original, and every {@code FINAL} read drops it. One reader does not yet:
     * the daily trend view {@code mv_deviation_trends_mv} in cce-data-pipeline counts every row that
     * lands, so it counts the delete row too, and a withdrawn deviation still adds to that day's
     * count. The record of the withdrawal is the step's history row for the revised verdict and this
     * log line.
     *
     * <h2>Intelligence already raised is not recalled</h2>
     * An intelligence action the deviation raised has been published and possibly delivered. There is
     * no recall: its {@code intelligence_event_log} row stays, with a {@code deviation_id} that no
     * longer resolves, which is what tells a reader the alert was raised for a deviation since
     * withdrawn. Nothing raises a new one for the withdrawal.
     */
    public void withdrawDeviation(Deviation deviation, String reason) {
        deviationRepository.delete(deviation);
        StepInstance step = deviation.getStepInstance();
        log.info("Withdrew {} deviation: deviationId={}, stepId={}, actionId={}, intelligenceEventId={} — {}",
                deviation.getDeviationType(), deviation.getId(),
                step != null ? step.getId() : null, step != null ? step.getActionId() : null,
                deviation.getIntelligenceEventId(), reason);
        if (deviation.getIntelligenceEventId() != null) {
            log.warn("Deviation {} was withdrawn after it raised intelligence event {} — that action stands "
                    + "and is not recalled", deviation.getId(), deviation.getIntelligenceEventId());
        }
    }

    /**
     * Replace a deviation's metadata — for an {@code ORDER_VIOLATION} some, but not all, of whose
     * outstanding prerequisites a later-arriving event has shown were done in time. An empty map is
     * stored as null, as {@link #recordDeviation(StepInstance, DeviationType, Map)} stores it.
     */
    public Deviation reviseMetadata(Deviation deviation, Map<String, Object> metadata) {
        deviation.setMetadata(metadata == null || metadata.isEmpty() ? null : objectMapper.valueToTree(metadata));
        Deviation saved = deviationRepository.save(deviation);
        log.info("Revised {} deviation metadata: deviationId={}", deviation.getDeviationType(), deviation.getId());
        return saved;
    }
}
