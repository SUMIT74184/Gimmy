# Contributing

Use Java for application logic and XML for UI resources. Follow [DESIGN.md](DESIGN.md) for color, type and component styles. Keep file access scoped to MediaStore and user-selected documents. Run the build, lint and tests from the README before opening a pull request. Record devices and observed behavior when validating playback or compression.

Keep audio libraries, credentials, keystores and local configuration out of Git. Use generated test signals or properly licensed test fixtures. Provide device and Android version details in bug reports.

Document the source, licence and required notices when adding third-party code or artwork. The release checks scan tracked paths and APK entries for common recording and credential extensions, and verify the bundled licence files. Review newly added assets directly as part of each change.
