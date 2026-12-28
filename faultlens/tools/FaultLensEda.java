import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Day 2, Step 5. Read-only exploration of the synthetic training split.
 * From the faultlens Maven module, run: java tools/FaultLensEda.java
 * No dependencies or Spring Boot startup required. Input is the starter's
 * unquoted, comma-separated format. This tool never opens the test split.
 */
public final class FaultLensEda {
    private static final Path TRAIN = Path.of("src/main/resources/data/train.csv");
    private static final String[] FEATURES = {
        "apiP95Ms", "sqlP95Ms", "paymentP95Ms", "dbWaitP95Ms", "poolUsedPct", "errorPct"
    };
    private static final String HEADER = "caseId," + String.join(",", FEATURES) + ",label";
    private static final List<String> LABELS =
        List.of("HEALTHY", "SLOW_SQL", "PAYMENT_DELAY", "POOL_SATURATION");

    private record Row(String id, double[] values, String label) {}

    public static void main(String[] args) throws IOException {
        Locale.setDefault(Locale.ROOT);
        if (!Files.isRegularFile(TRAIN)) {
            throw new IOException("Run from the faultlens Maven module. Missing " + TRAIN.toAbsolutePath());
        }
        List<Row> rows = readTrainingData();
        int n = rows.size();
        int d = FEATURES.length;
        // One unsorted column per feature. Preserve row alignment for correlation.
        double[][] columns = new double[d][n];
        for (int j = 0; j < d; j++) {
            for (int i = 0; i < n; i++) columns[j][i] = rows.get(i).values()[j];
        }

        System.out.println("\nDistribution (population SD, linear quartiles)");
        System.out.printf("%-14s%10s%10s%10s%10s%10s%10s%10s%8s%n",
                "Feature", "Min", "Q1", "Median", "Q3", "Max", "Mean", "SD", "Flags");
        Set<String> flagged = new HashSet<>();
        for (int j = 0; j < d; j++) {
            double[] sorted = columns[j].clone();
            Arrays.sort(sorted);
            double mean = Arrays.stream(sorted).average().orElseThrow();
            double variance = 0;
            for (double v : sorted) variance += (v - mean) * (v - mean);
            double sd = Math.sqrt(variance / n);
            double q1 = quantile(sorted, 0.25);
            double q3 = quantile(sorted, 0.75);
            double margin = 1.5 * (q3 - q1);
            int flags = 0;
            for (int i = 0; i < n; i++) {
                double v = columns[j][i];
                if (v < q1 - margin || v > q3 + margin) {
                    flags++;
                    flagged.add(rows.get(i).id());
                }
            }
            System.out.printf("%-14s%10.4f%10.4f%10.4f%10.4f%10.4f%10.4f%10.4f%8d%n",
                    FEATURES[j], sorted[0], q1, quantile(sorted, 0.5), q3,
                    sorted[n - 1], mean, sd, flags);
        }
        System.out.printf("Rows with at least one IQR flag: %d/%d (%.2f%%). No rows removed.%n",
                flagged.size(), n, 100.0 * flagged.size() / n);

        System.out.println("\nMedians by label (ms for durations, % for pool and errors)");
        System.out.printf("%-17s%6s%7s", "Label", "Rows", "Flags");
        for (String feature : FEATURES) System.out.printf("%14s", feature);
        System.out.println();
        for (String label : LABELS) {
            List<Row> group = rows.stream().filter(r -> label.equals(r.label())).toList();
            long flaggedRows = group.stream().filter(r -> flagged.contains(r.id())).count();
            System.out.printf("%-17s%6d%7d", label, group.size(), flaggedRows);
            for (int j = 0; j < d; j++) {
                int index = j;
                double[] values = group.stream().mapToDouble(r -> r.values()[index]).sorted().toArray();
                if (values.length == 0) System.out.printf("%14s", "N/A");
                else System.out.printf("%14.2f", quantile(values, 0.5));
            }
            System.out.println();
        }

        System.out.println("\nPearson correlations (N/A if a feature is constant)");
        System.out.printf("%-14s", "Feature");
        for (String f : FEATURES) System.out.printf("%14s", f);
        System.out.println();
        for (int j = 0; j < d; j++) {
            System.out.printf("%-14s", FEATURES[j]);
            for (double[] y : columns) {
                double r = pearson(columns[j], y);
                if (Double.isNaN(r)) System.out.printf("%14s", "N/A");
                else System.out.printf("%14.4f", r);
            }
            System.out.println();
        }
        System.out.println("\nEDA complete. Training data only.");
    }

    private static List<Row> readTrainingData() throws IOException {
        List<String> lines = Files.readAllLines(TRAIN);
        if (lines.isEmpty() || !lines.getFirst().equals(HEADER)) {
            throw new IllegalArgumentException("Expected header: " + HEADER);
        }
        List<Row> rows = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<List<Double>> vectors = new HashSet<>();
        for (int i = 1; i < lines.size(); i++) {
            // Keep trailing empty fields so a missing final label is detected.
            String[] parts = lines.get(i).split(",", -1);
            String where = "Line " + (i + 1) + ": ";
            if (parts.length != FEATURES.length + 2) {
                throw new IllegalArgumentException(where + "expected eight columns");
            }
            for (int k = 0; k < parts.length; k++) {
                parts[k] = parts[k].strip();
                if (parts[k].isEmpty()) throw new IllegalArgumentException(where + "missing field " + (k + 1));
            }
            if (!ids.add(parts[0])) throw new IllegalArgumentException(where + "duplicate case ID");
            if (!LABELS.contains(parts[7])) throw new IllegalArgumentException(where + "invalid label");
            double[] x = new double[FEATURES.length];
            for (int j = 0; j < x.length; j++) {
                try {
                    x[j] = Double.parseDouble(parts[j + 1]);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(where + "non-numeric " + FEATURES[j], e);
                }
                if (!Double.isFinite(x[j]) || x[j] < 0 || (j >= 4 && x[j] > 100)) {
                    throw new IllegalArgumentException(where + "invalid value for " + FEATURES[j]);
                }
                if (x[j] == 0) x[j] = 0.0; // Treat negative zero and zero as identical.
            }
            vectors.add(Arrays.stream(x).boxed().toList());
            rows.add(new Row(parts[0], x, parts[7]));
        }
        if (rows.isEmpty()) throw new IllegalArgumentException("No training rows");
        System.out.printf("Training rows: %d | Features: %d | Missing fields: 0 | Duplicate IDs: 0%n",
                rows.size(), FEATURES.length);
        System.out.printf("Repeated numeric vectors beyond first occurrence: %d%n", rows.size() - vectors.size());
        return rows;
    }

    // Use the fractional zero-based rank to interpolate between adjacent observations.
    private static double quantile(double[] sorted, double p) {
        double rank = p * (sorted.length - 1);
        int left = (int) Math.floor(rank);
        int right = (int) Math.ceil(rank);
        return sorted[left] + (rank - left) * (sorted[right] - sorted[left]);
    }

    private static double pearson(double[] x, double[] y) {
        double mx = Arrays.stream(x).average().orElseThrow();
        double my = Arrays.stream(y).average().orElseThrow();
        double xy = 0, xx = 0, yy = 0;
        for (int i = 0; i < x.length; i++) {
            double dx = x[i] - mx;
            double dy = y[i] - my;
            xy += dx * dy;
            xx += dx * dx;
            yy += dy * dy;
        }
        return xx == 0 || yy == 0 ? Double.NaN : xy / Math.sqrt(xx * yy);
    }
}
