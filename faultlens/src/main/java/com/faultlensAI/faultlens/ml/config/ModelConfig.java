package com.faultlensAI.faultlens.ml.config;

import com.faultlensAI.faultlens.ml.classifier.KnnClassifier;
import com.faultlensAI.faultlens.ml.dataset.DatasetLoader;
import com.faultlensAI.faultlens.ml.dataset.DatasetValidator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration(proxyBeanMethods = false)
public class ModelConfig {

    @Bean
    DatasetLoader datasetLoader() {
        return new DatasetLoader();
    }

    @Bean
    DatasetValidator datasetValidator() {
        return new DatasetValidator();
    }

    @Bean
    KnnClassifier knnClassifier(
            DatasetLoader loader,
            DatasetValidator validator
    ) throws IOException {

        var training = loader.loadTrainingData();

        return new KnnClassifier(training, validator);
    }
}