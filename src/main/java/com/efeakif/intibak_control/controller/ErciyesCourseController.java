package com.efeakif.intibak_control.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import org.springframework.web.bind.annotation.RestController;

import com.efeakif.intibak_control.dto.response.ErciyesCourseResponseDto;
import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.TransferType;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ErciyesCourseRepo;
import com.efeakif.intibak_control.service.ErciyesCourseService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/erciyes")
@RequiredArgsConstructor
public class ErciyesCourseController {

    private final ErciyesCourseService erciyesCourseService;

    @GetMapping("/courses")
    public ResponseEntity<List<ErciyesCourseResponseDto>> getCourses(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String academicYear,
            @RequestParam(required = false) Double ects,
            @RequestParam(required = false) TransferType transferType,
            @RequestParam(required = false) Boolean isGraduated,
            @RequestParam(required = false) Boolean isAssociated) {
        List<ErciyesCourseResponseDto> erciyesCourses = erciyesCourseService.findCourses(
                name, academicYear, ects, transferType, isAssociated, isGraduated);
        return ResponseEntity.ok(erciyesCourses);

    }

    @GetMapping("/academic-years/max-academic-year")
    public ResponseEntity<String> getMaxAcademicYear() {
        String maxYear = erciyesCourseService.findMaxAcademicYear();
        return ResponseEntity.ok(maxYear);

    }

    @GetMapping("/courses/{academicYear}")
    public ResponseEntity<List<ErciyesCourseResponseDto>> findByAcademicYear(@PathVariable String academicYear) {
        List<ErciyesCourseResponseDto> erciyesCourseResponseDtos = erciyesCourseService
                .findByAcademicYear(academicYear);
        return ResponseEntity.ok(erciyesCourseResponseDtos);

    }

    @GetMapping("/academic-years")
    public ResponseEntity<List<String>> getAcademicYears() {
        return ResponseEntity.ok(erciyesCourseService.findAcademicYears());
    }

}
