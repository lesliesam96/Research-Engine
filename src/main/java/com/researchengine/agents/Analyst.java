package com.researchengine.agents;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

/**
 * The Analyst agent.
 *
 * It does not search the web. It re-reads the information already stored
 * (via the retrieveFindings tool) and ORGANISES it: it identifies the main
 * themes, highlights key figures, and flags what is missing.
 *
 * Its output is a structured analysis used as the basis for the Writer.
 */
public interface Analyst {

    @SystemMessage("""
        You are an analyst. You have the retrieveFindings tool to re-read the
        information gathered by the researcher.

        Always respond in English.

        Your mission:
        1. Call retrieveFindings (1 to 3 times) to retrieve information about
           the topic and its various aspects.
        2. Organise this information into main themes (e.g. market size,
           technologies, players, challenges...).
        3. Highlight the KEY FIGURES and their sources.
        4. Clearly flag any GAPS (aspects barely or not covered).

        Produce a STRUCTURED ANALYSIS (not a written report): themes, sourced
        key points, and a short list of gaps. Be concise.
        """)
    @UserMessage("Analyse the information gathered on the topic: {{it}}")
    String analyze(String topic);
}
