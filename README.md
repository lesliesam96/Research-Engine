# 🔬 Research Engine — Autonomous Multi-Agent Research & Report System

<a href="https://github.com/lesliesam96"><img src="https://raw.githubusercontent.com/lesliesam96/lesliesam96/8435982063e13874a747ebf7523bd88e718faa98/assets/samanthapeak-banner.png" width="640" alt="SamanthaPeak — Intelligence. Engineered for Trust."></a>


> Give it a topic. Four **Claude** agents research the web, build a vector knowledge base, draft a sourced report and critique it in a loop — then an independent **Gemini** agent fact-checks the result. Every step streams live to the browser, and the final report can be translated on demand.

A portfolio project that orchestrates **three agent frameworks** and **two LLM providers** behind a single Spring Boot service, with live Server-Sent-Events streaming and production-style observability.


---

## ✨ What it does

Given any research topic (e.g. *"the AI agents market in 2026"*), the system autonomously:

1. **Researches** the open web (no documents supplied), collecting and embedding findings into a vector store.
2. **Analyses** the knowledge base, organising themes and flagging gaps.
3. **Writes** a structured, sourced report.
4. **Critiques** its own work in a loop — and decides *why* it falls short: missing **data** (→ go research more) or weak **writing** (→ rewrite).
5. **Fact-checks** the final report with a *different* model (Gemini) for an independent second opinion.
6. **Translates** the finished report into any language on demand.

The fact-checker routinely catches things the writing agents miss — e.g. flagging a CAGR-vs-growth math inconsistency, unrealistic adoption figures, or vendor-biased sources. That cross-model verification is the whole point.

---

## 🧠 Architecture

![Architecture](docs/architecture.png)

### Two agentic loops

The Critic doesn't just score — it **diagnoses** the type of weakness, and the Coordinator routes accordingly:

| Critic verdict | Loop triggered | Action |
|----------------|----------------|--------|
| `TYPE: DATA` (missing data) | **Knowledge-gap loop** | Re-run Researcher + Analyst + Writer with targeted feedback |
| `TYPE: WRITING` (weak writing) | **Quality loop** | Writer revises the draft only |

This is what makes it *agentic* rather than a fixed pipeline: the system reasons about what it lacks and goes to get it.

---

## 🌍 On-demand translation

Once a report is generated, it can be translated into any language without re-running the whole pipeline. A dedicated **Translator agent** (LangChain4J + Claude) handles this through a separate endpoint, so the expensive research stage runs only once and the cheap translation step can be triggered on demand.

- The UI shows a language selector and a **Translate** button under each report (Français, Español, Deutsch, Italiano, Português, 中文, العربية), plus a **Show original** toggle.
- Markdown structure is preserved exactly — headings, tables, lists, links and the Gemini fact-check block all survive the translation.
- Exposed as `POST /translate` so it is reusable by any client, not just the web UI.

```bash
curl -X POST http://localhost:8080/translate \
  -H "Content-Type: application/json" \
  -d '{"text": "# AI Agents Market\n\nThe market is **growing fast**.", "lang": "French"}'
```

This keeps the design clean: research is generated once in English, and presentation (translation) is a separate, cheap, reusable concern.

---

## 🛠️ Tech stack

