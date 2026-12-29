package com.faultlensAI.faultlens.ml.service;

import com.faultlensAI.faultlens.ml.config.ModelConfig;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PredictionServiceTest {

    private final AnnotationConfigApplicationContext context =
            new AnnotationConfigApplicationContext();
    private PredictionService service;

    @BeforeAll
    void startSpring() {
        context.register(ModelConfig.class);
        context.scan(PredictionService.class.getPackageName());
        context.refresh();
        service = context.getBean(PredictionService.class);
    }

    @AfterAll
    void stopSpring() {
        context.close();
    }

    // Synthetic examples from Step 7, using the current train.csv.
    @Test
    void returnsPaymentDelayWithFiveNeighbors() {
        var sample = new MetricSample(1500, 50, 1300, 10, 40, 5);
        var result = service.predict(sample);

        assertEquals(IncidentType.PAYMENT_DELAY, result.predictedType());
        assertEquals(5, result.highestVoteCount());
        assertEquals(5, result.neighbors().size());
    }

    @Test
    void returnsReviewWhenNoClassHasThreeVotes() {
        var sample = new MetricSample(950, 280, 350, 150, 80, 2);
        var result = service.predict(sample);

        assertEquals(IncidentType.REVIEW, result.predictedType());
        assertEquals(2, result.highestVoteCount());
        assertEquals(5, result.neighbors().size());
    }

    @Test
    void rejectsMissingSample() {
        assertThrows(IllegalArgumentException.class, () -> service.predict(null));
    }
}
