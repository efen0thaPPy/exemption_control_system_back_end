package com.efeakif.intibak_control;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayOutputStream;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.efeakif.intibak_control.controller.ApplicationController;
import com.efeakif.intibak_control.dto.internal.StudentCourseDto;
import com.efeakif.intibak_control.dto.llm.CourseContentDto;
import com.efeakif.intibak_control.entity.Application;
import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.entity.SelectedCourse;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.exception.GlobalExceptionHandler;
import com.efeakif.intibak_control.exception.ResourceNotFoundException;
import com.efeakif.intibak_control.mapping.ApplicationMapper;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ApplicationRepo;
import com.efeakif.intibak_control.repository.ErciyesCourseRepo;
import com.efeakif.intibak_control.repository.ExemptionRepo;
import com.efeakif.intibak_control.service.AiService;
import com.efeakif.intibak_control.service.ApplicationService;
import com.efeakif.intibak_control.service.ErciyesCourseService;
import com.efeakif.intibak_control.service.ExemptionService;
import com.efeakif.intibak_control.service.ai.LLMService;
import com.efeakif.intibak_control.service.ai.VectorStoreService;
import com.efeakif.intibak_control.service.document.CourseContentSplitterService;
import com.efeakif.intibak_control.service.document.CoursePdfSplitterService;
import com.efeakif.intibak_control.service.document.FileStorageService;
import com.efeakif.intibak_control.service.document.PdfExtractionService;

class CombinedCoursePdfTest {

    private final ApplicationRepo applicationRepo = mock(ApplicationRepo.class);
    private final ErciyesCourseRepo erciyesRepo = mock(ErciyesCourseRepo.class);
    private final ErciyesCourseService erciyesCourseService = mock(ErciyesCourseService.class);
    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final PdfExtractionService pdfExtractionService = new PdfExtractionService();
    private final CourseContentSplitterService splitter = new CourseContentSplitterService();

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ApplicationService applicationService = new ApplicationService(erciyesCourseService, new Mapper(),
                fileStorageService, applicationRepo, erciyesRepo, Mappers.getMapper(ApplicationMapper.class),
                pdfExtractionService, splitter, new CoursePdfSplitterService(splitter));

        mockMvc = MockMvcBuilders.standaloneSetup(new ApplicationController(applicationService))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        ErciyesCourse erciyesCourse = new ErciyesCourse();
        erciyesCourse.setCourseCode("BZ 111");
        erciyesCourse.setCourseName("BİLGİSAYAR PROGRAMLAMA I");
        erciyesCourse.setCourseType(CourseType.MANDATORY);
        erciyesCourse.setEcts(5.0);
        erciyesCourse.setSemesterNumber(1);

