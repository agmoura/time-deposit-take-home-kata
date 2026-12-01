# AI Usage

## Tools and setup

- **Claude Code** (desktop app, Code tab), model **Claude Opus 5.5**: one long session with shell, file-edit and browser tools on the local machine. Why: it can read the repository, run Maven/Docker, and verify in the running app, not only suggest code.
- **Independent review passes** on `SPEC.md` / `SCALABILITY.md` ran in separate agent sessions; I pasted their reports back and asked the main agent to validate them before merging.
- **Rules:** [`CLAUDE.md`](CLAUDE.md) (spec first, legacy API frozen, contract first, hexagonal layers enforced by ArchUnit, literal characterization values, verify with `mvn verify`, atomic commits). Rules were added as corrections happened (below).
- **Working mode:** I asked, reviewed every diff and made the design decisions; the agent drafted, implemented and ran the build. Nothing was committed or pushed without my request.

## Brief (as written)

The repository README, `TimeDeposit.java`, `TimeDepositCalculator.java`, the test and a first draft of `SPEC.md` / `SCALABILITY.md` were attached. Prompts were written in Portuguese; English translations below, originals as written in the collapsed blocks.

> Check the problem described in the README. And analyse whether the specs correctly solve all the scalability problems. Think of a DB with more than 1B deposit records.

<details><summary>Original</summary>

> Confira o problema descrito do README. E analise se as specs estão resolvendo corretamente todos os problemas relacionados a escalabilidade. Pense em DB com mais de 1B de registros em deposit.

</details>

## Key prompts

1. > What if each deposit had a "next visit" column? Then the PUT could be called daily and only the records with next visit <= today() would be updated (with the visit date moved to the next month). We can think of micro jobs. The PUT would be called several times a day, each call locking and updating 1000 records (concurrent calls take the next 1000 unlocked ones).

   Turned a 1B-row monthly batch into a per-deposit queue (`next_accrual_on` + `FOR UPDATE SKIP LOCKED`).

   <details><summary>Original</summary>

   > E se cada deposit tiver um coluna the next visit. Assim o PUT pode ser chamado diariamente e apenas os registros com next visit <= today() são atualizados (com a data de visita no proximo mês). Podemos pensar em micro jobs. O PUT seria chamado varias vezes ao dia, sendo que em cada uma 1000 registros são locados e atualizados (chamada concorrentes pegam os próximos 1000 não locados).

   </details>

2. > You can implement the first version of the complete solution, including tests.

   <details><summary>Original</summary>

   > Pode implementar a primeira versão da solução completa, incluindo testes.

   </details>

3. > In AccrueDueInterest you aggregated TimeDeposit with 3 models: TimeDeposit (legacy), DueDeposit (for queries) and AccruedDeposit (for persistence). It still needed 3 loops over the list of time deposits returned by the DB. […] What happens if a deposit goes 2 months without being updated? The right thing would be to apply interest for those x months. […] So accrual_cycle could be last_accrual_on, to be more useful.

   Led to the `Deposit` entity (`accrueInterest` applies every missed cycle) and `last_accrual_on`.

   <details><summary>Original</summary>

   > Em AccrueDueInterest vc usou a agregação de TimeDeposit com 3 modelos: TimeDeposit (Legado), DueDeposit (para consultas) e AccruedDeposit (para persistir). Ainda precisou fazer 3 loops na lista de time deposits retornado pelo DB. […] O que acontece se um deposit ficar 2 meses sem ser atualizado? O correto era o juros fosse aplicado por esses x meses. […] Então accrual_cycle poderia ser last_accrual_on, para ser mais últil.

   </details>

4. > Create a new class org.ikigaidigital.timedeposit.domain.InterestCalculator, used by org.ikigaidigital.timedeposit.domain.Deposit and also by TimeDepositCalculator. […] As if it were a real refactoring in progress, keeping the legacy part working alongside the new part.

   <details><summary>Original</summary>

   > Crie uma novo classe org.ikigaidigital.timedeposit.domain.InterestCalculator. Que é usada por org.ikigaidigital.timedeposit.domain.Deposit. E também por TimeDepositCalculator. […] Como se fosse de fato uma refatoração em andamento. Mantendo a parte legada funcionando concomitantemente com a parte nova.

   </details>

5. > Revalidate the changes in SPEC and SCALABILITY.md. Simplify the text.

   <details><summary>Original</summary>

   > Revalide as alterações em SPEC e SCALABILITY.md. Simplifique o texto.

   </details>

## Agent corrections

| # | What the agent got wrong | How it was caught | What changed so it doesn't recur |
|---|---|---|---|
| 1 | `hasMore` meant "batch was full". A deposit several cycles late came back with `hasMore: false` while still due. | The catch-up integration test stopped after one call. | `hasMore` became an index probe for any remaining due row; later, catch-up of all missed cycles in one call. A test per multi-cycle scenario. |
| 2 | Serving `openapi.yaml` by mapping the classpath root as a resource directory: Spring 7 refused it and the app failed to start; the first fix was a custom resolver. | Integration tests failed; I then flagged the resolver as too complex for one file. | The contract lives in `static/`, served by Spring Boot with no code. Rule: prefer framework defaults before custom configuration. |
| 3 | A review pass rewrote `SPEC.md` §9 to list tests that did not exist (query plan, lost-response retry). | I asked the agent to revalidate the review against the code. | Rule in `CLAUDE.md`: the spec's test list must match tests that exist. |
| 4 | The characterization test compared the refactor with a verbatim copy of the original calculator, i.e. re-implemented the calculation in test code. | The updated assignment README forbids it. | Expected balances are literals recorded once from the original commit (`original-calculator-results.csv`, 256 rows). Rule added to `CLAUDE.md`. |
| 5 | Claimed that list-partitioning by anniversary day would prune the due-row query. | Independent review session. | Corrected in `SCALABILITY.md`: needs partition-aware workers; the global `asOf` query does not prune. |

## How `updateBalance` was proven unchanged

1. Before refactoring, characterization tests were written against the original code (thresholds 30/31, 45/46, 365/366, rounding, unknown plans, in-place mutation).
2. `original-calculator-results.csv`: 256 literal results (4 plans × 8 ages × 8 balances) recorded by running the **original** `TimeDepositCalculator` from commit `c4ea358`. The test asserts exact `double` equality against those literals; it does not re-implement the calculation.
3. The refactored `TimeDepositCalculator` keeps its package and signature and delegates to `InterestCalculator`; the same tests run in CI on every push.

## Optional

- **Cost:** not tracked precisely; one long Claude Code session on a subscription plan.
- **Recommendation:** a frontier model (Opus class) for design, refactoring and review, where mistakes are costly; a faster model is enough for mechanical edits and doc formatting. Keep independent review passes in a separate session so the reviewer does not inherit the author's assumptions.
