package com.efeakif.intibak_control.controller;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.efeakif.intibak_control.service.seeding.pdfparsing.ErciyesCurriculumSeederService;
import com.efeakif.intibak_control.service.seeding.webscraping.ErciyesWebCourseSeederService;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/courses")
public class ErciyesCourseSeederController {

    private final ErciyesWebCourseSeederService courseSeederService;
    private final ErciyesCurriculumSeederService erciyesCurriculumSeederService;

    @Value("${erciyesUrl}")
    private String url;

    @PostMapping("/web/seed")
    public ResponseEntity<?> seedErciyesCoursesFromWeb(@RequestBody String academicYear) {

        courseSeederService.seed(academicYear);

        return ResponseEntity.ok("Succesfuly scraped and seeded from the url" + url);

    }

    @PostMapping(value = "/pdf/seed", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> seedErciyesCoursesFromPdf(@RequestParam MultipartFile multipartFile) throws IOException {

        erciyesCurriculumSeederService.seedPdf(multipartFile);

        return ResponseEntity.ok("Succesfuly scraped and seeded from the pdf");

    }

}
