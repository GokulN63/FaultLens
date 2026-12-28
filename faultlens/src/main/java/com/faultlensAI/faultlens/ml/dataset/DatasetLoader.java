package com.faultlensAI.faultlens.ml.dataset;

import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class DatasetLoader {

    private static final String HEADER =
            "caseId,apiP95Ms,sqlP95Ms,paymentP95Ms,dbWaitP95Ms,poolUsedPct,errorPct,label";

    public record LabeledSample(
            String caseId,
            MetricSample metrics,
            IncidentType label
    ) {}

    public List<LabeledSample> loadTrainingData()
            throws IOException {

        return load("/data/train.csv");
    }

    public List<LabeledSample> load(String resourcePath)
            throws IOException {

        InputStream stream = DatasetLoader.class
                .getResourceAsStream(resourcePath);

        if (stream == null) {
            throw new FileNotFoundException(
                    "Missing dataset: " + resourcePath
            );
        }

        try (var reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {

            if (!HEADER.equals(reader.readLine())) {
                throw new IOException(
                        resourcePath + " line 1: unexpected CSV header"
                );
            }

            List<LabeledSample> rows = new ArrayList<>();

            int lineNumber = 1;
            String line;

            while ((line = reader.readLine()) != null) {
                lineNumber++;

                try {
                    rows.add(parseRow(line));
                } catch (IllegalArgumentException e) {
                    throw new IOException(
                            resourcePath + " line " + lineNumber
                                    + ": " + e.getMessage(), e
                    );
                }
            }

            if (rows.isEmpty()) {
                throw new IOException(
                        "No samples in " + resourcePath
                );
            }

            return List.copyOf(rows);
        }
    }

    private LabeledSample parseRow(String line) {

        String[] fields = line.split(",", -1);

        if (fields.length != 8) {
            throw new IllegalArgumentException(
                    "Expected 8 columns, found " + fields.length
            );
        }

        for (int i = 0; i < fields.length; i++) {

            fields[i] = fields[i].strip();

            if (fields[i].isEmpty()) {
                throw new IllegalArgumentException(
                        "Missing value in column " + (i + 1)
                );
            }
        }

        MetricSample metrics = new MetricSample(
                Double.parseDouble(fields[1]),
                Double.parseDouble(fields[2]),
                Double.parseDouble(fields[3]),
                Double.parseDouble(fields[4]),
                Double.parseDouble(fields[5]),
                Double.parseDouble(fields[6])
        );

        IncidentType label =
                IncidentType.fromTrainingLabel(fields[7]);

        return new LabeledSample(fields[0], metrics, label);
    }
}