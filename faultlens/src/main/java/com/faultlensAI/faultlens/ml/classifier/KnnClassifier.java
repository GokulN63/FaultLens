package com.faultlensAI.faultlens.ml.classifier;

import com.faultlensAI.faultlens.ml.dataset.DatasetLoader.LabeledSample;
import com.faultlensAI.faultlens.ml.dataset.DatasetValidator;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import com.faultlensAI.faultlens.ml.preprocessing.FeatureNormalizer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;

import static com.faultlensAI.faultlens.ml.model.PredictionResult.K;

public final class KnnClassifier {

    private final FeatureNormalizer normalizer;
    private final List<TrainingPoint> points;

    // Each array is created by transform() and stays private to this classifier.
    private record TrainingPoint(
            String caseId,
            IncidentType label,
            double[] vector
    ) {}

    public KnnClassifier(
            List<LabeledSample> training,
            DatasetValidator validator
    ) {

        validator.validateTrainingData(training);

        normalizer = FeatureNormalizer.fit(training);

        List<TrainingPoint> prepared =
                new ArrayList<>(training.size());

        for (LabeledSample row : training) {

            prepared.add(
                    new TrainingPoint(
                            row.caseId(),
                            row.label(),
                            normalizer.transform(row.metrics())
                    )
            );
        }

        points = List.copyOf(prepared);
    }

    public PredictionResult predict(MetricSample input) {

        double[] query = normalizer.transform(input);

        List<Neighbor> candidates =
                new ArrayList<>(points.size());

        for (TrainingPoint point : points) {

            double distance = EuclideanDistance.calculate(
                    query,
                    point.vector()
            );

            candidates.add(
                    new Neighbor(
                            point.caseId(),
                            point.label(),
                            distance
                    )
            );
        }

        candidates.sort(
                Comparator.comparingDouble(Neighbor::distance)
                        .thenComparing(Neighbor::caseId)
        );

        return vote(candidates.subList(0, K));
    }

    private static PredictionResult vote(
            List<Neighbor> nearest
    ) {

        EnumMap<IncidentType, Integer> votes =
                new EnumMap<>(IncidentType.class);

        for (IncidentType type : IncidentType.values()) {

            if (type != IncidentType.REVIEW) {
                votes.put(type, 0);
            }
        }

        int highest = 0;

        IncidentType prediction = IncidentType.REVIEW;

        for (Neighbor neighbor : nearest) {

            int count = votes.merge(
                    neighbor.label(),
                    1,
                    Integer::sum
            );

            highest = Math.max(highest, count);

            if (count > K / 2) {
                prediction = neighbor.label();
            }
        }

        double agreement = highest * 100.0 / K;

        return new PredictionResult(
                prediction,
                highest,
                K,
                agreement,
                nearest,
                votes
        );
    }
}