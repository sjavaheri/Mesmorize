# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

Mesmorize is an app for tracking memorized items (songs, prayers, quotes), organizing them by theme/source, and recommending what to practice next. More docs live in the GitHub wiki (https://github.com/sjavaheri/Mesmorize/wiki).

The repo has three parts:
- `backend/`: Spring Boot 4 (Java 25, Gradle 9) REST API backed by PostgreSQL. This is where almost all real work lives.
- `frontend/`: Angular 14 + Angular Material. (The README says React, but the code is Angular.) It is still mostly course-template scaffolding; `services/communication.service.ts` holds the start of the backend integration (login, token verification).
- `common/`: TypeScript interfaces shared with the frontend via the `@common/*` path alias. Interfaces and constants only, no logic.

## Contribution conventions

[CONTRIBUTING.md](CONTRIBUTING.md) is the source of truth for branch names, commit messages, PR titles, review and merge policy, and Java/TypeScript style. Follow it. When applying it:

- **Issue IDs**: branches, commits and PR titles all need an `MZ-<issue>`, which is the GitHub issue number (issue #42 is `MZ-42`). If the user hasn't named the issue for feature or fix work, ask; never guess a number. `MZ-0` is only for architecture work not tied to an issue (build, CI, tooling, refactoring).
- **Branches**: start new work on a new `type/MZ-<issue>_description` branch from the latest `origin/main`. Never commit to `main`.
- **Types**: use one type per branch and PR, from the table in CONTRIBUTING.md. If the work spans several types, use the type of the main change, or suggest splitting it.
- **PRs**: they are squash-merged, so the PR title (`type: description [MZ-<issue>]`) becomes the commit on `main`. Fill in `.github/pull_request_template.md`, with `Closes #<issue number>` unless it's `MZ-0` work. Never approve or merge a PR: a reviewer approves it and the author merges it.
- **Before calling backend work done**: start the database (`docker compose up -d`) and run `./gradlew test` from `backend/`. If they can't run, say so.
- **Style scope**: apply the Java and TypeScript rules to code you add or change. Don't restyle or refactor unrelated code in the same change; suggest a separate `style:` or `refactor:` PR instead.
- **Formatting**: Spotless isn't in the build yet. Format Java by hand to Palantir Java Format (4-space indent, 120-character lines).
- **Test names**: new test classes use the `<ClassUnderTest>Tests` suffix, even though the older service tests are named `Test*Service`.
- **Frontend**: the Angular app is legacy and will be replaced by React + TypeScript. Don't add features to it unless asked.

## Commands

### Backend (run from `backend/`)

Requires JDK 25 and a Docker runtime. Postgres runs from `backend/compose.yaml` (database `mesmorize`, user `postgres` / password `password`, port 5432, matching CI). First copy the config, which is gitignored:

```bash
cp src/main/resources/application.properties.example src/main/resources/application.properties
```

`bootRun` starts the compose database itself (`spring-boot-docker-compose`, a `developmentOnly` dependency) and leaves it running (`lifecycle-management=start-only`):

```bash
./gradlew bootRun
```

Tests don't start compose (Spring Boot skips it in tests), so start the database before running them:

```bash
docker compose up -d
```

```bash
./gradlew test
```

To run against your own Postgres instead, set `spring.docker.compose.enabled=false` in `application.properties`.

```bash
./gradlew test --tests ca.montreal.mesmorize.service.TestItemService
```

```bash
./gradlew test --tests 'ca.montreal.mesmorize.service.TestItemService.testCreateValidItem'
```

```bash
./gradlew build
```

Swagger UI is at `http://localhost:8080/swagger-ui.html` (only `/api/**` paths are documented). Use the "Authorize" button with a token from `POST /api/login`.

The only Gradle wrapper is in `backend/`. From the repo root, run `./backend/gradlew test`: Gradle picks up the root `settings.gradle` (which includes `:backend`) and the root `build.gradle` (a Heroku-style `stage` task). This is what CI does. CI (`.github/workflows/main.yml`) runs `test` then `build` against a Postgres service container on pushes/PRs to `main` and `dev`.

Only the `service/` tests run without a database (`./gradlew test --tests 'ca.montreal.mesmorize.service.*'`). Test order is randomized at both method and class level (configured in `backend/build.gradle`), so tests must not depend on each other.

### Frontend (run from `frontend/`)

```bash
npm install
```

```bash
npm start
```

```bash
npm test
```

```bash
npm run lint
```

Note: `.eslintrc.json` extends `../.eslintrc.json` and `npm run format` uses `../.prettierrc.yaml`; neither file exists in the repo, so lint/format may fail until they are added.

## Backend architecture

Package root: `ca.montreal.mesmorize`. Layering is `controller` → `service` → `dao` (Spring Data JPA repositories) → `model` (JPA entities), with `dto` for API payloads. Controllers carry springdoc annotations (`@Tag`, `@Operation`, `@ApiResponse`); keep them updated when changing endpoints.

**Domain model**: `Account` owns `Item`s and `Theme`s. An `Item` (type `Song`/`Quote`/`Prayer`, plus `language` and `chords`) has many-to-many `Theme`s, an optional `Source` (book/author), and one-to-many `PracticeSession`s (owned by `PracticeSession.item`). Entity IDs are UUID strings (`GenerationType.UUID`). The schema is generated by Hibernate (`ddl-auto=update` in the example config); there are no migrations.

**Default themes**: themes owned by the system account (`Account.SYSTEM_USERNAME`, `server@local.com`) are "default" themes visible to every user. Use the constant, not the literal. An item can only use the user's own themes and the default themes.

**Bootstrap data**: `configuration/DataSeeder` (every profile) creates the system account and the default themes, and resets the system account's password at each startup to `mesmorize.system-account.password` or, if that is blank, a random one. `configuration/DevDataSeeder` (`dev` profile only) creates `dev@local.com` with `mesmorize.dev-account.password` and its "Unity" theme. The example config turns on the `dev` profile. Never commit real credentials.

**Recommendation**: `ItemService.recommendItem` filters the user's items, sorts by `dateLastRevised`, takes a pool of the oldest items (pool size grows with the item count), and picks one at random. `practiceItem` (`PUT /api/item/recommend`) bumps `dateLastRevised` and `secretTimesPracticed`.

**Auth flow** (`configuration/SecurityConfiguration`, Spring Security lambda DSL):
1. Every endpoint requires authentication except Swagger UI / `/v3/api-docs` and signup (`POST /api/account`).
2. Client `POST /api/login` with HTTP Basic credentials. `AccountService` (the `UserDetailsService`) loads the `Account`, wrapped in `model/SecurityUser`. `GET /api/login` verifies a token and returns the account.
3. `LoginService` issues a JWT (7-day expiry) whose `sub` is the username and whose `grantedAuthorities` claim lists the account's `Authority` values (`Admin`, `User`, `Server`).
4. Later requests send `Authorization: Bearer <jwt>`. `AuthenticationConverter` maps the `grantedAuthorities` claim back to Spring authorities.
5. Endpoints declare `@PreAuthorize("hasAuthority('User')")` etc. (authorities, not roles: no `ROLE_` prefix). `@EnableMethodSecurity` enforces them.
6. Controllers get the current user via `SecurityContextHolder.getContext().getAuthentication().getName()` rather than taking a username parameter.

The RSA key pair comes from `mesmorize.jwt.public-key` / `mesmorize.jwt.private-key` (env `MESMORIZE_JWT_PUBLIC_KEY` / `MESMORIZE_JWT_PRIVATE_KEY`: PEM text or a `file:` location, private key in PKCS#8). If neither is set, a pair is generated at startup with a warning, and every restart invalidates all issued tokens. CORS allows `localhost:3000` and `localhost:8080`.

`DemoController` (`/demo`, hidden from Swagger) is a teaching example of these auth patterns, not a real feature.

**Error handling**: throw `GlobalException(HttpStatus, message)` from services/controllers; `GlobalExceptionHandler` turns it into a response with that status and the message as the body. Services do input validation and throw `BAD_REQUEST` this way.

**Shared helpers**:
- `util/DatabaseUtil` holds `createAndSave*` factories for every entity plus `clearDatabase()`. Services use it to persist new entities, and tests use it for fixtures. `createAndSaveAccount` encodes the password itself and always grants only `Authority.User`, so pass it a raw password.
- `util/DtoUtil` and DTO constructors taking an entity (`ItemDto(Item)`, `ThemeDto(Theme)`, `AccountDto(Account)`, `SourceDto.from(Source)`) convert entities to DTOs. Request bodies use separate DTOs (`ItemRequestDto`, `FilterDto`). No DTO holds an entity, and `AccountDto.password` is write-only.
- Jackson 3 rejects a missing value for a primitive field when a DTO is built through its constructor, so optional request fields must be wrapper types (`Boolean`, not `boolean`).

## Backend testing conventions

- **Service tests** (`src/test/.../service/Test*Service.java`): pure unit tests with `@ExtendWith(MockitoExtension.class)`, `@InjectMocks` for the service and `@Mock` for repositories and `DatabaseUtil`. No database needed.
- **Repository tests** (`src/test/.../dao/*RepositoryTests.java`): `@SpringBootTest` against the real Postgres DB (the compose database locally, a `postgres:19-alpine` service container in CI). They call `databaseUtil.clearDatabase()` in `@BeforeAll` and `@AfterEach`.
- **Controller tests** (`src/test/.../controller/*ControllerTests.java`): `@SpringBootTest` + `@AutoConfigureMockMvc` (from `org.springframework.boot.webmvc.test.autoconfigure`), through the real security chain. Authenticate with spring-security-test's `jwt().jwt(j -> j.subject(username)).authorities(new SimpleGrantedAuthority("User"))`. They clear the database before and after each test.
- **Schema changes**: `ddl-auto=update` never alters an existing foreign key or column, so a change to `@OnDelete` or a constraint only reaches fresh databases. Fix a local database by hand (or recreate it with `docker compose down -v`) until Flyway is added.
