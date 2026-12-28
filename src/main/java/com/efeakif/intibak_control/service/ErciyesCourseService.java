package com.efeakif.intibak_control.service;

import java.util.List;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.efeakif.intibak_control.dto.response.ErciyesCourseResponseDto;
import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.enums.TransferType;
import com.efeakif.intibak_control.exception.ResourceNotFoundException;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ErciyesCourseRepo;
import com.efeakif.intibak_control.specification.ErciyesCourseSpecification;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ErciyesCourseService {

    private final ErciyesCourseRepo erciyesRepo;
    private final Mapper mapper;

    public List<ErciyesCourseResponseDto> findByAcademicYear(TransferType transferType, String academicYear,
            Boolean isAssociated, Boolean isGraduated) {
        return findCourses(null, academicYear, null, transferType, isAssociated, isGraduated);
    }

    public List<ErciyesCourseResponseDto> findCourses(String name, String academicYear, Double ects,
            TransferType transferType, Boolean isAssociated, Boolean isGraduated) {

        String targetYear = academicYear;
        Integer maxSemester = null;
        CourseType courseType = null;

        if (transferType != null) {
            boolean isPreviousEd = transferType == TransferType.PREVIOUS_EDUCATION;
            boolean isFirst4Semesters = transferType == TransferType.VERTICAL_TRANSFER
                    || (isPreviousEd && Boolean.TRUE.equals(isAssociated));

            if (targetYear == null || targetYear.isBlank()) {
                targetYear = erciyesRepo.findMaxAcademicYear();
            }
            if (isFirst4Semesters) {
                maxSemester = 4;
            }
            if (isPreviousEd && Boolean.TRUE.equals(isGraduated)) {
                courseType = CourseType.COMMON_MANDATORY;
            }
        }

        Specification<ErciyesCourse> spec = Specification
                .where(ErciyesCourseSpecification.hasName(name))
                .and(ErciyesCourseSpecification.hasAcademicYear(targetYear))
                .and(ErciyesCourseSpecification.hasEcts(ects))
                .and(ErciyesCourseSpecification.hasMaxSemester(maxSemester))
                .and(ErciyesCourseSpecification.hasCourseType(courseType));

        return erciyesRepo.findAll(spec).stream().map(mapper::toDto).toList();
    }

    public String findMaxAcademicYear() {
        return erciyesRepo.findMaxAcademicYear();

    }

    @Transactional
    public List<ErciyesCourseResponseDto> findByAcademicYear(String year) {

        List<ErciyesCourse> courses = erciyesRepo.findByAcademicYear(year);

        return courses.stream().map(x -> mapper.toDto(x)).toList();

    }

    @Transactional
    public CourseType findCourseType(String academicYear, String courseCode) {

        return erciyesRepo.findCourseTypeByAcademicYearAndCourseCode(academicYear, courseCode);

    }

    @Transactional
    public List<String> findAcademicYears() {

        return erciyesRepo.findDistinctAcademicYears();

    }

}
