package com.example.thrivya;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		// Test-only Base64 key (32 bytes). Never use this key outside tests.
		"jwt.secret=VGhyaXZ5YS10ZXN0LW9ubHkta2V5LTMyLWJ5dGVzISE=",
		"jwt.expiration-ms=86400000"
})
class ThrivyaApplicationTests {

	@Test
	void contextLoads() {
	}
}
