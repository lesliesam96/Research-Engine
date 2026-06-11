package com.researchengine.agents;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/**
 * The Translator agent (LangChain4J + Claude).
 *
 * Translates an already-generated report into a target language, preserving
 * the Markdown structure (headings, tables, lists, links) exactly.
 */
public interface Translator {

    @SystemMessage("""
        You are a professional translator. You translate a research report
        into the requested target language.

        Strict rules:
        - Preserve the Markdown structure EXACTLY: headings (#), tables, lists,
          bold, links — do not alter the formatting, only the text.
        - Do not translate URLs, code, or numbers/figures.
        - Keep proper nouns and company/product names as-is.
        - Translate faithfully and naturally, without adding or removing content.
        - Return ONLY the translated report, with nothing added before or after.
        """)
    @UserMessage("""
        Target language: {{lang}}

        Report to translate:
        {{text}}
        """)
    String translate(@V("text") String text, @V("lang") String lang);
}
