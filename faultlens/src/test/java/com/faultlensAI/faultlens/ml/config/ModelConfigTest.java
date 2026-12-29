package com.faultlensAI.faultlens.ml.config;

import com.faultlensAI.faultlens.ml.classifier.KnnClassifier;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ModelConfigTest {

    @Test
    void reusesClassifierForMajorityAndReview() {

        try (var context =
                     new AnnotationConfigApplicationContext(ModelConfig.class)) {

            var model = context.getBean(KnnClassifier.class);

            assertSame(model, context.getBean(KnnClassifier.class));

            // Synthetic slow SQL example
            var sql = model.predict(
                    new MetricSample(1300, 400, 500, 200, 75, 2)
            );

            assertEquals(IncidentType.SLOW_SQL, sql.predictedType());
            assertEquals(4, sql.highestVoteCount());
            assertEquals(5, sql.neighbors().size());

            // Synthetic example without a majority
            var mixed = model.predict(
                    new MetricSample(950, 280, 350, 150, 80, 2)
            );

            assertEquals(IncidentType.REVIEW, mixed.predictedType());
            assertEquals(2, mixed.highestVoteCount());
            assertEquals(5, mixed.neighbors().size());
        }
    }
}