        when(erciyesRepo.findByCourseCodeandMaxAcademicYear(any())).thenReturn(erciyesCourse);
        when(erciyesCourseService.findMaxAcademicYear()).thenReturn("2025-2026");
        when(fileStorageService.saveFile(any(), any(), any()))
                .thenAnswer(call -> call.getArgument(2, String.class) + ".pdf");
    }

    @Test
    void submitsWithOnlyTheCombinedPdf() throws Exception {
        mockMvc.perform(multipart("/api/applications/submissions").file(request()).file(transcript())
                .file(combined("CSE 102 Programming", "Variables, conditions, loops and functions",
                        "MATH 101 Calculus", "Limits, continuity, derivatives and integrals")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackingCode").exists());

        List<SelectedCourse> courses = savedCourses();
        assertEquals("combined_course_contents.pdf", courses.get(0).getCoursePdfPath());
        assertEquals("combined_course_contents.pdf", courses.get(1).getCoursePdfPath());
        assertTrue(courses.stream().allMatch(SelectedCourse::getIsCombinedPdf));
        verify(fileStorageService, times(1)).saveFile(any(), any(), eq("combined_course_contents"));
    }

    @Test
    void reportsCoursesThatAreNotInTheCombinedPdf() throws Exception {
        MockMultipartFile onlyProgramming = combined("CSE 102 Programming",
                "Variables, conditions, loops and functions");

        mockMvc.perform(multipart("/api/applications/validations").file(request()).file(transcript())
                .file(onlyProgramming))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.coursesWithoutContent.length()").value(1))
                .andExpect(jsonPath("$.coursesWithoutContent[0]").value("MATH 101"));

        mockMvc.perform(multipart("/api/applications/submissions").file(request()).file(transcript())
                .file(onlyProgramming)).andExpect(status().isBadRequest());
        verify(applicationRepo, never()).save(any());
    }

    @Test
    void ownPdfCompletesTheCombinedPdf() throws Exception {
        mockMvc.perform(multipart("/api/applications/submissions").file(request()).file(transcript())
                .file(combined("CSE 102 Programming", "Variables, conditions, loops and functions"))
                .file(new MockMultipartFile("MATH 101", "math.pdf", "application/pdf", pdf("Limits"))))
                .andExpect(status().isOk());

        List<SelectedCourse> courses = savedCourses();
        assertTrue(courses.get(0).getIsCombinedPdf());
        assertFalse(courses.get(1).getIsCombinedPdf());
        assertEquals("Calculus.pdf", courses.get(1).getCoursePdfPath());
    }

    @Test
    void separatePdfsStillWork() throws Exception {
        mockMvc.perform(multipart("/api/applications/submissions").file(request()).file(transcript())
                .file(new MockMultipartFile("CSE 102", "cse.pdf", "application/pdf", pdf("Loops"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Course code: MATH 101 doesnt have a coursefile"));

        mockMvc.perform(multipart("/api/applications/submissions").file(request()).file(transcript())
                .file(new MockMultipartFile("CSE 102", "cse.pdf", "application/pdf", pdf("Loops")))
                .file(new MockMultipartFile("MATH 101", "math.pdf", "application/pdf", pdf("Limits"))))
                .andExpect(status().isOk());

        assertTrue(savedCourses().stream().noneMatch(SelectedCourse::getIsCombinedPdf));
    }

    @Test
    void unreadableCombinedPdfIsAnError() throws Exception {
        mockMvc.perform(multipart("/api/applications/validations").file(request()).file(transcript())
                .file(new MockMultipartFile("combinedCourseFile", "a.pdf", "application/pdf", "broken".getBytes())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.errors[0]").value("combined course pdf couldn't be read"));
    }

    @Test
    void onlyTheSectionOfTheCourseIsSentToTheModel() throws Exception {
        SelectedCourse course = new SelectedCourse();
        course.setCourseCode("MATH 101");
        course.setCourseName("Calculus");
        course.setCoursePdfPath("combined.pdf");
        course.setIsCombinedPdf(true);

        CourseContentDto contentDto = new CourseContentDto();
        contentDto.setCourseContents("Limits");

        ApplicationService applicationService = mock(ApplicationService.class);
        AiService aiService = mock(AiService.class);
        VectorStoreService vectorStoreService = mock(VectorStoreService.class);
        when(applicationService.findByTrackingCode("APP-1")).thenReturn(new Application());
        when(applicationService.getStudentCourse("APP-1", 1)).thenReturn(new StudentCourseDto(null, course));
        when(aiService.analyzeCourseContents(anyString())).thenReturn(contentDto);
        when(vectorStoreService.findSimilarCourses(any(), any(), any())).thenReturn(List.<Document>of());
        when(fileStorageService.loadFile("combined.pdf")).thenReturn(new ByteArrayResource(
                pdf("CSE 102 Programming", "Variables, conditions, loops and functions",
                        "MATH 101 Calculus", "Limits, continuity, derivatives and integrals")));

        ExemptionService exemptionService = new ExemptionService(pdfExtractionService, mock(LLMService.class),
                applicationService, aiService, mock(ExemptionRepo.class), vectorStoreService, fileStorageService,
                splitter, erciyesCourseService, new Mapper());

        exemptionService.exemptCourse("APP-1", 1);

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(aiService).analyzeCourseContents(text.capture());
        assertTrue(text.getValue().contains("Limits"));
        assertFalse(text.getValue().contains("Variables"));

        course.setCourseCode("PHY 101");
        course.setCourseName("Physics");
        assertThrows(ResourceNotFoundException.class, () -> exemptionService.exemptCourse("APP-1", 1));
    }

    @Test
    void onlyThePagesOfTheCourseAreShown() throws Exception {
        SelectedCourse course = new SelectedCourse();
        course.setCourseCode("MATH 101");
        course.setCourseName("Calculus");
        course.setCoursePdfPath("combined.pdf");
        course.setIsCombinedPdf(true);

        byte[] combined = pages(new String[] { "CSE 102 Programming", "Variables, conditions, loops and functions" },
                new String[] { "MATH 101 Calculus", "Limits, continuity, derivatives and integrals" });

        when(applicationRepo.findSelectedCourseByTrackingCodeAndCourseId("APP-1", 1)).thenReturn(course);
        when(fileStorageService.loadFile("combined.pdf")).thenReturn(new ByteArrayResource(combined));

        String shown = shownText();
        assertTrue(shown.contains("Limits"));
        assertFalse(shown.contains("Variables"));

        course.setCourseCode("PHY 101");
        course.setCourseName("Physics");
        assertTrue(shownText().contains("Variables"));

        course.setCourseCode("MATH 101");
        course.setIsCombinedPdf(false);
        assertTrue(shownText().contains("Variables"));

        course.setCoursePdfPath(null);
        mockMvc.perform(get("/api/applications/APP-1/pdfs/course-contents/1")).andExpect(status().isNotFound());
    }

    private String shownText() throws Exception {
        byte[] shown = mockMvc.perform(get("/api/applications/APP-1/pdfs/course-contents/1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        return pdfExtractionService.extractRawTextFromResource(new ByteArrayResource(shown));
    }

    @Test
    void commonMandatoryTargetCourseDoesNotRequirePdf() throws Exception {
        ErciyesCourse commonCourse = new ErciyesCourse();
        commonCourse.setCourseCode("TD 101");
        commonCourse.setCourseName("TÜRK DİLİ I");
        commonCourse.setCourseType(CourseType.COMMON_MANDATORY);
        commonCourse.setEcts(2.0);
        commonCourse.setSemesterNumber(1);

        when(erciyesRepo.findByCourseCodeandMaxAcademicYear("TD 101")).thenReturn(commonCourse);

        MockMultipartFile commonOnlyRequest = new MockMultipartFile("applicationRequestDto", "", "application/json", """
                {"transcriptRequestDto": {"firstName": "Test", "lastName": "Student", "university": "Test University"},
                 "transferType": "LATERAL_TRANSFER",
                 "courses": [
                   {"courseCode": "TURK 101", "courseName": "Türk Dili I", "semester": "2024-2025 Güz Dönemi",
                    "ects": 2, "grade": "AA", "targetCourseCode": "TD 101"}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/applications/validations").file(commonOnlyRequest).file(transcript()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.errors").isEmpty());

        mockMvc.perform(multipart("/api/applications/submissions").file(commonOnlyRequest).file(transcript()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackingCode").exists());

        List<SelectedCourse> courses = savedCourses();
        assertEquals(1, courses.size());
        assertNull(courses.get(0).getCoursePdfPath());
        assertFalse(courses.get(0).getIsCombinedPdf());
    }

    @Test
    void mixedApplicationSkipsCombinedPdfCheckForCommonMandatoryCourse() throws Exception {
        ErciyesCourse commonCourse = new ErciyesCourse();
        commonCourse.setCourseCode("TD 101");
        commonCourse.setCourseName("TÜRK DİLİ I");
        commonCourse.setCourseType(CourseType.COMMON_MANDATORY);
        commonCourse.setEcts(2.0);
        commonCourse.setSemesterNumber(1);

        when(erciyesRepo.findByCourseCodeandMaxAcademicYear("TD 101")).thenReturn(commonCourse);

        MockMultipartFile mixedRequest = new MockMultipartFile("applicationRequestDto", "", "application/json", """
                {"transcriptRequestDto": {"firstName": "Test", "lastName": "Student", "university": "Test University"},
                 "transferType": "LATERAL_TRANSFER",
                 "courses": [
                   {"courseCode": "CSE 102", "courseName": "Programming", "semester": "2024-2025 Güz Dönemi",
                    "ects": 5, "grade": "AA", "targetCourseCode": "BZ 111"},
                   {"courseCode": "TURK 101", "courseName": "Türk Dili I", "semester": "2024-2025 Güz Dönemi",
                    "ects": 2, "grade": "AA", "targetCourseCode": "TD 101"}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        MockMultipartFile combinedOnlyCse = combined("CSE 102 Programming",
                "Variables, conditions, loops and functions");

        mockMvc.perform(multipart("/api/applications/validations").file(mixedRequest).file(transcript())
                .file(combinedOnlyCse))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        mockMvc.perform(multipart("/api/applications/submissions").file(mixedRequest).file(transcript())
                .file(combinedOnlyCse))
                .andExpect(status().isOk());

        List<SelectedCourse> courses = savedCourses();
        assertEquals("combined_course_contents.pdf", courses.get(0).getCoursePdfPath());
        assertTrue(courses.get(0).getIsCombinedPdf());
        assertNull(courses.get(1).getCoursePdfPath());
        assertFalse(courses.get(1).getIsCombinedPdf());
    }

    @Test
    void addCourseAllowsMissingPdfOnlyForCommonMandatoryTargetCourse() throws Exception {
        Application existingApp = new Application();
        existingApp.setTrackingCode("APP-1");
        existingApp.setAcademicYear("2025-2026");
        existingApp.setSelectedCourses(new java.util.ArrayList<>());
        when(applicationRepo.findByTrackingCode("APP-1")).thenReturn(existingApp);

        ErciyesCourse commonCourse = new ErciyesCourse();
        commonCourse.setCourseCode("TD 101");
        commonCourse.setCourseType(CourseType.COMMON_MANDATORY);
        when(erciyesRepo.findByAcademicYearAndCourseCode("2025-2026", "TD 101")).thenReturn(commonCourse);

        ErciyesCourse mandatoryCourse = new ErciyesCourse();
        mandatoryCourse.setCourseCode("BZ 111");
        mandatoryCourse.setCourseType(CourseType.MANDATORY);
        when(erciyesRepo.findByAcademicYearAndCourseCode("2025-2026", "BZ 111")).thenReturn(mandatoryCourse);

        MockMultipartFile commonDto = new MockMultipartFile("selectedCourseRequestDto", "", "application/json", """
                {"courseCode": "TURK 101", "courseName": "Türk Dili I", "semester": "2024-2025 Güz Dönemi",
                 "ects": 2, "grade": "AA", "targetCourseCode": "TD 101"}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/applications/APP-1/courses").file(commonDto))
                .andExpect(status().isCreated());
        assertEquals(1, existingApp.getSelectedCourses().size());
        assertNull(existingApp.getSelectedCourses().get(0).getCoursePdfPath());

        MockMultipartFile mandatoryDto = new MockMultipartFile("selectedCourseRequestDto", "", "application/json", """
                {"courseCode": "CSE 102", "courseName": "Programming", "semester": "2024-2025 Güz Dönemi",
                 "ects": 5, "grade": "AA", "targetCourseCode": "BZ 111"}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/applications/APP-1/courses").file(mandatoryDto))
                .andExpect(status().isBadRequest());
    }

    private List<SelectedCourse> savedCourses() {
        ArgumentCaptor<Application> application = ArgumentCaptor.forClass(Application.class);
        verify(applicationRepo).save(application.capture());
        return application.getValue().getSelectedCourses();
    }

    private MockMultipartFile request() {
        return new MockMultipartFile("applicationRequestDto", "", "application/json", """
                {"transcriptRequestDto": {"firstName": "Test", "lastName": "Student", "university": "Test University"},
                 "transferType": "LATERAL_TRANSFER",
                 "courses": [
                   {"courseCode": "CSE 102", "courseName": "Programming", "semester": "2024-2025 Güz Dönemi",
                    "ects": 5, "grade": "AA", "targetCourseCode": "BZ 111"},
                   {"courseCode": "MATH 101", "courseName": "Calculus", "semester": "2024-2025 Güz Dönemi",
                    "ects": 6, "grade": "BB", "targetCourseCode": "MAT 111"}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private MockMultipartFile transcript() throws Exception {
        return new MockMultipartFile("transcriptFile", "transcript.pdf", "application/pdf", pdf("transcript"));
    }

    private MockMultipartFile combined(String... lines) throws Exception {
        return new MockMultipartFile("combinedCourseFile", "all.pdf", "application/pdf", pdf(lines));
    }

    private byte[] pdf(String... lines) throws Exception {
        return pages(lines);
    }

    static byte[] pages(String[]... pages) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String[] lines : pages) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.setLeading(18);
                    content.newLineAtOffset(50, 700);
                    for (String line : lines) {
                        content.showText(line);
                        content.newLine();
                    }
                    content.endText();
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}