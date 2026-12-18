package app.deepmove;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import app.deepmove.classification.ClassifierSettings;
import app.deepmove.engine.EngineSettings;

// @EnableScheduling runs the analysis worker's poll loop (AnalysisWorker).
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({ EngineSettings.class, ClassifierSettings.class })
public class DeepmoveApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeepmoveApplication.class, args);
    }
}
