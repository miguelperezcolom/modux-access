# Evidence

Checked on 27 December 2026 with Modux `feat/access-on-main` (Modux `main` at 3bf82dc4 plus the permissions of a
project of its own) and Mateu 3.3.3. Everybody is fictional and every secret is local.

**Result** is `pass`, `fail` or `not tested`. **Whose** says where the behaviour comes from: `generated` by Modux,
`library` (`modux-permissions` or the Access service of this repository), or `developer` (written by hand).

## A project that starts from nothing: orders of two stores

`sample/access-orders` in Modux has no code written by hand. Its `demo/demo.py --outage` goes through two real
gateways, Keycloak and PostgreSQL: 39 claims, 39 pass.

| What | Result | Whose |
|---|---|---|
| Signed in is not permitted: no grant, no data; anonymous calls refused | pass | generated |
| Calling the service past the gateway, or with a token of the provider, is refused | pass | generated + library |
| The screen's action called by hand is refused like the API | pass | generated |
| A grant in Palma cancels in Palma and never in Ibiza, by API or by screen, whatever the header says | pass | generated |
| A grant everywhere (`*`) reaches both stores | pass | generated |
| Two paths to one permission: withdrawing one shows what stays and why, and loses nothing | pass | library |
| A live session loses a removed grant, and everything when the account is disabled | pass | library + generated |
| Disabling somebody with Keycloak down takes the grants at once; the provider is told when it is back | pass | library |
| Every change of an assignment names who made it and when | pass | library |
| Neither an unknown permission nor one of an unpublished context can be granted | pass | library |
| A second initialization is refused | pass | library |

## Builds and tests

| What | Result |
|---|---|
| Generator: 835 tests, 2 skipped, run before the last two small changes; their own tests pass after them | pass |
| Maven plugin: 104 tests. Editor: 619 tests and the type check | pass |
| Permissions library: 21 tests. Access: 49 generated and custom, 20 of the application | pass |
| Two generations in a row keep every custom source | pass |
| Access screens in Chrome at 1280 px: whole menu, greeting with Log out, buttons in sight | pass |

## Code written by hand

| | Files | Lines |
|---|---|---|
| Baseline (Modux 3591e223) | 27 | 810 |
| Now | 33 | 1,063 |
| of which main Java | 15 | 556 |
| of which resources, mostly SQL | 7 | 191 |
| of which tests | 11 | 316 |

It did not go down: the preview module, its shared cases and the withdrawal preview were added since. What an
application needs to ask for permissions did: the orders project has none.

## Not tested

- A gateway, a Keycloak or a database in production; several instances of the gateway; a rolling key change.
- The Kubernetes manifests in a cluster: only their generation is tested.
- The invitation redeemed by a person: the demo sets the password through Keycloak's administration.
- gRPC, SOAP, MCP and workflows: refused by validation in this mode, not supported.
- `python-fastapi` and `typescript-fastify` services against this Access service. They read the same tokens with a rule of
  their own (`allowedScopes`), checked in Modux with a synthetic signer.

## Still by the developer

Foreign keys, grants with their provenance, the durable work towards the provider and the history, all of them inside
the Access service. An application that uses it writes none.
