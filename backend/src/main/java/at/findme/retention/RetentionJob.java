package at.findme.retention;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Täglicher Aufbewahrungslauf (Standard 03:15 UTC). */
@Component
public class RetentionJob {

    private final RetentionService service;

    public RetentionJob(RetentionService service) {
        this.service = service;
    }

    @Scheduled(cron = "${findme.retention-cron:0 15 3 * * *}", zone = "UTC")
    public void run() {
        service.run();
    }
}
