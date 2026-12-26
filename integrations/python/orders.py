"""Example route. The host supplies authentication and the trusted order store lookup."""

from fastapi import Depends, FastAPI, HTTPException


def orders_app(check, verified_claims, store_of, cancel):
    app = FastAPI()

    @app.post("/orders/{order_id}/cancel")
    def cancel_order(order_id: str, claims=Depends(verified_claims)):
        if claims is None:
            raise HTTPException(status_code=401)
        scope = store_of(order_id)
        if not check.has(claims, "sales", "orders.cancel", scope):
            raise HTTPException(status_code=403)
        cancel(order_id)
        return {"status": "cancelled"}

    return app