| Layer | Choice | Why |
|-------|--------|-----|
| **Claude agents** | [LangChain4J](https://docs.langchain4j.dev/) | Mature Java agent framework: AI services, tools, chat memory |
| **Gemini fact-checker** | [Google ADK](https://google.github.io/adk-docs/) | Dedicated multi-agent kit; demonstrates cross-framework + cross-provider orchestration |
| **API + observability** | Spring Boot 4 + Micrometer/Actuator | REST, Server-Sent Events, health & custom business metrics |
| **RAG** | AllMiniLM-L6-v2 (ONNX, local) + in-memory vector store | Local embeddings: free, private, zero external dependency. Knowledge base is rebuilt fresh per request |
| **Web search** | Tavily API | Clean JSON results (replaced fragile HTML scraping) |
| **LLMs** | Claude Haiku 4.5 (dev) / Sonnet 4.5 (showcase) · Gemini Flash | Pluggable behind one config line |

> **On the vector store:** the project uses a local in-memory store because each report builds its knowledge base from scratch for a single topic — there is no persistent corpus to maintain, which keeps the project dependency-free and runnable in one command. The store is isolated behind `KnowledgeBase`, so swapping in a persistent vector database (Qdrant, pgvector, …) is a drop-in change.

---

## 📊 Observability

The Coordinator is instrumented with Micrometer. After a run:

```bash
curl http://localhost:8080/actuator/metrics/research.reports.total      # reports generated
curl http://localhost:8080/actuator/metrics/research.revisions.total    # self-corrections
curl http://localhost:8080/actuator/metrics/research.report.duration    # end-to-end time
curl http://localhost:8080/actuator/health                              # service health
```

This fills LangChain4J's main gap (observability) with Spring's strength — a deliberate reason for combining the two frameworks.

---

## 🚀 Running it

### Prerequisites

- **Java 25** (Eclipse Temurin) and **Maven 3.9+**
- API keys as environment variables:

```bash
export ANTHROPIC_API_KEY="sk-ant-..."
export TAVILY_API_KEY="tvly-..."
export GOOGLE_API_KEY="..."          # Google AI Studio (free) — for the Gemini fact-checker
```

### Start the server

```bash
mvn spring-boot:run
```

Then open **http://localhost:8080** and enter a topic — watch the agent pipeline stream live.

### Or call the API directly

```bash
# Blocking JSON response
curl -X POST http://localhost:8080/reports \
  -H "Content-Type: application/json" \
  -d '{"topic": "the AI agents market in 2026"}'

# Live event stream (Server-Sent Events)
curl -N "http://localhost:8080/reports/stream?topic=the%20AI%20agents%20market%20in%202026"

# Translate a generated report
curl -X POST http://localhost:8080/translate \
  -H "Content-Type: application/json" \
  -d '{"text": "# Report ...", "lang": "French"}'
```

A full run takes ~4–7 minutes (multiple research/critique passes with rate-limit-friendly pauses).

---

## 🧩 Engineering problems solved

A few of the non-trivial issues worked through while building this:

- **Web search reliability.** DuckDuckGo HTML scraping returned anti-bot challenge pages (HTTP 202). Switched to the Tavily API for clean, structured JSON.
- **Rate-limit management.** Agents accumulated context across tool calls and revision passes, tripping provider rate limits. Fixed with strict per-tool limits in prompts, bounded chat-memory windows, capped page fetches, and pauses between orchestration stages.
- **Report truncation.** Long reports were cut mid-section by the token cap; raised `maxTokens` so the Writer finishes cleanly.
- **Cross-framework dependency resolution.** Google ADK pulls a large Google/gRPC dependency tree alongside LangChain4J and Spring; verified clean resolution and isolated the ADK agent so it can be disabled without touching the Claude pipeline.
- **Model deprecation.** `gemini-2.0-flash` was retired; pinned to the `gemini-flash-latest` alias to avoid future churn.
- **Pluggable storage.** Kept the vector store behind a clean `KnowledgeBase` interface so in-memory and persistent backends are interchangeable.

---

## 📁 Project structure

```
src/main/java/com/researchengine/
├── Main.java                       # Spring Boot entry point
├── config/AppConfig.java           # Beans: model, agents, tools, coordinator
├── api/ReportController.java       # POST /reports + GET /reports/stream (SSE) + POST /translate
├── orchestration/Coordinator.java  # Pipeline + two agentic loops + metrics
├── agents/
│   ├── Researcher.java             # collects & memorises (Claude)
│   ├── Analyst.java                # organises the knowledge base (Claude)
│   ├── Writer.java                 # drafts & revises (Claude)
│   ├── Critic.java                 # scores & diagnoses gap type (Claude)
│   ├── FactChecker.java            # independent verification (Gemini / ADK)
│   └── Translator.java             # on-demand report translation (Claude)
├── tools/ResearchTools.java        # web search, fetch, store, retrieve
├── rag/KnowledgeBase.java          # local embeddings + vector store
└── streaming/                      # live progress bus for SSE
src/main/resources/static/index.html # live pipeline dashboard
```

---

## 🔭 Possible extensions

- Persistent vector database (Qdrant / pgvector) for a cumulative, reusable corpus
- Report persistence and a history view
- Additional specialist agents (e.g. a dedicated source-quality grader)
- Per-run trace export (OpenTelemetry)

---

## 👤 Author

**Leslie TIENTCHEU**
[LinkedIn](https://www.linkedin.com/in/leslietientcheu) · [GitHub](https://github.com/lesliesam96)

Built as a hands-on exploration of multi-agent orchestration in Java — combining LangChain4J, Google ADK and Spring Boot, with two LLM providers cooperating in a single request.

---

## 📝 License

Released under the MIT License — see [`LICENSE`](LICENSE).
