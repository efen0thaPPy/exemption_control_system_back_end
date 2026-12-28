package com.efeakif.intibak_control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.efeakif.intibak_control.controller.ErciyesCourseController;
import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ErciyesCourseRepo;
import com.efeakif.intibak_control.service.ErciyesCourseService;
import com.efeakif.intibak_control.specification.ErciyesCourseSpecification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

class ErciyesCourseSpecificationTest {

    @Test
    @SuppressWarnings("unchecked")
    void specificationsReturnNullForEmptyInputs() {
        Root<ErciyesCourse> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        assertNull(ErciyesCourseSpecification.hasName(null).toPredicate(root, query, cb));
        assertNull(ErciyesCourseSpecification.hasName("   ").toPredicate(root, query, cb));
        assertNull(ErciyesCourseSpecification.hasAcademicYear(null).toPredicate(root, query, cb));
        assertNull(ErciyesCourseSpecification.hasAcademicYear("").toPredicate(root, query, cb));
        assertNull(ErciyesCourseSpecification.hasEcts(null).toPredicate(root, query, cb));
        assertNull(ErciyesCourseSpecification.hasMaxSemester(null).toPredicate(root, query, cb));
        assertNull(ErciyesCourseSpecification.hasCourseType(null).toPredicate(root, query, cb));
    }

    @Test
    @SuppressWarnings("unchecked")
    void specificationsBuildExpectedPredicates() {
        Root<ErciyesCourse> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        Path<Object> namePath = mock(Path.class);
        Path<Object> codePath = mock(Path.class);
        Expression<String> translatedName = mock(Expression.class);
        Expression<String> loweredName = mock(Expression.class);
        Predicate likePredicate = mock(Predicate.class);
        Predicate orPredicate = mock(Predicate.class);
        when(root.get("courseName")).thenReturn(namePath);
        when(root.get("courseCode")).thenReturn(codePath);
        when(cb.function(eq("translate"), eq(String.class), any(), any(), any())).thenReturn(translatedName);
        when(cb.lower(translatedName)).thenReturn(loweredName);
        when(cb.like(loweredName, "%lineer%")).thenReturn(likePredicate);
        when(cb.or(likePredicate, likePredicate)).thenReturn(orPredicate);

        Path<Object> yearPath = mock(Path.class);
        Predicate yearPredicate = mock(Predicate.class);
        when(root.get("academicYear")).thenReturn(yearPath);
        when(cb.equal(yearPath, "2025-2026")).thenReturn(yearPredicate);

        Path<Object> ectsPath = mock(Path.class);
        Predicate ectsPredicate = mock(Predicate.class);
        when(root.get("ects")).thenReturn(ectsPath);
        when(cb.equal(ectsPath, 5.0)).thenReturn(ectsPredicate);

        assertNotNull(ErciyesCourseSpecification.hasName("  LİNEER  ").toPredicate(root, query, cb));
        assertNotNull(ErciyesCourseSpecification.hasAcademicYear(" 2025-2026 ").toPredicate(root, query, cb));
        assertNotNull(ErciyesCourseSpecification.hasEcts(5.0).toPredicate(root, query, cb));

        verify(cb).or(likePredicate, likePredicate);
        verify(cb).equal(yearPath, "2025-2026");
        verify(cb).equal(ectsPath, 5.0);
        assertEquals("nesne yonelimli programlama",
                ErciyesCourseSpecification.normalizeForSearch("NESNE YÖNELİMLİ PROGRAMLAMA"));
        assertEquals("turk dili", ErciyesCourseSpecification.normalizeForSearch("Türk Dili"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void controllerFiltersCoursesByNameAcademicYearAndEcts() throws Exception {
        ErciyesCourseRepo repo = mock(ErciyesCourseRepo.class);
        ErciyesCourseService service = new ErciyesCourseService(repo, new Mapper());
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ErciyesCourseController(service)).build();

        ErciyesCourse course = new ErciyesCourse();
        course.setCourseCode("BZ 111");
        course.setCourseName("BİLGİSAYAR PROGRAMLAMA I");
        course.setAcademicYear("2025-2026");
        course.setSemesterName("1. Yarıyıl");
        course.setCourseType(CourseType.MANDATORY);
        course.setEcts(5.0);

        when(repo.findAll(any(Specification.class))).thenReturn(List.of(course));

        mockMvc.perform(get("/api/erciyes/courses")
                        .param("name", "programlama")
                        .param("academicYear", "2025-2026")
                        .param("ects", "5.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].courseCode").value("BZ 111"))
                .andExpect(jsonPath("$[0].ects").value(5.0));

        verify(repo).findAll(any(Specification.class));
        assertEquals(1, service.findCourses("programlama", "2025-2026", 5.0, null, null, null).size());
    }
}
