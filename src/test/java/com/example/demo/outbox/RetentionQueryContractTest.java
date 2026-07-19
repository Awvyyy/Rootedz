package com.example.demo.outbox;

import com.example.demo.messaging.idempotency.ConsumerEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class RetentionQueryContractTest {

    @Test
    void outboxCleanupQueries_targetOnlyTerminalStatuses() throws Exception {
        String sentQuery = query(
                OutboxEventRepository.class,
                "deleteSentBefore"
        );
        String failedQuery = query(
                OutboxEventRepository.class,
                "deleteFailedBefore"
        );

        assertThat(sentQuery)
                .contains("status = 'SENT'")
                .contains("sent_at < :cutoff")
                .contains("LIMIT :limit")
                .doesNotContain("status = 'PENDING'")
                .doesNotContain("status = 'PROCESSING'");
        assertThat(failedQuery)
                .contains("status = 'FAILED'")
                .contains("updated_at < :cutoff")
                .contains("LIMIT :limit")
                .doesNotContain("status = 'PENDING'")
                .doesNotContain("status = 'PROCESSING'");
    }

    @Test
    void consumerCleanupQuery_targetsOnlyProcessedEvents() throws Exception {
        String query = query(
                ConsumerEventRepository.class,
                "deleteProcessedBefore"
        );

        assertThat(query)
                .contains("status = 'PROCESSED'")
                .contains("updated_at < :cutoff")
                .contains("LIMIT :limit")
                .doesNotContain("status = 'PROCESSING'")
                .doesNotContain("status = 'FAILED'");
    }

    private String query(Class<?> repository, String methodName)
            throws Exception {
        Method method = repository.getMethod(
                methodName,
                LocalDateTime.class,
                int.class
        );
        return method.getAnnotation(Query.class).value();
    }
}
