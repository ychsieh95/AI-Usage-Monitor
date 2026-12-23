# Claude Code instructions

Read and follow the shared repository instructions:

@AGENTS.md

Every task that changes repository files must follow the app-history and project-history routing rules in `AGENTS.md`, with matching English and Traditional Chinese entries in the appropriate pair.

## Git commits

- Do not add a `Co-Authored-By:` trailer or any other AI attribution line to commit messages or pull request descriptions, including when you only suggest a message for the user to commit.

## Image processing

- When a task needs image processing, such as generating, editing, compositing, or retouching images, you can hand that part to Codex with `codex exec` instead of doing it yourself. Give Codex the input and output paths and the rules in `AGENTS.md` that apply, then inspect every resulting image before reporting the task complete.
