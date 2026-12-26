"""Offline decisions for claims supplied by an authenticated resource server."""

import base64
import re
from collections.abc import Mapping


def _contains(mask, bit):
    if not isinstance(mask, str) or len(mask) > 8192 or not re.fullmatch(r"[A-Za-z0-9_-]+={0,2}", mask):
        return False
    if "=" in mask and len(mask) % 4:
        return False
    try:
        raw = base64.b64decode(mask + "=" * (-len(mask) % 4), altchars=b"-_", validate=True)
    except ValueError:
        return False
    byte, offset = divmod(bit, 8)
    return byte < len(raw) and bool(raw[byte] & (1 << offset))


class PermissionCheck:
    def __init__(self, catalog):
        self._active = {
            area: {key: i for i, key in enumerate(entry["bits"]) if isinstance(key, str)}
            for area, entry in catalog.items()
        }

    def has(self, verified_claims, context, permission, scope):
        if not isinstance(verified_claims, Mapping) or not all(
            isinstance(value, str) for value in (context, permission, scope)
        ):
            return False
        if not re.fullmatch(r"\*|[a-z][a-z0-9_-]*:[a-z0-9_-]+", scope):
            return False
        bit = self._active.get(context, {}).get(permission)
        areas = verified_claims.get("perm")
        grants = areas.get(context) if isinstance(areas, Mapping) else None
        if bit is None or not isinstance(grants, Mapping):
            return False
        version = grants.get("v")
        if type(version) is not int or not 1 <= version <= 2147483647:
            return False
        return _contains(grants.get("*"), bit) or _contains(grants.get(scope), bit)
