package com.researchengine.orchestration;

import com.researchengine.agents.Analyst;
import com.researchengine.agents.Critic;
import com.researchengine.agents.FactChecker;
import com.researchengine.agents.Researcher;
import com.researchengine.agents.Writer;
import com.researchengine.rag.KnowledgeBase;
import com.researchengine.streaming.ProgressContext;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le Coordinateur : chef d'orchestre du système multi-agent.
 *
 * Chaîne : Researcher -> Analyst -> Writer -> Critic (deux boucles) ->
 *          FactChecker (vérification finale ADK/Gemini).
 *
 * Au début de chaque rapport, la base de connaissances est VIDÉE pour
 * repartir de zéro (chaque rapport se fonde uniquement sur les données
 * collectées pour son sujet).
 */
public class Coordinator {

    private final Researcher researcher;
    private final Analyst analyst;
    private final Writer writer;
    private final Critic critic;
    private final FactChecker factChecker;
    private final KnowledgeBase knowledgeBase;

    private final int seuil = 7;
    private final int maxRevisions = 3;
    private final long pauseMs = 10_000;

    private final Counter reportsCounter;
    private final Counter revisionsCounter;
    private final Timer reportTimer;

    public Coordinator(Researcher researcher, Analyst analyst, Writer writer,
                       Critic critic, FactChecker factChecker,
                       KnowledgeBase knowledgeBase, MeterRegistry registry) {
        this.researcher = researcher;
        this.analyst = analyst;
        this.writer = writer;
        this.critic = critic;
        this.factChecker = factChecker;
        this.knowledgeBase = knowledgeBase;

        this.reportsCounter = Counter.builder("research.reports.total")
                .description("Nombre total de rapports générés").register(registry);
        this.revisionsCounter = Counter.builder("research.revisions.total")
                .description("Nombre total de révisions effectuées").register(registry);
        this.reportTimer = Timer.builder("research.report.duration")
                .description("Durée de génération d'un rapport").register(registry);
    }

    public String run(String topic) {
        return reportTimer.record(() -> doRun(topic));
    }

    private String doRun(String topic) {
        System.out.println("=== Sujet : " + topic + " ===\n");

        // Repart de zéro : on vide la base avant toute collecte.
        ProgressContext.emit("reset", "clearing vector store");
        knowledgeBase.clear();

        ProgressContext.emit("agent", "Researcher — collecting (Claude · LangChain4J)");
        System.out.println(">> [Chercheur] collecte des informations...");
        researcher.research(topic);

        pause("avant l'analyse");
        ProgressContext.emit("agent", "Analyst — organizing knowledge base (Claude)");
        System.out.println("\n>> [Analyste] organisation des informations...");
        String analysis = analyst.analyze(topic);
        System.out.println("\n--- ANALYSE ---\n" + analysis);

        pause("avant la rédaction");
        ProgressContext.emit("agent", "Writer — drafting report (Claude)");
        System.out.println("\n>> [Rédacteur] rédaction du rapport...");
        String report = writer.write(analysis);

        report = qualityLoop(topic, analysis, report);

        pause("avant la vérification factuelle");
        ProgressContext.emit("factcheck", "Fact-Checker — independent verification (Gemini · Google ADK)");
        System.out.println("\n>> [Fact-Checker ADK/Gemini] vérification du rapport final...");
        String verification;
        try {
            verification = factChecker.check(report);
            System.out.println("\n--- VÉRIFICATION (Gemini) ---\n" + verification);
        } catch (Exception e) {
            verification = "Vérification indisponible (" + e.getMessage() + ").";
            System.out.println(">> Fact-Checker indisponible : " + e.getMessage());
        }

        reportsCounter.increment();
        ProgressContext.emit("done", "report ready");

        return report + "\n\n---\n\n## INDEPENDENT FACT-CHECK (Google ADK / Gemini)\n\n"
                + verification;
    }

    private String qualityLoop(String topic, String analysis, String report) {
        for (int essai = 0; essai <= maxRevisions; essai++) {
            pause("avant l'évaluation");
            ProgressContext.emit("agent", "Critic — reviewing (attempt " + (essai + 1) + ")");
            String review = critic.review(report);
            int note = extraireNote(review);
            String type = extraireType(review);

            System.out.println("\n--- Évaluation (essai " + (essai + 1) + ") ---");
            System.out.println(review);
            System.out.println("Note : " + note + "/10 (seuil " + seuil + ") | Type : " + type);
            ProgressContext.emit("score", "critic score: " + note + "/10 — gap type: " + type);

            if (note >= seuil) {
                System.out.println(">> Qualité suffisante.\n");
                ProgressContext.emit("loop", "quality threshold reached (" + note + "/10)");
                return report;
            }
            if (essai == maxRevisions) {
                System.out.println(">> Nombre max de révisions atteint.\n");
                ProgressContext.emit("loop", "max revisions reached");
                return report;
            }

            revisionsCounter.increment();

            if (type.equals("DATA")) {
                ProgressContext.emit("loop", "data gap → re-researching + re-analyzing");
                System.out.println(">> Manque de DONNÉES : nouvelle collecte ciblée...\n");
                pause("avant nouvelle collecte");
                researcher.research(topic + " — en insistant sur : " + review);
                pause("avant nouvelle analyse");
                analysis = analyst.analyze(topic);
                pause("avant nouvelle rédaction");
                report = writer.write(analysis);
            } else {
                ProgressContext.emit("loop", "writing issue → revising draft");
                System.out.println(">> Problème de RÉDACTION : révision...\n");
                pause("avant la révision");
                report = writer.revise(report, review);
            }
        }
        return report;
    }

    private void pause(String quand) {
        try {
            System.out.println("(pause " + (pauseMs / 1000) + "s " + quand + "...)");
            Thread.sleep(pauseMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private int extraireNote(String review) {
        Matcher m = Pattern.compile("SCORE\\s*:\\s*(\\d{1,2})").matcher(review);
        if (m.find()) {
            try { return Integer.parseInt(m.group(1)); } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    private String extraireType(String review) {
        Matcher m = Pattern.compile("TYPE\\s*:\\s*(DATA|WRITING)").matcher(review.toUpperCase());
        if (m.find()) return m.group(1);
        return "WRITING";
    }
}
