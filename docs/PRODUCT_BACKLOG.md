# WudjaBudja — Master Product Backlog

**Project Purpose:** A unified, AI-powered travel planning tool designed to optimize group trips based on combined interests and budgets, eliminating the stress of designated "group planners."

**Architecture Style: Local Application with Cloud AI Model Integration** (details in the README's "AI Integration (Cloud Model)" section)
* **Frontend:** JavaFX desktop app (single-window `BorderPane` with persistent sidebar navigation; Java `HttpClient` + Jackson).
* **Backend:** Java Spring Boot REST API running locally (`http://localhost:8080`).
* **Storage:** Local PostgreSQL. All data stays on the user's machine.
* **Security:** No real login (authentication removed from scope, Decision 5). The only secret is `GEMINI_API_KEY`, an environment variable on the backend machine.
* **AI Service (cloud):** Google Gemini Flash API (`gemini-3.6-flash`), the only cloud dependency, called from the backend only.

---

## 1. Development Strategy & MVP Scaffolding

The team operates on a **Scaffolding First / Local-First** execution philosophy:
1. Sprints 1 to 3 focus strictly on connecting the core end-to-end loop: Preference Intake → Backend Aggregation → Gemini Generation → Database Persistence → JavaFX Display → Borda Count Voting.
2. All components run locally on `localhost:8080` and local PostgreSQL, with seeded initial entities (`user_id = 1`, `trip_id = 1`) to eliminate blockers from uncompleted authentication or cloud services.
3. Authentication, cloud hosting, email dispatch, and supplementary AI modules are deferred to Sprints 4–7. At the Nov 9 scrum meeting, login/auth, Postgres cloud sync and travel mode (car/plane/train) were deferred, so each later sprint moved back one. Later, authentication, email invites and cloud hosting were removed from scope entirely (Decision 5 in `decisions-log.md`).

---

## 2. Feature Assessment Matrix

| Feature | Category | Target Sprint | Description |
| :--- | :--- | :---: | :--- |
| **Granular Preference Intake** | Must-Have (MVP) | Sprint 1 | Wake-up times, max radius, categorical budgets, and activity tags. |
| **Trip Context Aggregator** | Must-Have (MVP) | Sprint 1 | Consolidates user profiles and constraints into a single Gemini prompt payload. |
| **Gemini Itinerary Engine** | Must-Have (MVP) | Sprint 1 | Generates 3 options per time block (morning, afternoon, evening) with subgroup split logic. |
| **Itinerary Display** | Must-Have (MVP) | Sprint 1 | JavaFX UI displaying generated options with local filtering/sorting. |
| **Shared Trips** | Must-Have (MVP) | Sprint 3 | Multi-user support on a single `trip_id` with conflicting preference resolution. |
| **Democratic Voting (Borda Count)** | Must-Have (MVP) | Sprint 3 | Ranked-choice voting (1st=3pts, 2nd=2pts, 3rd=1pt) with cost-based tie breaking. |
| **JWT Authentication** | Removed from scope | n/a | User registration, login, BCrypt password hashing, and token sessions. |
| **Email Invitations & Join Codes** | Removed from scope | n/a | SMTP email delivery and alphanumeric join codes for inviting travel companions. |
| **Trip Briefing Module** | Shipped early | Sprint 3 | Secondary AI engine for destination packing lists, cultural customs, and souvenirs. |
| **Live Weather Integration** | Deferred Core | Sprint 5 | OpenWeatherMap API for weather-aware "Perfect Days" scheduling. |
| **UI Polish & Animations** | Deferred Polish | Sprint 6 | View transitions, toast error banners, and loading indicators. |
| **Cloud Hosting & Production DB** | Removed from scope | n/a | Supabase/Neon cloud PostgreSQL and containerized Spring Boot hosting, including Postgres cloud sync. |
| **Transit / Live Pricing / Calendar** | Nice-to-Have | Post-MVP | Google Maps transit routing, Skyscanner pricing, and `.ics` export. |

---

## 3. Product Backlog by Sprint

### Sprint 1: Connect Everything (Done)
* **Goal:** One user takes the quiz, answers save to PostgreSQL, Gemini generates options, the options save, and JavaFX displays them. No manual JSON files.
* **Dates:** Oct 27 to Nov 2, 2026 | **Points:** 32 pts

| ID | Task | Assignee | Priority | Pts | Acceptance Criteria / Technical Details |
| :--- | :--- | :--- | :---: | :---: | :--- |
| **MVP-00** | Data Shape Alignment | Ethan | P0 | 2 | Fix name, type and allowed-value mismatches so every file matches `schema.sql` (see the MVP-00 doc). `trip_context.json`, `itinerary_schema.json` and `GeminiTest.java` updated. Open decisions signed off and logged in `docs/decisions-log.md`. |
| **MVP-01** | Local PostgreSQL Setup | Lukas | P0 | 2 | `schema.sql` runs on a local Postgres. Seed a test user (id 1) and trip (id 1), since the quiz hardcodes both. |
| **MVP-02** | Save/Load Preferences API | George | P0 | 3 | `POST /api/trips/{id}/preferences` and a matching GET. Request body matches `PreferenceRequest.java` (snake_case). Datasource points at local Postgres. MVP routes open in Spring Security so the quiz doesn't get a 401. |
| **MVP-03** | Preference Persistence | Lukas | P0 | 3 | Upserts into `user_preferences` (one row per trip and user). Saved preferences survive a restart. |
| **MVP-04** | Trip Context Aggregator | Ethan | P0 | 3 | Backend service reads `trips` and `user_preferences` and builds one trip context JSON shaped like `trip_context.json`. |
| **MVP-05** | Gemini Service | Ethan | P0 | 5 | Move the Gemini call from `GeminiTest.java` into a Spring Boot service. Key from the `GEMINI_API_KEY` env variable, never committed. Runs the existing output checks and returns options or a clear error. |
| **MVP-06** | Generate & Load Options API | George | P0 | 3 | Generate route calls Ethan's Gemini service, saves the result and returns it. `GET /api/trips/{id}/options` returns saved options grouped by day and time block. Clear success/error JSON. |
| **MVP-07** | Save Gemini Options | Lukas | P0 | 3 | Flattens Gemini's day, block, subgroup tree into `itinerary_options` rows and assigns option IDs (agreed with George). Options survive a restart. |
| **MVP-08** | Quiz Inputs + Save/Load | Miles | P0 | 3 | All quiz fields filled and buttons wired so a user can click through. Save and Load hit Spring Boot. A failed save shows as a failure. |
| **MVP-09** | Generate + Options Display | Miles | P0 | 3 | Generate button triggers the backend. Real Gemini options display by day and time block. Sorting and filtering stay local. |
| **MVP-10** | README Rewrite | Ethan, Miles | P1 | 2 | README matches the MVP sprints, new point totals and full backlog. 1 pt each. |

---

### Sprint 2: Finish the End-to-End Flow (Done; planned: Shared Trips & Voting)
* **Planned Goal:** Two users join the same trip, save different preferences, generate group activity options, vote, and see the same winners.
* **What shipped:** The Sprint 1 carryover plus trip creation (MVP-11). One traveler can now plan a trip, take the quiz, generate a Gemini itinerary and reopen it later (merged to `main` in PR #6). The shared-trip and voting tasks moved to Sprint 3.
* **Dates:** Nov 3 to Nov 9, 2026 | **Points:** 3 pts new (MVP-11). Carryover points were counted in Sprint 1.

| ID | Task | Assignee | Priority | Pts | Status | Acceptance Criteria / What Shipped |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- |
| **MVP-01** | Local PostgreSQL Setup | Lukas | P0 | 2 (S1) | Done | `seed.sql` adds demo user 1. Schema and seed run on a local Postgres. |
| **MVP-02** | Save/Load Preferences API | George | P0 | 3 (S1) | Done | Save route checks the trip exists. `GET /api/trips/{id}/preferences?userId=` loads answers (`404` if none). Errors come back as JSON with a `message`. |
| **MVP-06** | Generate & Load Options API | George | P0 | 3 (S1) | Done | `POST /api/trips/{id}/itinerary` generates and saves. `GET /api/trips/{id}/itinerary` loads the saved itinerary. Uses `/itinerary` instead of `/options`. |
| **MVP-07** | Save Gemini Options | Lukas | P0 | 3 (S1) | Done | Gemini's tree is saved as `itinerary_options` rows and rebuilt on load. A database test checks the round trip. |
| **MVP-08** | Quiz Inputs + Save/Load | Miles | P0 | 3 (S1) | Done | Quiz saves and loads for the current trip. A failed save or load shows the server's error. |
| **MVP-09** | Generate + Options Display | Miles | P0 | 3 (S1) | Done | Itinerary screen with Generate and Regenerate. Options show by day and time block. |
| **MVP-10** | README Rewrite | Ethan, Miles | P1 | 2 (S1) | Done | README "Run it locally" section with setup, click path, API routes and gotchas. |
| **MVP-11** | Trip Setup Screen + Trips API | Ethan | P0 | 3 | Done | `POST /api/trips`, `GET /api/trips` and `GET /api/trips/{id}`. Plan a Trip screen creates a trip and starts the quiz. "Your trips" reopens an earlier trip. |
| **LOCAL-01** | JSON Storage | Lukas | P1 | TBD | Carried over | Lukas's JSON models are on `main` in `com.wudjabudja.storage` (`JsonTrip`, `JsonTripPreferences`, `JsonProjectData`). The real storage code isn't pushed yet. |
| **GRP-01** | Group-Aware Gemini | Ethan | P0 | 5 | Moved to Sprint 3 | See Sprint 3. |
| **GRP-02** | Trip Participation API | George | P0 | 3 | Moved to Sprint 3 | See Sprint 3. |
| **GRP-03** | Shared Trip UI | Miles | P0 | 3 | Moved to Sprint 3 | See Sprint 3. |
| **VOTE-01** | Voting UI | Miles | P0 | 5 | Moved to Sprint 3 | See Sprint 3. |
| **VOTE-02** | Submit Votes API | George | P0 | 3 | Moved to Sprint 3 | See Sprint 3. |
| **VOTE-03** | Vote Storage & Validation | Lukas | P0 | 3 | Moved to Sprint 3 | See Sprint 3. |
| **VOTE-04** | Tally & Tie-Breaker | Lukas | P0 | 3 | Moved to Sprint 3 | See Sprint 3. |

---

### Sprint 3: Group Trips & Voting (Done)
* **Goal:** Group trips and voting. Move from one traveler to a whole group.
* **What shipped:** Full multi-traveler group flow on one laptop against Spring Boot + local Postgres (add travelers by email, save per-traveler quizzes, group-aware Gemini with subgroup splits and auto-retry, ranked voting with duplicate validation, Borda Count winners with lowest-cost tie-breaker). Also shipped ahead of schedule: Trip Briefing (`BRIEF-01..03`) and the unified Compass UI redesign (`UI-02`).
* **Dates:** Nov 10 to Nov 23, 2026 | **Points:** 23 pts
* **Testing approach:** One login on one laptop. The trip creator adds travelers by email and enters each person's quiz answers and votes to simulate the group.
* **Storage:** Built against the current backend (Spring Boot + local Postgres). The JSON storage branch (`Local-JSON-Database-Facade`) is tracked in `LOCAL-01`.
* **Deferred:** Login/auth, Postgres cloud sync, travel mode (car/plane/train).

| ID | Task | Assignee | Priority | Pts | Status | Acceptance Criteria / What Shipped |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- |
| **GRP-01** | Group-Aware Gemini Prompt | Ethan | P0 | 3 | Done | `TripContextService` includes every traveler on the trip and their preferences (`TripContextServiceTest`). Plans for 2+ travelers with conflicting interests/budgets and subgroup splits. |
| **MVP-12** | Gemini Auto-Retry | Ethan | P1 | 2 | Done | `GeminiService` retries temporary errors (`429`, `500`, `502`, `503`, `504`) up to 3 tries before erroring; validation failures do not auto-retry (`GeminiServiceTest`). |
| **GRP-02** | Add Travelers API | George | P0 | 3 | Done | `POST /api/trips/{id}/participants` adds by email (creating `users` row if new, rejecting duplicates). `GET /api/trips/{id}/participants` lists travelers with `role` and `quiz_saved`. |
| **GRP-03** | Shared Trip Screen | Miles | P0 | 3 | Done | `TripsController` / `TripsView.fxml` show roster, invite-by-email form, per-traveler quiz switcher, and group activity options. |
| **VOTE-01** | Voting Screen | Miles | P0 | 3 | Done | `VotingController` / `VotingView.fxml` rank 1, 2, 3 per time block with traveler selector and live Borda winners banner. |
| **VOTE-02** | Submit Votes API | George | P0 | 3 | Done | `POST /api/trips/{id}/votes` saves rankings and returns winners; `GET /api/trips/{id}/votes` loads winners. Structured JSON error messages (`Sprint3ControllerTest`). |
| **VOTE-03** | Save Votes & Block Duplicates | Lukas | P0 | 2 | Done | Saves rankings to `votes`, blocks duplicate options/ranks per time block, and rejects non-participants (`VoteServiceTest`). |
| **VOTE-04** | Borda Tally & Tie-Breaker | Lukas | P0 | 3 | Done | Borda Count (`1st = 3`, `2nd = 2`, `3rd = 1`) per time block, lowest `estimated_cost_usd` tie-breaker, sets `is_final = true` (`VoteServiceTest`, `Sprint3GroupFlowDbTest`). |
| **LOCAL-01** | Push JSON Storage Code | Lukas | P1 | 1 | Done | Pushed to `Local-JSON-Database-Facade` branch for review while the app stays on Spring Boot + local PostgreSQL. |

---

### Sprint 4: Authentication & Group Coordination (Removed from Scope)
* **Status:** Removed. WudjaBudja is a local application whose only cloud piece is the AI model, so there are no accounts, invites or join codes (Decision 5 in `decisions-log.md`). Rows are kept for the record.

| ID | Task | Assignee | Pts | Reason Removed |
| :--- | :--- | :--- | :---: | :--- |
| **AUTH-01** | Register API | Lukas | 5 | No accounts in a local app |
| **AUTH-02** | Login API | Lukas | 5 | No accounts in a local app |
| **AUTH-03** | JavaFX Auth Manager | Ethan / Lukas | 3 | No accounts in a local app |
| **AUTH-04** | Login/Reg Views | Miles | 5 | No accounts in a local app |
| **TRIP-01** | Create Trip API (with `join_code`) | George | 3 | Trip creation shipped as MVP-11, no join codes needed |
| **TRIP-02** | Email Invite Engine | George | 5 | Group is entered on one machine |
| **TRIP-03** | Join Trip Flow | George | 3 | Group is entered on one machine |

---

### Sprint 5: Trip Briefing & Context Expansion (Partly Shipped)
* **Goal:** Expand AI capabilities beyond scheduling into comprehensive destination preparation and weather awareness.
* **Estimated Points:** 23 pts
* **Update:** BRIEF-01, BRIEF-02 and BRIEF-03 shipped early in Sprint 3. WEATHER-01 (a second cloud API, if added) and FINAL-01 are still planned.

| ID | Task | Assignee | Priority | Pts | Acceptance Criteria / Technical Details |
| :--- | :--- | :--- | :---: | :---: | :--- |
| **BRIEF-01** | Briefing AI Engine | Ethan | P1 | 5 | Secondary Gemini prompt generating customs, language phrases, packing lists, and souvenirs. |
| **BRIEF-02** | Briefing APIs | George | P1 | 3 | `GET /api/trips/{id}/briefing` serving structured JSON briefing. |
| **BRIEF-03** | Briefing UI Dashboard | Miles | P1 | 5 | JavaFX tab displaying cultural norms, facts, and categorized packing checklists. |
| **WEATHER-01** | Live Weather Integration | Ethan / George | P2 | 5 | OpenWeatherMap integration to align candidate activities with forecasts. |
| **FINAL-01** | Final Itinerary Presentation | Ethan | P1 | 5 | Chronological timeline rendering the consensus "Perfect Days" with budget breakdown. |

---

### Sprint 6: UI Polish & Resilience (Deferred)
* **Goal:** Elevate user experience with smooth navigation, error feedback, and retry resilience.
* **Estimated Points:** 18 pts

| ID | Task | Assignee | Priority | Pts | Acceptance Criteria / Technical Details |
| :--- | :--- | :--- | :---: | :---: | :--- |
| **AI-04** | LLM Error & Retry Handling | Lukas | P1 | 5 | Catches `JsonParseException` or malformed LLM outputs, auto-retries twice before erroring. |
| **UI-01** | Global Toast & Alert System | Miles | P1 | 5 | Non-blocking alert banners for network failures, validation errors, and async progress. |
| **UI-02** | Responsive Layout & Theming | Miles | P2 | 5 | CSS clean-up, responsive window resizing, and consistent spacing across all views. |
| **API-ERR** | API Error Handling Polish | George | P1 | 3 | Consistent RFC 7807 error responses across all controllers. |
| **PKG-01** | Executable `.jar` Build | Miles | P1 | TBD | Package the app as an executable `.jar` so it runs without Maven. |

---

### Sprint 7+: Production Deployment & Extended Epics (Deferred)
* ~~**Cloud Database:** Migrate local PostgreSQL to Supabase or Neon.~~ Removed from scope (Decision 5).
* ~~**Containerization:** Docker container setup for Spring Boot backend.~~ Removed from scope (Decision 5).
* **Calendar Sync (.ics):** Downloadable calendar files for winning itineraries.
* **Expense Tracker:** Post-trip cost splitting and debt calculation.
