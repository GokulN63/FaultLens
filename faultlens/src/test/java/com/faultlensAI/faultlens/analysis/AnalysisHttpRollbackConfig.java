package com.faultlensAI.faultlens.analysis;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionDefinition;

// Imported only by AnalysisIntegrationTest. The HTTP server uses its own thread.
@TestConfiguration(proxyBeanMethods = false)
class AnalysisHttpRollbackConfig {

    @Bean
    Filter rollbackAnalysisRequests(ObjectProvider<PlatformTransactionManager> managers) {
        return (request, response, chain) -> {
            if (!(request instanceof HttpServletRequest http)
                    || !"POST".equals(http.getMethod())
                    || !(http.getContextPath() + "/api/analyze").equals(http.getRequestURI())) {
                chain.doFilter(request, response);
                return;
            }

            // Resolve lazily once the server has started. The real IncidentService joins this transaction.
            var manager = managers.getObject();
            var transaction = manager.getTransaction(new DefaultTransactionDefinition());
            try {
                chain.doFilter(request, response);
                if (request.isAsyncStarted()) {
                    throw new IllegalStateException("The analysis rollback fixture requires synchronous requests");
                }
                if (!transaction.isRollbackOnly()) {
                    transaction.flush();
                }
            } finally {
                manager.rollback(transaction);
            }
        };
    }
}
