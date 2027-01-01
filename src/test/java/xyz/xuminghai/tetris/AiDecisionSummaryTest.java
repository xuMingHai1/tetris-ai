package xyz.xuminghai.tetris;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiDecisionSummaryTest {
    private static final String CALLBACK = "AI_DECISION outcome=callback elapsed_ms=1 fx_queue_ms=0 fallback_ms=0";

    @Test
    void distinguishesAppliedDecisionsPlaybackAndComputedRescues() {
        String report = AiDecisionSummary.summarize(List.of(
                "AI_TRACE_SESSION seconds=120 seed=-42", CALLBACK,
                "AI_DECISION outcome=gravity-fallback elapsed_ms=5 fx_queue_ms=-1 fallback_ms=2",
                "AI_DECISION outcome=cancelled elapsed_ms=5 fx_queue_ms=-1 fallback_ms=0",
                "AI_PLAYBACK_BLOCKED action=LEFT",
                "AI_PLAYBACK outcome=gravity-landed elapsed_ms=30 controls=3 executed=2 drop_rows=1",
                "AI_PLAYBACK outcome=manual elapsed_ms=30 controls=3 executed=2 drop_rows=1",
                "AI_PREVIEW_RESCUE rank1_evaluated=true preview_unrecoverable=true replaced=true "
                        + "replacement_rank=3 candidates_probed=2 detection_ms=2 search_ms=3"));
        assertTrue(report.contains("7-bag seed: -42"));
        assertTrue(report.contains("Gravity fallback among accepted decisions: 1/2"));
        assertTrue(report.contains("Finished playback: 1/2"));
        assertTrue(report.contains("Animated drop rows: 2"));
        assertTrue(report.contains("Evaluated: 1, unrecoverable: 1, replacements: 1"));
    }

    @Test
    void usesNearestRankAndDistinguishesMissingObservations() {
        String report = AiDecisionSummary.summarize(IntStream.rangeClosed(1, 20)
                .mapToObj(i -> CALLBACK.replace("elapsed_ms=1", "elapsed_ms=" + i)).toList());
        assertTrue(report.contains("p95=19.000 max=20.000"));
        assertTrue(report.contains("Playback terminal events: unavailable"));
        assertTrue(report.contains("7-bag seed: unavailable"));
    }

    @Test
    void rejectsMissingDecisionsBrokenEventsAndCombinedSessions() {
        assertThrows(IllegalArgumentException.class, () -> AiDecisionSummary.summarize(List.of("no events")));
        for (String bad : List.of("AI_DECISION", "AI_PLAYBACK", "AI_PREVIEW_RESCUE",
                "AI_TRACE_SESSION seconds=20", CALLBACK.replace("fx_queue_ms=0", "fx_queue_ms=-1"),
                "AI_PLAYBACK outcome=completed elapsed_ms=1 controls=2 executed=1 drop_rows=1")) {
            assertThrows(IllegalArgumentException.class, () -> AiDecisionSummary.summarize(
                    List.of("AI_TRACE_SESSION seconds=10", CALLBACK, bad)));
        }
    }
}
