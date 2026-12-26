package io.mateu.modux.permissions;

import java.util.List;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.core.context.SecurityContextHolder;

/** Enforces {@link RequiresPermission}. */
final class PermissionInterceptor implements MethodInterceptor {
    private final PermissionCheck permissions;
    private final PermissionDenied denied;

    PermissionInterceptor(PermissionCheck permissions, PermissionDenied denied) {
        this.permissions = permissions;
        this.denied = denied;
    }

    @Override public Object invoke(MethodInvocation call) throws Throwable {
        var target = call.getThis() == null ? call.getMethod().getDeclaringClass() : call.getThis().getClass();
        var method = org.springframework.aop.support.AopUtils.getMostSpecificMethod(call.getMethod(), target);
        var policy = AnnotatedElementUtils.findMergedAnnotation(method, RequiresPermission.class);
        if (policy == null) policy = AnnotatedElementUtils.findMergedAnnotation(target, RequiresPermission.class);
        if (policy == null) return call.proceed();
        var who = SecurityContextHolder.getContext().getAuthentication();
        var held = List.of(policy.value()).stream().filter(key -> !permissions.scopes(who, key).isEmpty()).toList();
        boolean scoped = policy.scoped();
        if (held.isEmpty() || !scoped && held.stream().noneMatch(key -> permissions.scopes(who, key).contains(PermissionCheck.EVERYWHERE)))
            throw denied.because(List.of(policy.value()));
        PermissionScope.enter(held);
        try {
            return call.proceed();
        } finally {
            PermissionScope.leave();
        }
    }
}
