package com.efeakif.intibak_control.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.efeakif.intibak_control.dto.response.ErciyesCourseResponseDto;
import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.enums.TransferType;
import com.efeakif.intibak_control.exception.ResourceNotFoundException;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ErciyesCourseRepo;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ErciyesCourseService {

    private final ErciyesCourseRepo erciyesRepo;
    private final Mapper mapper;

    public List<ErciyesCourseResponseDto> findByAcademicYear(TransferType transferType, String academicYear,
            Boolean isAssociated, Boolean isGraduated) {

        boolean isPreviousEd = transferType == TransferType.PREVIOUS_EDUCATION;

        boolean isFirst4Semesters = transferType == TransferType.VERTICAL_TRANSFER
                || (isPreviousEd && Boolean.TRUE.equals(isAssociated));

        String targetYear = (academicYear == null || academicYear.isBlank()) ? erciyesRepo.findMaxAcademicYear()
                : academicYear;

        List<ErciyesCourse> courses = isFirst4Semesters ? erciyesRepo.findByAcademicYearFor4Semesters(targetYear)
                : erciyesRepo.findByAcademicYear(targetYear);

        if (isPreviousEd && Boolean.TRUE.equals(isGraduated))
            courses = courses.stream().filter(e -> e.getCourseType() == CourseType.COMMON_MANDATORY).toList();

        List<ErciyesCourseResponseDto> dtos = courses.stream().map(x -> mapper.toDto(x)).toList();
        return dtos;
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
