# Start with Codex (Windows PowerShell)
Extract ZIP into a project directory, e.g. C:\Projects\WorthIt-AI. Open PowerShell there.
```powershell
cd C:\Projects\WorthIt-AI
git --version
java -version
node --version
npm --version
codex --version
codex
```
If prerequisites are missing, ask Codex to explain installation; do not install system-wide tools without approval. Maven wrapper should be generated during scaffolding. Do not paste API keys into chat or terminal prompts that are logged. Rotate previously exposed keys.
## First prompt
Read AGENTS.md, all docs and relevant skills. Inspect this directory and installed tools. The approved stack is Spring Boot, Java 25, Maven, Angular TypeScript, PostgreSQL and modular monolith. AI integration is undecided. Do not reopen the stack decision. Propose compatible versions, minimal dependencies, repository structure and a small foundation plan. Explain in beginner-friendly language and wait for approval of that plan. Guide me through the mock-only local vertical slice; edit files or execute commands only when I explicitly delegate that task. No live APIs, paid calls, deployment or unnecessary dependencies. Update progress and decisions, and provide exact local run commands.
## Resume prompt
Read AGENTS.md and docs/PROGRESS.md, inspect git status and relevant docs/skills, summarize current state and suggest the next task and wait for my instruction. Report tests and blockers.

## Existing project
Merge only the context files into your existing repository after reviewing differences; do not overwrite existing README or gitignore blindly. Ask Codex to inspect build.gradle or build.gradle.kts and settings files and propose a Maven migration without editing anything.
