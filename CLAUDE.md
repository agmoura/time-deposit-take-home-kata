# Agent rules for this repository (Java solution in `java/`)

- Spec first: `java/docs/SPEC.md` is the source of truth. Change the spec before the code, and keep both in sync.
- Legacy API: `org.ikigaidigital.TimeDeposit` and `TimeDepositCalculator.updateBalance(List<TimeDeposit>)` keep their
  package, signature and results. New code (`org.ikigaidigital.timedeposit`) must not depend on them (ArchUnit).
- Contract first: edit `java/src/main/resources/static/openapi.yaml`; controller interfaces and DTOs are generated.
  Exactly two business routes.
- Hexagonal: `adapter -> application -> domain`; `domain` is plain Java (no Spring).
- Characterize before refactoring: assert literal expected values recorded from the original code; never re-implement
  the calculation in test code.
- The spec's test list must match tests that exist.
- Prefer framework defaults before custom configuration.
- Verify with `mvn -f java/pom.xml clean verify` (unit, ArchUnit, Testcontainers). Do not run it while an IDE compiles
  into `java/target`.
- Commits: atomic, each one compiles and passes its tests; the spec comes first.
- Ambiguities: decide, then justify in code comments or the spec's trade-off table.
