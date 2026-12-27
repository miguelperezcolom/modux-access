import json
import unittest
from pathlib import Path

from httpx import ASGITransport, AsyncClient
from orders import orders_app
from permission_check import PermissionCheck

ROOT = Path(__file__).resolve().parents[2] / "permissions"
DATA = json.loads((ROOT / "src/test/resources/orders.json").read_text())
CHECK = PermissionCheck(json.loads((ROOT / "src/test/resources/permissions.json").read_text()))


class OrderCancellation(unittest.IsolatedAsyncioTestCase):
    async def test_decisions_guard_the_action(self):
        for case in DATA["cases"]:
            with self.subTest(case=case):
                calls = []
                claims = {"perm": {"sales": case["grants"]}}
                app = orders_app(CHECK, lambda: claims, DATA["orders"].get, calls.append)
                async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
                    order = case["order"]
                    response = await client.post(f"/orders/{order}/cancel")
                    self.assertEqual(response.status_code, case["status"])
                    self.assertEqual(calls, [order] if case["status"] == 200 else [])
                    if calls:
                        self.assertEqual(response.json(), {"status": "cancelled"})

    async def test_no_principal(self):
        app = orders_app(CHECK, lambda: None, DATA["orders"].get, self.fail)
        async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
            self.assertEqual((await client.post("/orders/p1/cancel")).status_code, 401)
