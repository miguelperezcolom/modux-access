---
title: Assign roles and explain access
description: Grant a permission directly and through a team.
---

An **account** represents one person. A **team** groups accounts through memberships. A **role** bundles permissions. Each **assignment** gives one role to one account or one team at one scope.

## Try two independent grants

1. In **Accounts**, create a fictional user. Look up their email in **Identity status** to check provisioning.
2. Create the **Afternoon** team and add the user in **Memberships**.
3. Create a **Supervisor** role. In **Role permissions**, add `orders.cancel`.
4. In **Assignments**, grant Supervisor to the account in `store:palma`. Create a second assignment for Afternoon in the same scope. Choose exactly one recipient on each row.
5. In **Explain**, enter the email and scope. Record the direct assignment number. Enter that number in the exclusion field and repeat the preview.

Cancellation remains available through Afternoon. Previewing a removal leaves the stored assignments untouched. A blank scope in this preview shows an overview.

## Use different roles per store

Grant a role containing `orders.view` at `*` and a separate role containing `orders.cancel` at `store:madrid`. The user can view orders everywhere. Check existing team memberships before concluding that Madrid is the only store where cancellation is available.

A global grant applies to every store. To remove an entitlement in one store, inspect all paths that supply it, including global assignments. A local assignment adds grants and cannot subtract a global permission.
