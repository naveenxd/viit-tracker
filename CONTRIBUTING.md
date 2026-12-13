# Contributing

- Keep changes small and focused.
- Build and test before opening a pull request:

```bash
./gradlew :androidApp:assembleGithubDebug
./gradlew :androidApp:testGithubDebugUnitTest
```

- Do not commit secrets, keystores, or `local.properties`.
- Match the existing Kotlin style in the file you touch.
