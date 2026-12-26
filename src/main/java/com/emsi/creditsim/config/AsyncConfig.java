package com.emsi.creditsim.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Exécution en arrière-plan de l'analyse IA : le client n'attend plus la réponse du modèle.
 * Avec creditsim.analyse.async=false (utilisé par les tests), l'analyse s'exécute tout de suite dans le même fil.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "analyseExecutor")
    public Executor analyseExecutor(@Value("${creditsim.analyse.async:true}") boolean asynchrone) {
        if (!asynchrone) {
            return new SyncTaskExecutor();
        }
        ThreadPoolTaskExecutor executeur = new ThreadPoolTaskExecutor();
        executeur.setCorePoolSize(2);
        executeur.setMaxPoolSize(2);
        executeur.setQueueCapacity(50);
        executeur.setThreadNamePrefix("analyse-ia-");
        executeur.initialize();
        return executeur;
    }
}
