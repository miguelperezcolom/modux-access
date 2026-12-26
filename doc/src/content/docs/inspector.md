---
title: Inspect a token
description: Explore the example in the browser or open the HTML file offline.
---

1. [Open the permission inspector](https://modux-permission-decoder.netlify.app/) and select **Try example**. Use only a test token on the hosted site.
2. Under **Sales**, compare **All scopes** with **store:palma**. The first grants `orders.view`. The second adds `orders.cancel`. Under **Warehouse**, Palma also grants `stock.view`.
3. Check the version labels and warnings. The built-in example is unsigned and shows **Unverified**.
4. Select **Clear** when finished.

For offline use, download [decoder.html](https://github.com/miguelperezcolom/modux-access/blob/main/decoder.html) and open it directly in a modern browser. The inspector processes the token locally. It uses its own embedded catalog, so the fictional `shop` context in the [bit mask example](/claim/) has no labels here.

The optional RS256 check takes a trusted **public** JWK. Never paste a private key. Reading a payload or checking a signature alone cannot establish that a service should accept the token.
