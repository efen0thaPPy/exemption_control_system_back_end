package com.efeakif.intibak_control;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.efeakif.intibak_control.service.ErciyesCourseService;

@SpringBootTest
class IntibakControlApplicationTests {

	@Autowired
	private ErciyesCourseService erciyesCourseService;

	@Test
	void contextLoads() {
		assertFalse(erciyesCourseService.findCourses("lineer", "2024-2025", 3.0, null, null, null).isEmpty());
		assertFalse(erciyesCourseService.findCourses("bz", "2024-2025", null, null, null, null).isEmpty());
	}

}
