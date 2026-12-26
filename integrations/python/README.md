# Scoped access for Python

Load the same trusted, packaged catalog as Spring at startup. Pass only claims from the host's authenticated principal to the checker. The checker uses the standard library and performs no HTTP, database or file operations during a decision.

```python
import json
from pathlib import Path
from permission_check import PermissionCheck
from orders import orders_app

check = PermissionCheck(json.loads(Path("permissions.json").read_text()))
app = orders_app(check, verified_claims, store_of, cancel)
```

The application supplies three functions. The FastAPI dependency `verified_claims` authenticates the internal JWT, checks issuer, audience and lifetime, and returns verified claims or raises HTTP 401. The lookup `store_of(order_id)` resolves the authoritative scope. The action `cancel(order_id)` must apply to the same order and store version used in the decision. Keep this invariant in your transaction if an order can move between stores. The example uses fixed order ownership and test principals.

Both runtimes accept positive signed 32-bit integer versions. Catalog positions must remain append-only. A retired bit stays empty forever. Known positions still work across versions. Unknown names grant nothing. A global bit applies in every valid scope and a local bit only in its exact scope.

| Store | Local permissions | Effective permissions |
| --- | --- | --- |
| Palma | a, b, c | a, b, c, x, y, z |
| Madrid | c, d, e | c, d, e, x, y, z |
| Other | None | x, y, z |

See [the synthetic catalog and decision matrix](../../permissions/src/test/resources/decisions.json) and [the shared order cases](../../permissions/src/test/resources/orders.json). The latter exercise the actual Spring method proxy and an in-process FastAPI route. No external gateway is needed for either fixture.

From the repository root, in a Python 3.12 virtual environment with JDK 21 available, run

```sh
mvn -B -f permissions test
python -m pip install -r integrations/python/requirements-test.txt
python -m unittest discover -s integrations/python
```
