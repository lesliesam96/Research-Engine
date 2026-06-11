package com.researchengine.api;

import com.researchengine.orchestration.Coordinator;
import com.researchengine.agents.Translator;
import com.researchengine.streaming.ProgressBus;
import com.researchengine.streaming.ProgressContext;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Le contrôleur REST : expose le système multi-agent via HTTP.
 *
 * POST /reports         -> lance les agents et renvoie le rapport (JSON, bloquant).
 * GET  /reports/stream  -> même travail, mais STREAME la progression en direct
 *                          (Server-Sent Events) puis envoie le rapport final.
 */
@RestController
public class ReportController {

    private final Coordinator coordinator;
    private final Translator translator;
    private final ExecutorService workers = Executors.newCachedThreadPool();

    public ReportController(Coordinator coordinator, Translator translator) {
        this.coordinator = coordinator;
        this.translator = translator;
    }

    public record ReportRequest(String topic) {}
    public record ReportResponse(String topic, String report) {}

    public record TranslateRequest(String text, String lang) {}
    public record TranslateResponse(String lang, String translation) {}

    @PostMapping("/translate")
    public TranslateResponse translate(@RequestBody TranslateRequest request) {
        String out = translator.translate(request.text(), request.lang());
        return new TranslateResponse(request.lang(), out);
    }

    @PostMapping("/reports")
    public ReportResponse generate(@RequestBody ReportRequest request) {
        String report = coordinator.run(request.topic());
        return new ReportResponse(request.topic(), report);
    }

    @GetMapping(value = "/reports/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam String topic) {
        // Pas de timeout (0L) : un rapport peut prendre plusieurs minutes.
        SseEmitter emitter = new SseEmitter(0L);

        workers.submit(() -> {
            ProgressBus bus = new ProgressBus();
            // chaque étape émise par le coordinateur/les outils -> event SSE "progress"
            bus.subscribe(ev -> {
                try {
                    emitter.send(SseEmitter.event()
                            .name("progress")
                            .data(ev.step() + "|" + ev.detail()));
                } catch (Exception ignored) {
                    // le client s'est déconnecté : on ignore
                }
            });

            try {
                ProgressContext.set(bus);
                emitter.send(SseEmitter.event().name("progress").data("start|topic: " + topic));

                String report = coordinator.run(topic);

                // rapport final dans un event dédié
                emitter.send(SseEmitter.event().name("report").data(report));
                emitter.complete();
            } catch (Exception e) {
                try {
                    emitter.send(SseEmitter.event().name("error").data(e.getMessage()));
                } catch (Exception ignored) {}
                emitter.completeWithError(e);
            } finally {
                ProgressContext.clear();
            }
        });

        return emitter;
    }
}
