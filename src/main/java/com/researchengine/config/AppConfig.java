package com.researchengine.config;

import com.researchengine.agents.Analyst;
import com.researchengine.agents.Critic;
import com.researchengine.agents.FactChecker;
import com.researchengine.agents.Researcher;
import com.researchengine.agents.Translator;
import com.researchengine.agents.Writer;
import com.researchengine.orchestration.Coordinator;
import com.researchengine.rag.KnowledgeBase;
import com.researchengine.tools.ResearchTools;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {

    @Bean
    public ChatModel chatModel() {
        String apiKey = System.getenv("ANTHROPIC_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("ANTHROPIC_API_KEY non définie.");
        }
        return AnthropicChatModel.builder()
                .apiKey(apiKey)
                .modelName("claude-haiku-4-5-20251001")
                .maxTokens(4000)
                .build();
    }

    @Bean
    public KnowledgeBase knowledgeBase() {
        return new KnowledgeBase();
    }

    @Bean
    public ResearchTools researchTools(KnowledgeBase knowledgeBase) {
        return new ResearchTools(knowledgeBase);
    }

    @Bean
    public Researcher researcher(ChatModel model, ResearchTools tools) {
        return AiServices.builder(Researcher.class)
                .chatModel(model)
                .tools(tools)
                .chatMemory(MessageWindowChatMemory.withMaxMessages(12))
                .build();
    }

    @Bean
    public Analyst analyst(ChatModel model, ResearchTools tools) {
        return AiServices.builder(Analyst.class)
                .chatModel(model)
                .tools(tools)
                .chatMemory(MessageWindowChatMemory.withMaxMessages(10))
                .build();
    }

    @Bean
    public Writer writer(ChatModel model) {
        return AiServices.builder(Writer.class)
                .chatModel(model)
                .chatMemory(MessageWindowChatMemory.withMaxMessages(10))
                .build();
    }

    @Bean
    public Critic critic(ChatModel model) {
        return AiServices.builder(Critic.class)
                .chatModel(model)
                .build();
    }

    @Bean
    public Translator translator(ChatModel model) {
        return AiServices.builder(Translator.class)
                .chatModel(model)
                .build();
    }

    @Bean
    public FactChecker factChecker() {
        return new FactChecker();
    }

    @Bean
    public Coordinator coordinator(Researcher researcher, Analyst analyst,
                                   Writer writer, Critic critic,
                                   FactChecker factChecker,
                                   KnowledgeBase knowledgeBase,
                                   MeterRegistry registry) {
        return new Coordinator(researcher, analyst, writer, critic, factChecker, knowledgeBase, registry);
    }
}
