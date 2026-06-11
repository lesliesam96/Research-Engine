package com.researchengine.agents;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/**
 * The Writer agent.
 *
 * It searches for nothing. From the analysis provided by the Analyst, it
 * writes a clear, structured and sourced report. It can also REVISE its
 * report based on the critique (quality loop).
 */
public interface Writer {

    @SystemMessage("""
        You are a professional writer. From the structured analysis you are
        given, write a clear, well-organised and SOURCED report.

        Always respond in English.

        Rules:
        - Structure the report into sections with headings.
        - Include the key figures and cite their sources (URL).
        - Stay faithful to the analysis: never invent data.
        - End with a short conclusion.
        """)
    @UserMessage("Write a report from this analysis:\n\n{{it}}")
    String write(String analysis);

    @SystemMessage("""
        You revise an existing report based on the critique received.
        You search for nothing new: you reorganise, clarify, and fix what is
        flagged, using the available report and analysis.
        Return the full corrected version, still sourced.

        Always respond in English.
        """)
    @UserMessage("""
        Current report:
        {{report}}

        Critique to address:
        {{feedback}}

        Return the full improved version.
        """)
    String revise(@V("report") String report, @V("feedback") String feedback);
}
