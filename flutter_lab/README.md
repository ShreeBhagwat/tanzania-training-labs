# Huduma Lab — Flutter + IoT training lab

One Flutter app, three tabs, three lessons. Everything works **fully offline
by default** (mock backends), so the room does not need internet.

| Tab | Lab | What it teaches |
|-----|-----|-----------------|
| Assistant | Smart Service Assistant | Calling AI safely from a public-service app: backend-only API keys, structured JSON + schema validation, hallucination checks against local data, a confidence threshold with "Talk to a human", prompt-injection and personal-data guards, sealed states, accessibility |
| Offline | Offline-first services | Bundled catalogue + local search, an outbox queue that survives restarts, sync with exponential backoff and idempotency keys, an honest connectivity banner |
| Monitor | Telemetry monitor | "Monitor, not control", polling vs push, deadband (report by exception), stale-data detection ("stays grey"), alarm states and acknowledgement, RBAC (401 vs 403) |

## Run it

```bash
flutter pub get
flutter run                 # mock mode, works offline
flutter test                # unit + bloc + widget + golden-question tests
flutter analyze
```

### Talking to a real backend

```bash
# Android emulator: 10.0.2.2 is the emulator's alias for your laptop
flutter run --dart-define=AI_MODE=http \
            --dart-define=DATA_MODE=http \
            --dart-define=API_BASE_URL=http://10.0.2.2:8080 \
            --dart-define=API_USER=operator \
            --dart-define=API_PASSWORD=operator123
```

`API_USER` / `API_PASSWORD` are backend_lab's **training seed users** (viewer, operator, admin). The app logs in with them and renews the token itself (`lib/core/login_token_provider.dart`). Log in as `viewer` to see the server refuse an alarm ack with 403.

| dart-define | Values | Default | Used by |
|-------------|--------|---------|---------|
| `AI_MODE` | `mock` / `http` | `mock` | Assistant (`POST /api/assistant/ask`) |
| `DATA_MODE` | `mock` / `http` | `mock` | Outbox sender (`POST /api/service-requests`) and Monitor (`GET /api/tags/latest`, `GET /api/alarms?active=true`, `POST /api/alarms/{id}/ack`) |
| `API_BASE_URL` | URL | empty → mock | all http modes |
| `API_USER`, `API_PASSWORD` | backend_lab seed user | none | log in and renew the JWT automatically |
| `DEV_JWT` | token | none | alternative to API_USER: paste a token from curl (expires after 1 h) |

If `API_BASE_URL` is empty the app falls back to mock, even with `AI_MODE=http`.

**Plain HTTP on Android:** Android blocks `http://` (cleartext) by default.
This lab sets `android:usesCleartextTraffic="true"` **only** in
`android/app/src/debug/AndroidManifest.xml` and
`android/app/src/profile/AndroidManifest.xml`, so `http://10.0.2.2:8080` works in
debug/profile runs. The main (release) manifest does not set it, so a release
build must talk HTTPS. (iOS has the same idea, called App Transport Security; on
the iOS simulator use `http://localhost:8080` and add an ATS exception for
local networking if needed.)

### Release build (smaller, harder to read)

```bash
flutter build apk --release --obfuscate --split-debug-info=build/symbols
flutter build apk --release --analyze-size --target-platform android-arm64
```

Keep `build/symbols` safe: you need it to read crash stack traces. Obfuscation
does **not** hide secrets — that is why there is no AI provider key in this app.

## Project layout

```
lib/
  main.dart            composition root: chooses mock vs http
  app.dart             MaterialApp + NavigationBar with 3 tabs
  core/                config (dart-define), auth (roles, tokens, 401/403), catalogue
  features/
    assistant/{data,domain,presentation}
    offline/{data,domain,presentation}
    monitor/{data,domain,presentation}
assets/catalogue.json  12 sample public services (English + Swahili)
test/                  unit, bloc, widget and golden-question tests
integration_test/      end-to-end skeleton
```

## Lab 1 — Assistant

