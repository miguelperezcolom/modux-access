---
title: Read the perm claim
description: Understand scoped bit masks with Palma and Madrid.
---

The gateway groups permissions by context, then by scope. For the [interactive store example](/), use the fictional context `shop` and this catalog.

| Bit | 0 | 1 | 2 | 3 | 4 | 5 | 6 | 7 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Permission | a | b | c | d | e | x | y | z |

The following JSON is a payload fragment. The example omits identity, expiry and other token fields.

```json
{
  "perm": {
    "shop": {
      "v": 1,
      "*": "4A",
      "store:palma": "Bw",
      "store:madrid": "HA"
    }
  }
}
```

| Scope | Granted here | Bits 7 through 0 | Base64url | Effective permissions |
| --- | --- | --- | --- | --- |
| `*` | x y z | 11100000 | `4A` | x y z |
| `store:palma` | a b c | 00000111 | `Bw` | a b c x y z |
| `store:madrid` | c d e | 00011100 | `HA` | c d e x y z |
| `store:barcelona` | none | 00000000 | omitted | x y z |

## Work through a decision

Permission **d** occupies bit 3. Madrid sets it. Palma and the global mask leave it clear. Permission **x** occupies bit 5, which the global mask sets, so all three stores grant it. A request for scope `*` checks global grants alone.

Bit zero is the least significant bit of the first byte. Bit eight is the least significant bit of the second byte. Write the bytes in that order, omit trailing zero bytes and encode with base64url without padding. Each context has its own positions. Never recycle retired positions.

## Compare with the real catalog

The packaged [permissions.json](https://github.com/miguelperezcolom/modux-access/blob/main/integrations/src/main/resources/permissions.json) contains `access`, `sales` and `warehouse`. In sales version 2, position 0 means `orders.view`, position 1 is retired and position 2 means `orders.cancel`. A global `AQ` grants viewing. A Palma `BA` adds cancellation there.

The field `v` records the context catalog version. The current checker requires a positive version and uses its local bit positions. It does not require an exact version match. Review changes across the database catalog, encoder, packaged catalog and inspector together. The inspector warns on version differences.
