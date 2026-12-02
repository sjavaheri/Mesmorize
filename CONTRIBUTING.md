# Contributing to Mesmorize

The code lives in the [sjavaheri/Mesmorize](https://github.com/sjavaheri/Mesmorize) GitHub repository. Everything submitted to it follows the conventions below. To set up and run the backend, see [backend/README.md](backend/README.md).

## Issue IDs

Requirements and bugs are tracked as [GitHub issues](https://github.com/sjavaheri/Mesmorize/issues). Open them with the **Requirement** or **Bug** template.

Each issue's ID is `MZ-` followed by its issue number: issue #42 is `MZ-42`. GitHub assigns the numbers. Link your branch, commits and pull request to that ID. In this repository's commits, PRs and comments, GitHub turns `MZ-42` into a link to issue #42.

Work on the software architecture that isn't tied to one issue (build, CI, refactoring, tooling) uses `MZ-0`.

Issues and pull requests share one sequence of numbers, so issue IDs skip numbers (`MZ-42`, then `MZ-45`). The gaps are pull requests.

## Types

Branches, commits and pull requests all start with one of these types:

| Type | Use it for |
|---|---|
| `feat` | New features |
| `fix` | Small bug fixes |
| `docs` | Changes that only affect documentation |
| `build` | Changes that affect the project's build |
| `ci` | Changes that affect the CI/CD pipeline |
| `style` | Changes that only affect code style |
| `refactor` | Changes that refactor code |
| `test` | Adding or changing tests |
| `chore` | Anything that isn't covered above |

## Branches

Work in a branch named:

```
type/MZ-<issue>_description_of_feature
```

For example, `feat/MZ-12_practice_history` or `build/MZ-0_upgrade_dependencies`.

You are responsible for keeping your branch based on the latest `main` with no conflicts. To catch up:

```bash
git fetch origin
git rebase origin/main
```

## Commits

Commits follow the conventional commit style:

```
type: description of work done [MZ-<issue>]
```

For example, `fix: return 404 when practicing another user's item [MZ-7]`.

## Pull requests

### Title

PR titles use the same format as commits and describe all the work in the PR:

```
type: description of total work done [MZ-<issue>]
```

PRs are squash-merged, so the title becomes the commit message on `main`. Write it for someone reading `git log` later.

### Description

The PR template asks what changed and why. Keep its `Closes #XX` line pointing at your issue, so merging the PR closes the issue. Delete the line for `MZ-0` work.

### Before you open one

- The branch is up to date with `main`.
- The backend tests pass with the database running (`docker compose up -d`, then `./gradlew test` from `backend/`).
- New or changed behaviour has tests.
- If you changed an endpoint, its springdoc annotations (`@Operation`, `@ApiResponse`, …) match the new behaviour.

### Review policy

- Every PR needs at least one approval from someone other than its author.
- The last commit must be approved before merging. If you push after an approval, get it approved again.

### Merge policy

- Every PR is **squashed and merged**. This keeps the history on `main` clean.
- The author merges their own PR once it is approved.

## Java style

These rules apply to the backend (`backend/`). Much of the existing code predates them: apply them to code you add or change, and keep restyling of unrelated code out of feature PRs. Use a separate `style:` or `refactor:` PR for that.

### Formatting

Java code follows [Palantir Java Format](https://github.com/palantir/palantir-java-format): 4-space indentation and a 120-character line limit. It will be enforced with Spotless (`./gradlew spotlessApply` to format, `./gradlew spotlessCheck` in CI). Until Spotless is added to the build, use the palantir-java-format plugin for IntelliJ or format to the same rules by hand.

- No wildcard imports, and no unused imports.
- One top-level class per file.

### Naming

- Classes and records: `PascalCase`. Methods, fields and variables: `camelCase`. Constants: `UPPER_SNAKE_CASE`. Packages: all lowercase.
- Test classes are named after the class they test, with a `Tests` suffix: `ItemServiceTests`, `ItemRepositoryTests`.
- Test methods say what they check: `createItemFailsWhenNameIsTooLong`.

### Structure

- Keep the layers: `controller` → `service` → `dao` → `model`. Controllers stay thin: they unpack the request, call a service and wrap the result. Business rules and validation go in services. Controllers don't use repositories directly.
- Controllers accept and return DTOs (`dto/`), never JPA entities. Returning an entity can leak fields such as the account's password hash. Write new DTOs as Java `record`s.
- Use constructor injection with `final` fields, not `@Autowired` on fields.
- Get the current user from the security context (`SecurityContextHolder.getContext().getAuthentication().getName()`), never from a request parameter or body.
- Name repository methods with Spring Data's derived-query naming (`findItemByAccountUsername`). Use `@Query` only when a derived name would be unreadable.

### Errors

- Throw `GlobalException` with the status that fits:
  - `400 Bad Request` for invalid input.
  - `404 Not Found` for something that doesn't exist or belongs to another user.
  - `409 Conflict` for duplicates.
- An empty search result is a `200` with an empty list, not an error.
- Never pass a `null` status to `GlobalException`.

### Documentation and logging

- Public controller and service methods have Javadoc explaining what they do, their parameters and what they throw.
- Endpoints carry springdoc annotations (`@Tag`, `@Operation`, `@ApiResponse`) that match their real behaviour.
- Log with SLF4J (`LoggerFactory.getLogger(...)`), not `System.out.println`.

### Tests

- Service logic has unit tests with Mockito (`@ExtendWith(MockitoExtension.class)`) that don't need a database.
- Repository queries and entity mappings are tested with `@SpringBootTest` against Postgres.
- Tests run in random order, so each test sets up its own data and must not depend on another test.

## TypeScript style

The frontend will be rewritten in TypeScript with React. These rules apply to that rewrite and to any new TypeScript. The current Angular app in `frontend/` is legacy code and isn't held to them.

### Formatting and linting

- Format with [Prettier](https://prettier.io/) using its default settings (2-space indentation, double quotes, semicolons, trailing commas).
- Lint with ESLint and [typescript-eslint](https://typescript-eslint.io/) using the `strict-type-checked` rules, plus `eslint-plugin-react-hooks`. Fix lint errors rather than disabling rules. If a rule has to be disabled on a line, add a comment saying why.

### TypeScript

- `"strict": true` in `tsconfig.json`.
- No `any`. Use `unknown` and narrow it, or write the type.
- Avoid non-null assertions (`!`). Handle the `null` or `undefined` case instead.
- Prefer `const`, and never use `var`.

### Naming and files

- Components and types: `PascalCase`. Variables, functions and hooks: `camelCase`, with hooks starting with `use`. Constants: `UPPER_SNAKE_CASE`.
- One component per file, named after the component (`ItemCard.tsx`).
- Use named exports, not default exports.

### React

- Write function components with hooks. Don't use class components.
- Type every component's props.
- Make API calls through a single typed client module, not directly from components. Shared request and response types live in `common/`.
