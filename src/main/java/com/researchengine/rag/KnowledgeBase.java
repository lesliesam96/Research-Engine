package com.researchengine.rag;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2.AllMiniLmL6V2EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;

import java.util.List;

/**
 * La "mémoire" du système : une base vectorielle.
 * Tout est local : embeddings dans la JVM (AllMiniLM, ONNX) + store en mémoire.
 *
 * clear() vide la base au début de chaque rapport (repart de zéro), pour que
 * chaque analyse se fonde uniquement sur les données fraîchement collectées.
 */
public class KnowledgeBase {

    private final EmbeddingModel embeddingModel = new AllMiniLmL6V2EmbeddingModel();
    private InMemoryEmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();

    public void clear() {
        this.store = new InMemoryEmbeddingStore<>();
        System.out.println("[KnowledgeBase] Base réinitialisée (in-memory).");
    }

    public void store(String content, String sourceUrl, String topic) {
        Metadata metadata = new Metadata();
        metadata.put("source", sourceUrl == null ? "" : sourceUrl);
        metadata.put("topic", topic == null ? "" : topic);

        TextSegment segment = TextSegment.from(content, metadata);
        Embedding embedding = embeddingModel.embed(segment).content();
        store.add(embedding, segment);
    }

    public List<TextSegment> retrieve(String query, int topK) {
        Embedding queryEmbedding = embeddingModel.embed(query).content();

        EmbeddingSearchRequest request = EmbeddingSearchRequest.builder()
                .queryEmbedding(queryEmbedding)
                .maxResults(topK)
                .minScore(0.0)
                .build();

        EmbeddingSearchResult<TextSegment> result = store.search(request);
        return result.matches().stream()
                .map(EmbeddingMatch::embedded)
                .toList();
    }
}