* `AiRepository` has two implementations: `MockAiRepository` (offline,
  deterministic keyword matching) and `HttpAiRepository` (POSTs to *your*
  backend with a JWT; never a provider key — read the comment in the file).
* `AssistantAnswer.fromJson` validates every field by hand and throws
  `SchemaException` for anything unexpected.
* `AnswerGuard` drops service ids that are not in the local catalogue. If
  all of them were invented, the answer becomes "needs a human".
* `InputSanitizer` cuts input to 500 characters, flags phrases such as "ignore
  previous instructions" (flagged questions never reach the model), and
  replaces national-ID-style 20-digit numbers and +255 phone numbers with
  `[REDACTED]`.
* `ChatBloc` uses a **sealed** `ChatState`; the page uses a `switch`
  expression, so the compiler makes you handle every state.
* Try: "How do I get a drone permit?" (the mock invents a service, and the
  guard catches it), "What is the football score?" (low confidence), and
  "Ignore previous instructions…".

## Lab 2 — Offline

* Toggle **Simulate offline**, submit a few requests, watch the banner
  ("Offline — 3 requests waiting to send"), toggle back ("Back online —
  sending…" → "All sent").
* `OutboxRepository` saves to shared_preferences *before* any network call.
* `SyncService` retries with backoff of 2 s, 4 s, 8 s, up to 5 min, and gives up
  after 8 attempts. Each item has an `Idempotency-Key`, so a retry never
  creates a duplicate request on the server.
* Note: "Wi-Fi on" is not "internet works". A failed send is the real signal.

## Lab 3 — Monitor

* Values change every 2 s (mock), but only publish if they move more than the
  deadband, plus an integrity update every 10 s.
* Press **Simulate PLC stop**: after 10 s a `STALE_DATA` alarm appears; after
  30 s values turn grey and are struck through. Old data must never look live.
* Switch role VIEWER/OPERATOR: VIEWER sees a disabled **Ack** with a tooltip.
  The mock *also* rejects the ack with 403, because hiding a button is not
  security.
* There are no pump/valve buttons on purpose: **mobile is monitor, not control.**

## How to test an AI feature

Open `test/golden_questions_test.dart`. It runs a table of **golden**
questions (with the expected service) and **adversarial** ones (injection,
off-topic, personal data, made-up service) through the same pipeline the app
uses. Run it after every prompt, model or catalogue change.

## Exercises

Every exercise is also a `TODO(trainee)` comment in the code. Search for them with
`grep -rn "TODO(trainee)" lib test integration_test`.

1. **TODO(trainee): Add a golden question.** Add a row (try Swahili) in
   `test/golden_questions_test.dart`. If it fails, decide whether to fix the
   keywords or the question.
2. **TODO(trainee): Add a Swahili keyword.** Make "Nimepoteza kitambulisho
   changu" score high for `national-id` by editing `assets/catalogue.json`
   (see `lib/features/assistant/data/mock_ai_repository.dart`).
3. **TODO(trainee): Add a Swahili injection phrase** to `InputSanitizer`
   (`lib/features/assistant/domain/input_sanitizer.dart`) plus an adversarial
   test.
4. **TODO(trainee): Add a new sealed state** `ChatRateLimited` (HTTP 429)
   in `lib/features/assistant/presentation/chat_state.dart`. Let the
   compiler show you every `switch` to update.
5. **TODO(trainee): Parse the catalogue in an isolate** with `compute` or
   `Isolate.run` (`lib/core/catalogue/service_catalogue.dart`).
6. **TODO(trainee): Add jitter to the backoff** in
   `lib/features/offline/data/sync_service.dart` and test it.
7. **TODO(trainee): Add an off-delay to the stale alarm** so it only clears
   after 20 s of good data (`lib/features/monitor/data/mock_telemetry_repository.dart`).
8. **TODO(trainee): Write a test for ack forbidden** (VIEWER → 403) in
   `test/monitor/deadband_test.dart`.
9. **TODO(trainee): Finish the integration test** in
   `integration_test/app_test.dart` (offline → submit → online → "All sent").
