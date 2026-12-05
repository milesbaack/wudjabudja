# WudjaBudja — Product Backlog & Team Specification

**Project Purpose:** A unified, AI-powered travel planning tool designed to optimize group trips based on combined interests and budgets, eliminating the stress of designated "group planners."

**Architecture Style: Local Application with Cloud AI Model Integration**

WudjaBudja runs entirely on the user's computer. The only part of the system that lives in the cloud is the AI model (Google Gemini). There is no hosted server, no cloud database, no login accounts, and no peer-to-peer syncing.

* **Frontend:** JavaFX desktop app (single-window `BorderPane` with persistent sidebar navigation, Java `HttpClient` + Jackson).
* **Backend:** Java Spring Boot REST API running locally on the same machine (`http://localhost:8080`).
* **Storage:** Local PostgreSQL database (`Code/database/schema.sql`). All data stays on the user's machine. Lukas's JSON file storage is on the `Local-JSON-Database-Facade` branch for review (LOCAL-01).
* **Packaging:** Today the backend and frontend are two Maven projects started from source (see [Run it locally](#run-it-locally-mac)). Packaging them as an executable `.jar` is planned (PKG-01).
* **Security:** No real login. Authentication was removed from scope (see Decision 5 in [`docs/decisions-log.md`](docs/decisions-log.md)), so the opening screen accepts any email and password. The only secret is the Gemini API key, which lives in an environment variable on the machine running the backend.
* **AI Service (cloud):** Google Gemini Flash (`gemini-3.6-flash`) called over HTTPS from the backend only. See [AI Integration (Cloud Model)](#ai-integration-cloud-model).

---

## AI Integration (Cloud Model)

WudjaBudja's planning engine is a cloud-hosted large language model. Everything else in the app runs locally, so this section documents the one place the app depends on an outside service.

### Why a cloud model

* Planning a group trip means balancing several travelers' budgets, wake times, travel radius and interests at once. A general-purpose LLM can reason over all of that and produce a full itinerary, which would take a huge rules engine to do by hand.
* Running a model that size locally isn't realistic on a student laptop. Calling a hosted model keeps the app light and lets us swap models with one setting.
* Gemini supports **structured output**: we hand it a JSON schema and it answers in exactly that shape, so the backend can parse and check the answer like any other API response.

### Integration architecture

```
JavaFX app ──HTTP──▶ Spring Boot (localhost) ──HTTPS──▶ Google Gemini API (cloud)
                         │
                         ├─ TripContextService  builds the trip context JSON from storage
                         ├─ GeminiService       sends it, retries, parses, validates
                         └─ Local PostgreSQL    saves validated itineraries / briefings
```

| Piece | Where | What it does |
| :--- | :--- | :--- |
| `TripContextService` | `Code/backend/.../service` | Combines the trip and every traveler's quiz answers into one trip context JSON (shape: `Code/ai-pipeline/samples/trip_context.json`). |
| `GeminiService` | `Code/backend/.../service` | The only class that talks to the cloud. Sends the request, handles retries, parses and validates the answer. |
| System prompts | `Code/backend/src/main/resources/ai/*_system.txt` | Instructions for the Itinerary Engine and the Trip Briefing. |
| Output schemas | `Code/backend/src/main/resources/ai/*_schema.json` | The JSON shape Gemini must return. |
| Test harness | `Code/ai-pipeline/GeminiTest.java` | Standalone runner for trying prompts without starting the backend. |

The JavaFX app never calls Gemini directly and never holds the API key.

### Two AI features

1. **Itinerary Engine** (`POST /api/trips/{id}/itinerary`): 3 options per morning, afternoon and evening block for each day, splitting the group into subgroups when interests or budgets conflict (max one split block per day). Results feed Borda Count voting.
2. **Trip Briefing** (`POST /api/trips/{id}/briefing`): cultural customs, local phrases, packing list, historical facts, season/crowd advisory, and a personalized souvenir idea per traveler.

### Request flow

1. User clicks **Generate Group Options** (or **Generate Trip Briefing**).
2. `TripContextService` builds the trip context JSON from local storage.
3. `GeminiService` sends one HTTPS request to the Gemini Interactions API with the system prompt, the trip context as input, and the output schema (`response_format`, `application/json`).
4. Gemini returns JSON in that schema.
5. The backend runs checks the schema can't enforce (below). Pass: the result is saved locally and returned to the UI. Fail: the UI shows exactly which rule failed and the user can click **Regenerate**.

### What data leaves the machine

Only the trip context is sent to Google:

* Trip: internal numeric trip ID, destination, start/end dates, number of days, trip type, total budget
* Per traveler: an internal numeric ID and role, wake time, travel experience level, max travel radius, budget by category, spending cap per time block (`per_block_cap_usd`), and interests

Not sent: names, email addresses, or any credentials. Travelers show up to the model only as numeric IDs.

### Validating the model's answer

AI output is treated as untrusted until it passes these checks in `GeminiService` (`checkItinerary` and `checkBriefing`):

* Itinerary has exactly the trip's number of days, with the correct dates in order
* Every traveler is in exactly one subgroup per time block, and no unknown travelers appear
* No activity costs more than the lowest spending cap in its subgroup
* Every activity has a valid start time no earlier than the subgroup's latest wake time + 1 hour
* At most one split (subgroup) block per day
* Briefing has customs, phrases, a packing list, facts and a season advisory, and a souvenir for every traveler

### Reliability and failure handling

| Situation | Behavior |
| :--- | :--- |
| Temporary cloud error (`429`, `500`, `502`, `503`, `504`) or network error | Auto-retry up to **3 tries**, 2 seconds apart (MVP-12). |
| Request takes too long | 3-minute timeout, then a clear error. |
| Answer isn't valid JSON or fails a check | No auto-retry. Error lists the failed rule(s); user clicks **Regenerate**. |
| API key missing | `GEMINI_API_KEY is not set on the backend`. The rest of the app still runs. |
| No internet | Saved trips, quiz answers, itineraries, votes and briefings all still work. Only generating new itineraries/briefings is unavailable. |

### Configuration and API key handling

| Setting | How | Default |
| :--- | :--- | :--- |
| `GEMINI_API_KEY` | Environment variable on the machine running the backend | none (required for AI features) |
| `GEMINI_MODEL` | Optional environment variable | `gemini-3.6-flash` |

* The key is read when a call is made, not at startup, so teammates without a key can still run everything else.
* Never commit the key or paste it in any doc. This repo is public.
* We use the free tier. Heavier models (3.7, 3.8) kept hitting quota limits, which is why Flash is the default (Decision 3 in `docs/decisions-log.md`).

### Known limitations

* Output can vary between runs for the same trip; validation keeps it within the rules but not identical.
* Prices and opening hours come from the model, not a live source, so they are estimates.
* Free-tier rate limits can cause `429`s during heavy testing (auto-retry covers short bursts).
* The Trip Briefing fills in default preferences for travelers who haven't taken the quiz yet, so it can run before the whole group is done. The Itinerary Engine instead requires every traveler's quiz.

---

## Run it locally (Mac)

The Final Sprint flow: first-time **How It Works** tutorial + **Gemini API Key** setup (no sign-in required) → **Plan a Trip** (destination, dates, trip type, budget) → **Shared Trip** (add travelers by email & fill out each traveler's preferences quiz on one laptop) → **Generate Group Options** → **Group Voting** (Borda Count ranked-choice voting with lowest-cost tie-breaker) → **Trip Briefing**.

### Quick Start: All-in-One Standalone JAR (No Postgres Required)

Build one self-contained executable JAR that bundles the JavaFX UI, embedded Spring Boot backend, and a persistent local H2 database (`~/.wudjabudja/data/`):

```sh
# Build the all-in-one JAR (from the repo root)
mvn -f Code/pom.xml package -Dtest=StandaloneBackendH2Test -Dsurefire.failIfNoSpecifiedTests=false

# Run the entire app with a single command (Java 17+ required)
java -jar Code/standalone/target/WudjaBudja.jar
```

On first launch, follow the 4-page **How It Works** tour and paste your [Google AI Studio Gemini API key](https://aistudio.google.com/apikey) on Page 4 (saved locally in `~/.wudjabudja/settings.properties` and editable anytime via **Gemini API Key** in the sidebar). Pass `-Dwudjabudja.showWelcome=true` to replay the first-time tutorial on launch.

---

### Developer Mode (PostgreSQL + Separate Backend & Frontend)

If you prefer running against local PostgreSQL with separate backend and frontend processes:

### Prerequisites

| Tool | Install | Check |
| :--- | :--- | :--- |
| Homebrew | [brew.sh](https://brew.sh) | `brew --version` |
| JDK 17 or newer | `brew install --cask temurin` | `java -version` |
| Maven (frontend only, the backend has its own wrapper) | `brew install maven` | `mvn -v` |
| PostgreSQL | Option A or B below | `psql --version` |
| Gemini API key | [Google AI Studio](https://aistudio.google.com/apikey) | |

**Postgres option A: Homebrew.** User is your Mac username, no password.
```sh
brew install postgresql@17
brew services start postgresql@17
# postgresql@17 is "keg-only", so its tools aren't on your PATH yet:
echo 'export PATH="$(brew --prefix postgresql@17)/bin:$PATH"' >> ~/.zshrc
```
Then open a new terminal tab.

**Postgres option B: EDB installer** (from postgresql.org). User is `postgres`, with the password you picked during install. Add this to `~/.zshrc` (change `18` to your version), then open a new tab:
```sh
export PATH="/Library/PostgreSQL/18/bin:$PATH"
export PGHOST=localhost
export PGUSER=postgres
```
To skip the password prompt, put `localhost:5432:*:postgres:YOUR_PASSWORD` in `~/.pgpass` and run `chmod 600 ~/.pgpass`.

Only run one Postgres server at a time. Both want port 5432.

### One-time database setup (from the repo root)
```sh
createdb wudjabudja
psql -d wudjabudja -f Code/database/schema.sql   # the 6 tables
psql -d wudjabudja -f Code/database/seed.sql     # demo user 1 (safe to run again)
psql -d wudjabudja -c "SELECT id, email FROM users;"   # expect: 1 | demo@wudjabudja.local
```
To start over from empty: `dropdb wudjabudja`, then run the three commands again. This deletes every trip.

### Point the backend at your database
Create `Code/backend/src/main/resources/application-local.properties`. Spring loads it automatically, and it is gitignored so your password never gets committed.
```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/wudjabudja
spring.datasource.username=YOUR_MAC_USERNAME
spring.datasource.password=
```
- Option A (Homebrew): your Mac username (`whoami`), password left blank.
- Option B (EDB): username `postgres`, password the one you picked.

Don't put comments at the end of these lines. In a `.properties` file they become part of the value. Double-check it's ignored with `git check-ignore -v Code/backend/src/main/resources/application-local.properties`, which should print a match.

### Gemini key
Add `export GEMINI_API_KEY="your-key"` to `~/.zshrc` and open a new terminal tab. Never put the key in a file inside the repo (the repo is public), and never in the JavaFX app. Only the backend uses it.

### Run it (two terminal tabs)

**Tab 1, backend** (wait for `Started WudjabudjaBackendApplication`):
```sh
cd Code/backend
echo ${GEMINI_API_KEY:+key is set}   # should print "key is set"
sh mvnw spring-boot:run
```

**Tab 2, frontend:**
```sh
cd Code/frontend
mvn javafx:run
```

### Click path
1. The opening screen is a placeholder: type any email and password (there are no accounts, see Decision 5 in `docs/decisions-log.md`). You land on **Plan a Trip**.
2. Enter a destination, start and end dates (1 to 7 days), trip type and total budget. Click **Create Trip & Start Quiz**.
3. Answer the 6 quiz steps for the trip creator, then click **Save & Continue** on the review step.
4. On **Shared Trip**, invite additional travelers by email and click **Take / Edit Quiz** next to each traveler to enter their preferences on one laptop.
5. Click **Generate Group Options** (or go to **Itinerary**). Gemini plans 3 options per morning, afternoon and evening — splitting into subgroups when travelers' interests or budgets conflict, and auto-retrying temporary 429/5xx errors up to 3 times.
6. On **Group Voting**, pick each traveler in the **Voting as** dropdown, rank `1st / 2nd / 3rd` per time block, and click **Submit Votes**. The **Winning Group Itinerary** banner updates live using Borda Count (`1st = 3`, `2nd = 2`, `3rd = 1`) with ties broken by lowest cost.
7. Optionally open **Trip Briefing** and click **Generate Trip Briefing** for cultural customs, local phrases, personalized souvenirs, and an interactive packing checklist. **Plan a Trip → Your trips → Open** reopens any saved trip.

### API routes (for curl or debugging)

| Route | What it does |
| :--- | :--- |
| `POST /api/trips` | Create a trip: `destination`, `start_date`, `end_date`, `trip_type`, `total_budget`, optional `title`. Returns `201` with its `id`. |
| `GET /api/trips` / `GET /api/trips/{id}` | List user 1's trips / get one trip |
| `POST /api/trips/{id}/preferences` | Save (upsert) quiz answers |
| `GET /api/trips/{id}/preferences?userId=1` | Load quiz answers (`404` if none) |
| `POST /api/trips/{id}/itinerary` | Call Gemini, replace the saved itinerary, return it (slow) |
| `GET /api/trips/{id}/itinerary` | Saved itinerary with each option's database `id` (`404` if none yet) |
| `POST /api/trips/{id}/participants` | Add a traveler by `email` (and optional `full_name`) as a `member`, creating the `users` row if new |
| `GET /api/trips/{id}/participants` | List travelers on the trip with their `role` and `quiz_saved` flag |
| `POST /api/trips/{id}/votes` | Save one traveler's Borda rankings (`1st = 3`, `2nd = 2`, `3rd = 1`), tally winners (ties go to lowest cost), mark `is_final = true` |
| `GET /api/trips/{id}/votes` | Return each time block's Borda Count winning option |
| `POST /api/trips/{id}/briefing` | Call Gemini to generate cultural customs, local phrases, packing list, facts, crowd advisory and souvenirs; save to `trips.briefing_data` |
| `GET /api/trips/{id}/briefing` | Saved trip briefing from `trips.briefing_data` (`404` if none yet) |

`trip_type` is one of `guys_trip`, `girls_trip`, `friends_trip`, `couples_trip`, `family_trip`, `solo_trip`. Errors always come back as JSON with a `message`.

### Gotchas
- **Use `sh mvnw`, not `./mvnw`.** The wrapper isn't marked executable in git (or run `chmod +x mvnw` once).
- **The key has to be in the same terminal that starts the backend.** If you exported it in another tab, or added it to `~/.zshrc` without opening a new tab, Generate fails with `GEMINI_API_KEY is not set on the backend`.
- **`contextLoads`, `ItineraryStoreDbTest` and `Sprint3GroupFlowDbTest` need the database** (schema + seed loaded). The rest run without it: `sh mvnw test -Dtest='TripContextTest,GeminiServiceTest,TripServiceTest,ItineraryStoreTest,ParticipantServiceTest,TripContextServiceTest,VoteServiceTest,Sprint3ControllerTest'`.
- **Old routes still answering after a pull?** Run `sh mvnw clean` once. Classes deleted from the source stay in `target/` until you clean.
- **`Demo user 1 is missing`** means `seed.sql` wasn't loaded.
- **Gemini answers are checked** (dates, wake time + 1 hour, per-activity cap, everyone in exactly one subgroup). If one fails you'll see the exact rule in red. Click **Regenerate**. Very low per-activity caps fail more often.

---

## MVP Approach & Philosophy (Sprints 1 to 3)

**Scaffolding first.** Everything runs locally (local PostgreSQL, local Spring Boot), and we connect the pieces we already built in the most minimal way possible, then expand from there. Secondary nice-to-have features move to later sprints. Authentication, email invites and hosted infrastructure were later removed from scope entirely (see [Roadmap](#5-roadmap-after-the-architecture-change)).

*Story points are proposed and get confirmed at lab.*

---

## 1. Team Point Distribution (Sprints 1 to 3)

| Team Member | Role | Sprint 1 | Sprint 2 | Sprint 3 | Total | Core Responsibilities |
| :--- | :--- | :---: | :---: | :---: | :---: | :--- |
| **Ethan** | AI Integrator | 11 | 3 | 5 | **19** | Data shape alignment (MVP-00), trip context aggregator, Gemini service in Spring Boot, group-aware Gemini, Gemini auto-retry. |
| **Miles** | UI & Data Architect | 7 | 0 | 6 | **13** | Quiz inputs and Save/Load/Generate actions, options display, shared trip screen, voting screen. |
| **Lukas** | Storage & Algorithms | 8 | 0 | 6 | **14** | Local PostgreSQL, saving preferences and Gemini options, vote storage, Borda Count tally, JSON storage. |
| **George** | Backend API Plumber | 6 | 0 | 6 | **12** | Spring Boot routes connecting the frontend, database and Gemini service, add-traveler and voting routes. |
| **Total** | | **32** | **3** | **23** | **58** | |

*Sprint 2's only new points are MVP-11 (Ethan, 3 pts). The Sprint 1 carryover finished in Sprint 2 stays counted in Sprint 1 under the original owners.*

---

## 2. Feature Assessment

### Must-Have Features (MVP Sprints 1 to 3)
* **Granular Preference Intake & Quiz:** Users input wake-up time, travel experience, max travel radius, categorical budget breakdowns, and activity interests.
* **Database Persistence:** Local PostgreSQL storage for users, trips, participants, preferences, itinerary options, and votes.
* **Trip Context Aggregator:** Backend engine consolidating multiple participants' constraints into structured JSON for Gemini.
* **LLM Itinerary Engine:** Gemini generates daily activity options (morning, afternoon, evening) adhering to budget caps, radius, and wake times.
* **Options Display:** JavaFX interface displaying real generated options grouped by day and time block with local sorting/filtering.
* **Shared Trips:** Multiple users joined to the same trip with divergent preferences and subgroup split support.
* **Borda Count Voting & Tie-Breaker:** Ranked-choice voting (1st = 3 pts, 2nd = 2 pts, 3rd = 1 pt) with deterministic tie-breaking on lowest `estimated_cost_usd`.
* **Trip Briefing (shipped early in Sprint 3):** Secondary Gemini engine generating destination customs, language phrases, packing lists, facts, a season advisory, and souvenirs.

### Deferred to Later Sprints (Sprints 4 to 6)
* **Travel Mode:** How the group gets there (car, plane or train). Deferred at the Nov 9 scrum meeting.
* **Weather-Aware "Perfect Days":** Live weather forecast integration into final itinerary presentations.
* **UI Polish & Animations:** Visual feedback polish, transition animations, and error handling toasts.

### Removed from Scope (Local App + Cloud AI Model)
* **Secure Authentication & JWT**, **Trip Invitations** (email + join codes), and **Cloud Database & Hosting** were dropped when WudjaBudja became a local application whose only cloud piece is the AI model. See [Roadmap](#5-roadmap-after-the-architecture-change).

### Nice-to-Have Features (Future Iterations / High Risk)
* **Public Transit Routing:** Step-by-step transit navigation via Google Maps API.
* **Currency Translator:** Live exchange rate API integration.
* **Live Event Discovery:** Concert, festival, and sports event integration (Ticketmaster / SeatGeek API).
* **Live Travel Advisories:** Government safety advisory API feeds.
* **Calendar Sync:** One-click `.ics` itinerary export.
* **Expense Tracker:** Splitwise-style group ledger for post-trip expense reconciliation.

---

## 3. Checkpoints & Milestones

| Date | Checkpoint | Target Outcome |
| :--- | :--- | :--- |
| **Oct 28** | Data shape decisions signed off at lab | Data contract alignment between schema, DTOs, and AI schemas logged in `docs/decisions-log.md`. |
| **Oct 27 – Oct 30** | Backend & AI Connection | JSON formats agreed, local database and Spring Boot API connected, Gemini tested through backend service. |
| **Nov 2** | **Demo: Single-User Flow End-to-End** | One user takes quiz, answers persist to PostgreSQL, Gemini generates options, options persist, and JavaFX displays them. |
| **Nov 3 – Nov 9** | Finish the End-to-End Flow | Sprint 1 carryover finished and Trip Setup (MVP-11) added: plan a trip, take the quiz, generate and reopen a Gemini itinerary. |
| **Nov 9** | Scrum meeting: Sprint 3 planned | Shared trips and voting moved to Sprint 3. Login/auth, Postgres cloud sync and travel mode deferred. |
| **Nov 23** | **Demo: A Group Trip on One Laptop** | The trip creator adds travelers by email, enters everyone's quiz answers and votes, and every traveler sees the same winners. |

---

## 4. Product Backlog: MVP Sprints

### Sprint 1: Connect Everything
* **Duration:** Oct 27 to Nov 2, 2026
* **Sprint Goal:** One user takes the quiz, answers save to PostgreSQL, Gemini generates options, the options save, and JavaFX displays them. No manual JSON files.
* **Total Points:** 32 pts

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

### Sprint 2: Finish the End-to-End Flow (planned: Shared Trips & Voting)
* **Duration:** Nov 3 to Nov 9, 2026
* **Planned Goal:** Two users join the same trip, save different preferences, generate group activity options, vote, and see the same winners.
* **What shipped:** The Sprint 1 carryover plus trip creation (MVP-11). One traveler can now plan a trip, take the quiz, generate a Gemini itinerary and reopen it later (merged to `main` in PR #6). The shared-trip and voting tasks moved to Sprint 3.
* **Total Points:** 3 pts new (MVP-11). Carryover points were counted in Sprint 1.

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
* **Duration:** Nov 10 to Nov 23, 2026
* **Sprint Goal:** Group trips and voting. Move from one traveler to a whole group.
* **What shipped:** Full multi-traveler group flow running locally on one laptop against Spring Boot + local Postgres (`GRP-01..03`, `MVP-12`, `VOTE-01..04`, plus `LOCAL-01` review branch). Also shipped ahead of schedule: the unified Compass UI redesign (`docs/UI_DESIGN_LANGUAGE.md`) and the live Trip Briefing engine (`POST`/`GET /api/trips/{id}/briefing`).
* **Total Points:** 23 pts (Cumulative Sprints 1–3: 58 pts)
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

## 5. Roadmap After the Architecture Change

Login, invitations and cloud hosting are **out of scope**: the app is a local application whose only cloud piece is the AI model (Decision 5 in [`docs/decisions-log.md`](docs/decisions-log.md)). Original tasks are kept below with their owners and original estimates for the record.

### Removed from scope
| ID | Task | Owner | Pts | Reason |
| :--- | :--- | :--- | :---: | :--- |
| AUTH-01 | Register with BCrypt | Lukas | 5 | No accounts in a local app |
| AUTH-02 | Login + 24-hour JWT | Lukas | 5 | No accounts in a local app |
| AUTH-03 | JavaFX `AuthManager` session tokens | Ethan / Lukas | 3 | No accounts in a local app |
| AUTH-04 | Login/registration views | Miles | 5 | No accounts in a local app |
| TRIP-02 | Email invite dispatch | George | 5 | Group is entered on one machine |
| TRIP-03 | Join trip via code | George | 3 | Group is entered on one machine |
| DEPLOY-01 | Cloud DB + backend hosting | Lukas / George | 6 | Backend and storage stay local |

### Still planned
| ID | Task | Owner | Pts | Status |
| :--- | :--- | :--- | :---: | :--- |
| BRIEF-01 | Trip Briefing Gemini engine | Ethan | 5 | Shipped early in Sprint 3 |
| BRIEF-02 | Briefing endpoint | George | 3 | Shipped early in Sprint 3 |
| BRIEF-03 | Trip Briefing tab | Miles | 5 | Shipped early in Sprint 3 |
| WEATHER-01 | Weather API + "Perfect Days" | Ethan / George | 5 | Planned (second cloud API, if added) |
| UI-POLISH | Styling, error banners, loading states | Miles | 8 | Planned |
| PKG-01 | Executable `.jar` build | Miles | TBD | Planned |

---

## 6. Open Questions & Architectural Decisions

* **Database Save Layer Ownership:** Who owns saving to the database? The sprint plan and the Oct 27 meeting put Lukas on storage with George exposing the routes. The MVP-00 doc lists George on the save layer. This backlog follows the sprint plan (Lukas on storage, George on API controllers) until confirmed at lab.
* **Decisions Log:** Full tracking of schema types, allowed values, and API contracts is maintained in [`docs/decisions-log.md`](docs/decisions-log.md).
* **Full Backlog Details:** Dedicated sprint and product backlogs are documented in [`docs/SPRINT_BACKLOG.md`](docs/SPRINT_BACKLOG.md) and [`docs/PRODUCT_BACKLOG.md`](docs/PRODUCT_BACKLOG.md).

---

## 7. Detailed User Stories & Estimations

### User Story 1: Granular Preference Intake & Options Generation (Sprint 1 MVP)
**As a traveler**, I want to fill out my travel quiz (wake-up time, radius, budget, and activity interests) and submit it, **so that** my preferences persist to the database and Gemini immediately generates customized daily options.

**Acceptance Criteria:**
* JavaFX quiz form submits valid JSON adhering to `PreferenceRequest.java`.
* Spring Boot API receives payload and upserts one row per trip and user into `user_preferences`.
* Gemini service consumes aggregated trip context and returns 3 candidate options per time block.
* Generated options persist to `itinerary_options` and render in the JavaFX dashboard.

### User Story 2: Democratic Group Voting via Borda Count (Sprint 3 MVP)
**As a participant in a shared trip**, I want to rank my top 3 choices for each time block and view the winning consensus, **so that** our group resolves conflicting preferences equitably without manual debates.

**Acceptance Criteria:**
* Two or more travelers are on the same `trip_id` with differing preferences (for now the trip creator enters everyone's answers on one laptop).
* JavaFX displays a Rank 1, 2, 3 voting interface for morning, afternoon, and evening blocks.
* Backend tallies votes using Borda Count (1st = 3 pts, 2nd = 2 pts, 3rd = 1 pt).
* The highest total wins, so the group gets the least-unfavorable option. Ties go to the cheaper option (lowest `estimated_cost_usd`).
* Every traveler sees the exact same winning itinerary.
