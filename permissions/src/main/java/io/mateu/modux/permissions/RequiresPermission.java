package io.mateu.modux.permissions;

import java.lang.annotation.*;

/**
 * Runs only for a caller with one of these permissions, written {@code context:permission}.
 *
 * <p>By default the permission must be granted everywhere ({@code *}). With {@link #scoped()} it may be
 * granted in some scopes only, and then the rows decide: while the method runs,
 * {@link PermissionScope} answers with the scopes of THIS permission, and the row's own scope has to be
 * among them. A grant to view Ibiza and to cancel in Palma does not cancel in Ibiza.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresPermission {
    String[] value();
    boolean scoped() default false;
}
