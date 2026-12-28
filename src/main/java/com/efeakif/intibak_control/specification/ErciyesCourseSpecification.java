package com.efeakif.intibak_control.specification;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.CourseType;

import jakarta.persistence.criteria.Expression;

public final class ErciyesCourseSpecification {

    static final String TURKISH_CHARS = "ÇĞIİÖŞÜçğıöşü";
    static final String ASCII_CHARS = "cgiiosucgiosu";

    private ErciyesCourseSpecification() {
    }

    public static Specification<ErciyesCourse> hasName(String name) {
        return (root, query, cb) -> {
            if (name == null || name.isBlank()) {
                return null;
            }
            String pattern = "%" + normalizeForSearch(name) + "%";
            Expression<String> normalizedName = cb.lower(
                    cb.function("translate", String.class,
                            root.get("courseName"),
                            cb.literal(TURKISH_CHARS),
                            cb.literal(ASCII_CHARS)));
            Expression<String> normalizedCode = cb.lower(
                    cb.function("translate", String.class,
                            root.get("courseCode"),
                            cb.literal(TURKISH_CHARS),
                            cb.literal(ASCII_CHARS)));
            return cb.or(
                    cb.like(normalizedName, pattern),
                    cb.like(normalizedCode, pattern));
        };
    }

    public static String normalizeForSearch(String input) {
        String trimmed = input.trim();
        StringBuilder sb = new StringBuilder(trimmed.length());
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            int idx = TURKISH_CHARS.indexOf(c);
            sb.append(idx >= 0 ? ASCII_CHARS.charAt(idx) : c);
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    public static Specification<ErciyesCourse> hasAcademicYear(String academicYear) {
        return (root, query, cb) -> {
            if (academicYear == null || academicYear.isBlank()) {
                return null;
            }
            return cb.equal(root.get("academicYear"), academicYear.trim());
        };
    }

    public static Specification<ErciyesCourse> hasEcts(Double ects) {
        return (root, query, cb) -> {
            if (ects == null) {
                return null;
            }
            return cb.equal(root.get("ects"), ects);
        };
    }

    public static Specification<ErciyesCourse> hasMaxSemester(Integer maxSemester) {
        return (root, query, cb) -> {
            if (maxSemester == null) {
                return null;
            }
            return cb.lessThanOrEqualTo(root.get("semesterNumber"), maxSemester);
        };
    }

    public static Specification<ErciyesCourse> hasCourseType(CourseType courseType) {
        return (root, query, cb) -> {
            if (courseType == null) {
                return null;
            }
            return cb.equal(root.get("courseType"), courseType);
        };
    }
}
