package com.example.ridematch;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class RideMatchApplicationTests {

    @Test
    void contextLoads() {
        // Verifies that the full Spring context starts up without errors.
    }
}
