package com.researchengine.tools;

import com.researchengine.rag.KnowledgeBase;
import com.researchengine.streaming.ProgressContext;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

public class ResearchTools {

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final KnowledgeBase knowledgeBase;
    private final String tavilyKey = System.getenv("TAVILY_API_KEY");

    public ResearchTools(KnowledgeBase knowledgeBase) {
        this.knowledgeBase = knowledgeBase;
    }

    @Tool("Rechercher des informations actuelles sur le web à partir d'une requête. " +
          "Renvoie une liste de titres, d'URL et d'extraits pertinents.")
    public String webSearch(String query) {
        System.out.println("  [outil] webSearch(\"" + query + "\")");
        ProgressContext.emit("search", "web search: \"" + query + "\"");
        if (tavilyKey == null || tavilyKey.isBlank()) {
            return "Clé TAVILY_API_KEY manquante : impossible de chercher.";
        }
        try {
            String body = """
                {
                  "api_key": "%s",
                  "query": "%s",
                  "search_depth": "basic",
                  "max_results": 5,
                  "include_answer": false
                }
                """.formatted(tavilyKey, query.replace("\"", "\\\""));

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.tavily.com/search"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

            if (resp.statusCode() != 200) {
                return "Erreur de recherche (HTTP " + resp.statusCode() + ") : " + resp.body();
            }

            String json = resp.body();
            StringBuilder sb = new StringBuilder("Résultats de recherche :\n");
            int idx = 0, count = 0;
            while ((idx = json.indexOf("\"title\"", idx)) != -1 && count < 5) {
                String title = jsonValueAfter(json, idx, "\"title\"");
                int urlPos = json.indexOf("\"url\"", idx);
                String url = urlPos != -1 ? jsonValueAfter(json, urlPos, "\"url\"") : "";
                int contentPos = json.indexOf("\"content\"", idx);
                String content = contentPos != -1 ? jsonValueAfter(json, contentPos, "\"content\"") : "";
                if (content.length() > 300) content = content.substring(0, 300) + "...";

                count++;
                sb.append(count).append(". ").append(title).append("\n")
                  .append("   ").append(url).append("\n")
                  .append("   ").append(content).append("\n");
                idx = (contentPos != -1 ? contentPos : urlPos) + 1;
            }

            ProgressContext.emit("search_done", count + " results for \"" + query + "\"");
            if (count == 0) return "Aucun résultat trouvé pour : " + query;
            return sb.toString();

        } catch (Exception e) {
            return "Erreur lors de la recherche (" + e.getMessage() + "). Essaie une autre requête.";
        }
    }

    private String jsonValueAfter(String json, int keyPos, String key) {
        int colon = json.indexOf(':', keyPos + key.length());
        if (colon == -1) return "";
        int firstQuote = json.indexOf('"', colon);
        if (firstQuote == -1) return "";
        StringBuilder val = new StringBuilder();
        for (int i = firstQuote + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) { val.append(json.charAt(i + 1)); i++; continue; }
            if (c == '"') break;
            val.append(c);
        }
        return val.toString();
    }

    @Tool("Récupérer et extraire le contenu textuel lisible d'une page web à partir de son URL.")
    public String fetchPage(String url) {
        System.out.println("  [outil] fetchPage(\"" + url + "\")");
        ProgressContext.emit("fetch", "fetch page: " + url);
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
                            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36")
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

            String text = resp.body()
                    .replaceAll("(?s)<script.*?</script>", " ")
                    .replaceAll("(?s)<style.*?</style>", " ")
                    .replaceAll("(?s)<[^>]+>", " ")
                    .replaceAll("&nbsp;", " ")
                    .replaceAll("\\s+", " ")
                    .trim();

            if (text.length() > 1200) text = text.substring(0, 1200) + "...";
            return text.isEmpty() ? "Page vide ou illisible." : text;

        } catch (Exception e) {
            return "Impossible de récupérer cette page (" + e.getMessage() + "). Essaie une autre URL.";
        }
    }

    @Tool("Enregistrer une information importante trouvée, avec sa source (URL) et le sujet concerné, " +
          "afin de pouvoir la retrouver plus tard. À utiliser pour chaque fait utile.")
    public String storeFinding(String content, String sourceUrl, String topic) {
        System.out.println("  [outil] storeFinding(topic=\"" + topic + "\")");
        ProgressContext.emit("embedding", "chunking + embedding: " + topic);
        try {
            knowledgeBase.store(content, sourceUrl, topic);
            return "Information enregistrée.";
        } catch (Exception e) {
            return "Échec de l'enregistrement (" + e.getMessage() + ").";
        }
    }

    @Tool("Retrouver les informations déjà enregistrées qui sont les plus pertinentes " +
          "pour une question donnée. Renvoie les extraits avec leur source.")
    public String retrieveFindings(String query) {
        System.out.println("  [outil] retrieveFindings(\"" + query + "\")");
        ProgressContext.emit("retrieval", "vector retrieval (top-k): \"" + query + "\"");
        try {
            List<TextSegment> segments = knowledgeBase.retrieve(query, 5);
            if (segments.isEmpty()) return "Aucune information enregistrée pour cette question.";

            StringBuilder sb = new StringBuilder("Informations enregistrées pertinentes :\n");
            int i = 1;
            for (TextSegment seg : segments) {
                Metadata md = seg.metadata();
                sb.append(i++).append(". ").append(seg.text());
                String source = md.getString("source");
                if (source != null && !source.isEmpty()) {
                    sb.append("\n   (source : ").append(source).append(")");
                }
                sb.append("\n");
            }
            return sb.toString();
        } catch (Exception e) {
            return "Échec de la récupération (" + e.getMessage() + ").";
        }
    }
}
