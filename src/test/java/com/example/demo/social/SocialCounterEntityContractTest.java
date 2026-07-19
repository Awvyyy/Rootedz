package com.example.demo.social;

import com.example.demo.branch.Branch;
import com.example.demo.user.User;
import org.hibernate.annotations.DynamicUpdate;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SocialCounterEntityContractTest {

    @Test
    void entitiesWithBulkUpdatedSocialCountersUseDynamicUpdates() {
        assertThat(User.class).hasAnnotation(DynamicUpdate.class);
        assertThat(Branch.class).hasAnnotation(DynamicUpdate.class);
    }
}
