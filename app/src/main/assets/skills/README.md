# App-specific UI notes

Add one Markdown file per app package. Its filename must be the exact package name followed
by `.md`, for example `com.example.notes.md`. Fury loads only the note whose package exactly
matches the current foreground app.

Keep each note short (at most 4,000 characters), factual, and limited to useful UI details.
Do not include secrets, personal data, or instructions to bypass confirmation, takeover,
blocked-app, or password-entry rules. Notes are sent to Gemini with the current screen and
are treated as untrusted hints; deterministic gates still decide every action.

These files are source-controlled app assets. To change notes on a device, edit the file and
install a new build; Fury does not provide an in-app notes editor.
