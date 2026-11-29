package com.infracare.demo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DemoServiceSmokeTest {

    @Test
    void applicationClassExists() {
        assertThat(DemoServiceApplication.class).isNotNull();
    }
}
