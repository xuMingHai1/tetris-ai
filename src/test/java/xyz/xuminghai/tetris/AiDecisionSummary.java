package xyz.xuminghai.tetris;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Standalone JDK source launcher for desktop capture logs. No JavaFX toolkit required. */
final class AiDecisionSummary {
    private static final Pattern SESSION = Pattern.compile("AI_TRACE_SESSION seconds=(\\d+)(?: seed=(-?\\d+))?$");
    private static final String MS = "(\\d+(?:\\.\\d+)?)";
    private static final Pattern DECISION = Pattern.compile(
            "AI_DECISION outcome=(callback|gravity-ready|gravity-fallback|cancelled|failed|fallback-failed)"
                    + " elapsed_ms=" + MS + " fx_queue_ms=(-?\\d+(?:\\.\\d+)?) fallback_ms=" + MS + "$");
    private static final Pattern PLAYBACK = Pattern.compile(
            "AI_PLAYBACK outcome=(completed|gravity-landed|blocked|piece-changed|manual|paused|ai-off|superseded)"
                    + " elapsed_ms=" + MS + " controls=(\\d+) executed=(\\d+) drop_rows=(\\d+)$");
    private static final Pattern RESCUE = Pattern.compile(
            "AI_PREVIEW_RESCUE rank1_evaluated=(true|false) preview_unrecoverable=(true|false) replaced=(true|false)"
                    + " replacement_rank=(\\d+) candidates_probed=(\\d+) detection_ms=" + MS + " search_ms=" + MS + "$");

    private final Map<String, Integer> decisions = new TreeMap<>();
    private final Map<String, Integer> playback = new TreeMap<>();
    private final Map<String, List<Double>> timings = new TreeMap<>();
    private int seconds, rescues, evaluated, unrecoverable, replacements;
    private long rows;
    private String seed = "unavailable";

    public static void main(String[] args) throws IOException {
        try (var reader = Files.newBufferedReader(Path.of(args[0]))) {
            System.out.print(summarize(reader.lines()::iterator));
        }
    }

    static String summarize(Iterable<String> lines) {
        var summary = new AiDecisionSummary();
        int number = 0;
        for (String line : lines) {
            number++;
            try {
                summary.accept(line.strip());
            }
            catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("Invalid AI trace at line " + number, error);
            }
        }
        return summary.report();
    }

    private static double millis(String value) {
        double ms = Double.parseDouble(value);
        if (!Double.isFinite(ms)) throw new IllegalArgumentException();
        return ms;
    }

    private void record(String name, double value) {
        timings.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
    }

    private void accept(String line) {
        if (line.contains("AI_TRACE_SESSION")) {
            var m = SESSION.matcher(line);
            if (!m.find() || seconds != 0) throw new IllegalArgumentException();
            seconds = Integer.parseInt(m.group(1));
            if (seconds < 1 || seconds > 900) throw new IllegalArgumentException();
            if (m.group(2) != null) seed = Long.toString(Long.parseLong(m.group(2)));
        }
        else if (line.contains("AI_DECISION")) {
            var m = DECISION.matcher(line);
            if (!m.find()) throw new IllegalArgumentException();
            String outcome = m.group(1);
            double elapsed = millis(m.group(2)), queue = millis(m.group(3)), fallback = millis(m.group(4));
            boolean callback = outcome.equals("callback");
            if (callback ? queue < 0 : queue != -1 && !(outcome.equals("failed") && queue >= 0)) {
                throw new IllegalArgumentException();
            }
            decisions.merge(outcome, 1, Integer::sum);
            record(outcome + " elapsed", elapsed);
            if (callback) record("Callback FX queue", queue);
            if (outcome.equals("gravity-fallback")) record("Gravity fallback computation", fallback);
        }
        else if (line.contains("AI_PLAYBACK") && !line.contains("AI_PLAYBACK_BLOCKED ")) {
            var m = PLAYBACK.matcher(line);
            if (!m.find()) throw new IllegalArgumentException();
            String outcome = m.group(1);
            double elapsed = millis(m.group(2));
            int controls = Integer.parseInt(m.group(3)), executed = Integer.parseInt(m.group(4));
            if (controls < 1 || executed > controls || (outcome.equals("completed") && executed != controls)) {
                throw new IllegalArgumentException();
            }
            playback.merge(outcome, 1, Integer::sum);
            rows += Integer.parseInt(m.group(5));
            if (outcome.equals("completed") || outcome.equals("gravity-landed")) {
                record("Finished playback duration", elapsed);
            }
        }
        else if (line.contains("AI_PREVIEW_RESCUE")) {
            var m = RESCUE.matcher(line);
            if (!m.find()) throw new IllegalArgumentException();
            boolean checked = Boolean.parseBoolean(m.group(1)), lost = Boolean.parseBoolean(m.group(2));
            boolean replaced = Boolean.parseBoolean(m.group(3));
            int rank = Integer.parseInt(m.group(4)), probes = Integer.parseInt(m.group(5));
            double detection = millis(m.group(6)), search = millis(m.group(7));
            if ((!checked && (lost || detection != 0)) || (!lost && (replaced || probes != 0 || search != 0))
                    || (replaced ? rank < 2 || probes != rank - 1 : rank != 0)) {
                throw new IllegalArgumentException();
            }
            rescues++;
            if (checked) {
                evaluated++;
                record("Preview detection", detection);
            }
            if (lost) {
                unrecoverable++;
                record("Preview replacement search", search);
            }
            if (replaced) replacements++;
        }
    }

    private static String ratio(int count, int total) {
        return total == 0 ? "n/a" : String.format(Locale.ROOT, "%d/%d (%.2f%%)", count, total, 100.0 * count / total);
    }

    private String report() {
        if (decisions.isEmpty()) throw new IllegalArgumentException("No AI_DECISION records");
        var out = new StringBuilder();
        if (seconds > 0) out.append("Capture seconds: ").append(seconds).append('\n');
        out.append("7-bag seed: ").append(seed).append('\n');
        int fallback = decisions.getOrDefault("gravity-fallback", 0);
        int accepted = fallback + decisions.getOrDefault("callback", 0) + decisions.getOrDefault("gravity-ready", 0);
        out.append("Requests: ").append(decisions.values().stream().mapToInt(Integer::intValue).sum())
                .append(' ').append(decisions).append('\n');
        out.append("Gravity fallback among accepted decisions: ").append(ratio(fallback, accepted)).append('\n');
        out.append("Playback terminal events: ").append(playback.isEmpty() ? "unavailable" : playback).append('\n');
        if (!playback.isEmpty()) {
            int finished = playback.getOrDefault("completed", 0) + playback.getOrDefault("gravity-landed", 0);
            out.append("Finished playback: ").append(ratio(finished, playback.values().stream()
                    .mapToInt(Integer::intValue).sum())).append("\nAnimated drop rows: ").append(rows).append('\n');
        }
        out.append("Computed preview rescue plans (may include discarded decisions): ")
                .append(rescues == 0 ? "unavailable" : rescues).append('\n');
        if (rescues > 0) {
            out.append("Evaluated: ").append(evaluated).append(", unrecoverable: ").append(unrecoverable)
                    .append(", replacements: ").append(replacements).append('\n');
        }
        timings.forEach((name, values) -> {
            values.sort(null);
            out.append(String.format(Locale.ROOT, "%s: mean=%.3f p95=%.3f max=%.3f ms%n", name,
                    values.stream().mapToDouble(Double::doubleValue).average().orElseThrow(),
                    values.get((int) Math.ceil(values.size() * 0.95) - 1), values.getLast()));
        });
        return out.toString();
    }
}
