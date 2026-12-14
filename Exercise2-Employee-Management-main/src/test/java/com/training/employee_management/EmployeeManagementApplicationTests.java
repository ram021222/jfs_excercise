package com.training.employee_management;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.data.mongodb.auto-index-creation=false")
class EmployeeManagementApplicationTests {

	@Test
	void contextLoads() {
	}

}
