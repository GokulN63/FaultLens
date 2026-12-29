package com.faultlensAI.faultlens.ml.service;

import com.faultlensAI.faultlens.ml.classifier.KnnClassifier;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import org.springframework.stereotype.Service;

@Service
public class PredictionService {

    private final KnnClassifier classifier;

    public PredictionService(KnnClassifier classifier) {
        this.classifier = classifier;
    }

    public PredictionResult predict(MetricSample sample) {

        if (sample == null) {
            throw new IllegalArgumentException(
                    "Metric sample is required"
            );
        }

        return classifier.predict(sample);
    }
}