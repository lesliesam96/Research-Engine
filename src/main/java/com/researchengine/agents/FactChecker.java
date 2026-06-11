package com.researchengine.agents;

import com.google.adk.agents.LlmAgent;
import com.google.adk.events.Event;
import com.google.adk.runner.InMemoryRunner;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import io.reactivex.rxjava3.core.Flowable;

/**
 * The Fact-Checker — a Google ADK agent powered by Gemini.
 *
 * Notable point: it is the ONLY agent in the system that is not built with
 * LangChain4J and does not use Claude. It makes TWO agent frameworks
 * (LangChain4J + ADK) and TWO LLM providers (Claude + Gemini) work together.
 *
 * Its role: re-read the final report produced by the Claude agents and flag
 * questionable or unsupported claims, with a fresh perspective (a different
 * model = a different point of view, useful for verification).
 */
public class FactChecker {

    private final LlmAgent agent;
    private final InMemoryRunner runner;

    public FactChecker() {
        this.agent = LlmAgent.builder()
                .name("fact_checker")
                .model("gemini-flash-latest")
                .description("Checks the reliability of a research report.")
                .instruction("""
                    You are a rigorous and independent fact-checker.
                    You are given a research report written by another AI.
                    Your mission: spot questionable claims, implausible or
                    unsourced figures, and any internal inconsistencies.

                    Always respond in English.

                    Reply concisely:
                    - OVERALL RELIABILITY: (high / medium / low)
                    - POINTS TO VERIFY: a short list (3 to 5 bullets) of the
                      most at-risk claims, each with a brief reason.
                    Do not rewrite the report; just verify it.
                    """)
                .build();
        this.runner = new InMemoryRunner(agent, "research_engine");
    }

    /** Checks a report and returns the fact-checker's verdict. */
    public String check(String report) {
        Session session = runner
                .sessionService()
                .createSession("research_engine", "system")
                .blockingGet();
        Content message = Content.fromParts(
                Part.fromText("Verify this report:\n\n" + report));
        Flowable<Event> events = runner.runAsync("system", session.id(), message);
        StringBuilder sb = new StringBuilder();
        events.blockingForEach(event -> {
            if (event.finalResponse() && event.content().isPresent()) {
                event.content().get().parts().ifPresent(parts ->
                        parts.forEach(part ->
                                part.text().ifPresent(sb::append)));
            }
        });
        return sb.toString();
    }
}
