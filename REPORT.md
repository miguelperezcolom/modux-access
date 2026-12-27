# Can Modux build access management?

**Yes for a pilot. I would keep the generated domain and Mateu screens. I would defer production use.** Modux 3591e223 produced six working CRUDs, lookup labels, a recipient invariant, OIDC wiring, query screens and test scaffolds. The custom code still owns authorization, referential integrity, attribution, provisioning and permission resolution. The generated screens alone cannot enforce this design.

[Run locally](README.md) · [Open the permission inspector](https://modux-permission-decoder.netlify.app/) · [Context](screenshots/01-context.png) · [Containers](screenshots/02-containers.png) · [Components](screenshots/03-components.png) · [Permission API](screenshots/04-permissions.png)

## Evidence

I used the Vite plugin harness in Chromium on port 5382, driving its editor commands and view events programmatically. I exported the editor's saved catalog and geometry. I supplied English names and IDs for separate views because the harness has one view slot. The only hand-authored domain YAML was the initial project. Compose is separate, handwritten infrastructure. I used Maven for validation.

A clean checkout passed validation, two generations, 32 generated tests and 8 custom tests. Both passes preserved the hashes of all 27 custom sources. [Build](evidence/build.txt) · [Spring tests with the live lookup enabled](evidence/integrations.txt). The live test uses a mock inbound exchange, real Keycloak client credentials, the running API, a signed JWT and a Spring method-security proxy. No deployed gateway or control plane was tested.

| Check | Result | Observation |
|---|---|---|
| 1. Registration | Pass | Casey was created through Mateu and found in the local realm. Keycloak sent a setup invitation to Mailpit. [Journal](evidence/administration.txt) · [Status](screenshots/confirmed.png) |
| 2. Deactivation | Pass | Alice had no grants while Keycloak was down and could not log in after recovery. With Keycloak running, Bob went from one session to zero and remained disabled. [Login](screenshots/disabled.png) · [Sessions](evidence/sessions.txt) |
| 3. Outage | Pass | Stopped only this stack's Keycloak. Bob's registration and Alice's deactivation persisted. Both completed without resubmission. [Pending](screenshots/pending.png) · [Confirmed](screenshots/confirmed.png) · [Worker](evidence/provisioning.txt) |
| 4. Two paths | Pass | Removed Casey's direct assignment #2. The remaining grant came through Afternoon #3. [Before](screenshots/new-assignments.png) · [Preview](screenshots/new-preview.png) · [After](screenshots/new-retained.png) |
| 5. Scope | Pass | Palma retained orders.cancel. Ibiza returned none. The method proxy allowed Palma and denied Ibiza. [Lookup](evidence/scope.txt) · [Test](permissions/src/test/java/io/mateu/modux/permissions/gateway/GatewayTest.java) |
| 6. Administration | Pass | An authenticated user with no administration grant received 403 on the UI and POST /v1/catalog. [HTTP results](evidence/denied.txt) |
| 7. Bits | Pass | 65 permissions round-tripped. A shorter catalog ignored unknown positions and the retired bit. [Test](system/control/control-custom/src/test/java/es/astra/custom/CatalogBitContractTest.java) · [API](evidence/permissions.txt) |
| 8. Attribution | Pass | Subject, UTC time, action and row values recorded for mutations. Bootstrap and workers use distinct actors. [History](screenshots/new-history.png) · [Changes](evidence/administration.txt) · [Retries](evidence/provisioning.txt) |

Two isolated databases were used in sequence. The first used a temporary administrator fixture. The second started empty. [Bootstrap](evidence/bootstrap.txt) succeeded once and refused a repeat. An out-of-band Keycloak change [raised a discrepancy](screenshots/drift.png) without automatic repair. The [offline inspector](screenshots/decoder.png) verified a test signature with [zero network requests](evidence/browser.txt).

## Modux gaps, in priority order

| Priority and layer | Minimal case and observation | Workaround and acceptance criterion |
|---|---|---|
| 1 · Generated code | Assign an OIDC issuer to one UI. Generated authentication imports realm authorities. A CRUD list has no per-action permission policy. | Custom filter checks the subject and local grants on each request. Generate an identity-only mode and one shared UI/API policy. An authenticated reader must receive 403. |
| 2 · Model | An assignment picker binds an account ID as text. The generated baseline has no FK. Account deletion means physical deletion. | SQL keys and constraints plus a custom disable handler. Model typed references and a lifecycle action for deletion. A referenced team must survive a delete attempt. |
| 3 · Generated code | Add one dependency to control-custom/pom.xml and regenerate. Maven [overwrites the POM](evidence/regeneration.txt) and compilation lost the dependency. | Removed the edit. The filter uses security-core and reads the verified principal's subject reflectively. Support an owned dependency fragment and compile it twice in CI. |
| 4 · Model | One permission via two assignments needs a union with both paths. A dynamic context/scope JSON map has no direct generated implementation here. | A SQL view, Explain hook and GET adapter. Support distinct effective grants with provenance and exclusion previews. Keep both paths until one is withdrawn. |
| 5 · Model | CRUD creation and disable need durable work and an attributable transaction. A generic CRUD and an external call alone cannot express the tested recovery sequence. | Database triggers, transaction listener and worker. Offer transactional lifecycle events, retry state, idempotency keys and audit metadata. Test disable during a failed registration. |
| 6 · Editor | The harness offers one view and simulated checks. The removal dialog says Delete even for account deactivation. | Export views separately, validate with Maven and preview in Explain. Add a named-view navigator and a policy-aware confirmation showing retained grants. |
| 7 · Documentation and generated UI | The custom ownership boundary is unclear for the POM. A text scenario generates a failing scaffold. The OIDC greeting is hardcoded in Spanish on an English screen. | Document file-level ownership and pending assertions. I implemented the assertions and localized the greeting in a response filter. Generate locale-aware labels and an English browser test. |

I did not modify Modux or generated Java. I initially treated the custom POM as owned because of its description. Generation removed that edit. Known nullable-boolean and matrix issues did not block this model. Pickers displayed names in the tested rows.

## Ownership and design changes

The custom tree has **27 files and 810 lines** including 476 main Java, 117 SQL and 217 test lines. This counts scaffolding and comments, including 31 untouched lines in two files. The [inventory](evidence/custom-lines.txt) lists each file. The model should own the filter policy, SQL references, history, status, explanation and work queue. The codec and Keycloak protocol adapter are reasonable custom code. The separate Spring integration and offline decoder are outside that count.

Keep permanent bit positions, explicit scope and additive paths. Require a reviewed catalog migration and consumer parity tests. Distinguish immediate local withdrawal from previously issued JWTs, valid for up to five minutes. Add a revocation channel before relying on instant downstream withdrawal. Measure the encoded header before choosing a reference threshold. The filter currently fails closed on lookup failure and has no oversized-token reference fallback. A cache needs an explicit stale-grant policy.

This is a single-worker local deployment. Remote mail delivery is at least once. Concurrent workers, production key rotation, external read-only directories, last-admin recovery and full invitation redemption were not tested. Delete retains disabled accounts in the list. Use Identity status for state. History shows the latest 25 matches. A preview is separate from deletion.

## Since then

The rest of this report describes Modux 3591e223. In the branch `feat/access` of Modux:

| Gap | Now |
|---|---|
| 1 · Per-action policy | A project can bring its own permissions: screens and API ask for the same one, and a list offers only what the person may do. |
| 2 · Deleting an account | The account has a lifecycle and **Disable** is its operation. It cannot be deleted. Foreign keys are still SQL of ours. |
| 3 · Owned dependencies | `dependencies.xml` in the custom module survives the regeneration. |
| 6 · Removal dialog | `deletion:` in the aggregate gives the button its name and runs a use case whose answer is shown before deleting. |
| 7 · Greeting | It follows the locale of the application. |

Gaps 4 and 5 (grants with provenance, durable work and history) are still custom code.
