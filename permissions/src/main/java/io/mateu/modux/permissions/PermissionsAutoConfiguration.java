package io.mateu.modux.permissions;

import org.aopalliance.aop.Advice;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.ComposablePointcut;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnResource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.security.access.AccessDeniedException;

/** The checks of an application with a {@code permissions.json}: {@code @permissions}, {@link RequiresPermission} and {@link PermissionScope}. */
@AutoConfiguration
@ConditionalOnResource(resources = "classpath:/permissions.json")
public class PermissionsAutoConfiguration {

    @Bean @ConditionalOnMissingBean
    PermissionCatalog permissionCatalog() { return PermissionCatalog.ofClasspath(); }

    @Bean("permissions") @ConditionalOnMissingBean
    PermissionCheck permissions(PermissionCatalog catalog, ObjectProvider<GrantsSource> source) {
        // asked for on each call: whoever answers from a database is not needed to build the proxies
        return new PermissionCheck(catalog, who -> source.getIfAvailable(() -> PermissionCheck::claim).of(who));
    }

    @Bean @ConditionalOnMissingBean
    PermissionScope permissionScope(PermissionCheck permissions) { return new PermissionScope(permissions); }

    @Bean @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor permissionAdvisor(ObjectProvider<PermissionCheck> permissions, ObjectProvider<PermissionDenied> denied) {
        Advice advice = (org.aopalliance.intercept.MethodInterceptor) call -> new PermissionInterceptor(permissions.getObject(),
            denied.getIfAvailable(() -> missing -> new AccessDeniedException("Missing permission " + missing))).invoke(call);
        var pointcut = new ComposablePointcut(AnnotationMatchingPointcut.forMethodAnnotation(RequiresPermission.class))
            .union(AnnotationMatchingPointcut.forClassAnnotation(RequiresPermission.class));
        var advisor = new DefaultPointcutAdvisor(pointcut, advice);
        advisor.setOrder(Ordered.HIGHEST_PRECEDENCE + 100); // before the transaction opens
        return advisor;
    }
}
