package com.efeakif.intibak_control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.efeakif.intibak_control.dto.internal.StudentCourseDto;
import com.efeakif.intibak_control.entity.Application;
import com.efeakif.intibak_control.entity.CommitteeExemptionReport;
import com.efeakif.intibak_control.entity.SelectedCourse;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ExemptionRepo;
import com.efeakif.intibak_control.service.AiService;
import com.efeakif.intibak_control.service.ApplicationService;
import com.efeakif.intibak_control.service.ErciyesCourseService;
import com.efeakif.intibak_control.service.ExemptionService;
import com.efeakif.intibak_control.service.ai.LLMService;
import com.efeakif.intibak_control.service.ai.VectorStoreService;
import com.efeakif.intibak_control.service.document.CourseContentSplitterService;
import com.efeakif.intibak_control.service.document.FileStorageService;
import com.efeakif.intibak_control.service.document.PdfExtractionService;

class ExemptionServiceTest {

    private PdfExtractionService pdfExtractionService;
    private LLMService llmService;
    private ApplicationService applicationService;
    private AiService aiService;
    private ExemptionRepo exemptionRepo;
    private VectorStoreService vectorStoreService;
    private FileStorageService fileStorageService;
    private CourseContentSplitterService courseContentSplitterService;
    private ErciyesCourseService erciyesCourseService;
    private ExemptionService exemptionService;

    @BeforeEach
    void setUp() {
        pdfExtractionService = mock(PdfExtractionService.class);
        llmService = mock(LLMService.class);
        applicationService = mock(ApplicationService.class);
        aiService = mock(AiService.class);
        exemptionRepo = mock(ExemptionRepo.class);
        vectorStoreService = mock(VectorStoreService.class);
        fileStorageService = mock(FileStorageService.class);
        courseContentSplitterService = mock(CourseContentSplitterService.class);
        erciyesCourseService = mock(ErciyesCourseService.class);

        exemptionService = new ExemptionService(
                pdfExtractionService,
                llmService,
                applicationService,
                aiService,
                exemptionRepo,
                vectorStoreService,
                fileStorageService,
                courseContentSplitterService,
                erciyesCourseService,
                new Mapper());
    }

    @Test
    void exemptCourse_rejectsWhenSelectedCourseTypeIsCommonMandatory() {
        Application application = new Application();
        application.setAcademicYear("2025-2026");

        SelectedCourse course = new SelectedCourse();
        course.setId(10L);
        course.setCourseCode("TD 101");
        course.setCourseName("Türk Dili I");
        course.setCourseType(CourseType.COMMON_MANDATORY);

        when(applicationService.findByTrackingCode("APP-1")).thenReturn(application);
        when(applicationService.getStudentCourse("APP-1", 10L)).thenReturn(new StudentCourseDto(null, course));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> exemptionService.exemptCourse("APP-1", 10L));

        assertEquals("AI exemption evaluation cannot be run for common mandatory courses", ex.getMessage());
        verifyNoInteractions(exemptionRepo, fileStorageService, pdfExtractionService, aiService, vectorStoreService,
                llmService);
    }

    @Test
    void exemptCourse_rejectsWhenTargetErciyesCourseIsCommonMandatory() {
        Application application = new Application();
        application.setAcademicYear("2025-2026");

        CommitteeExemptionReport report = new CommitteeExemptionReport();
        report.setTargetCourseCode("Aİ 101");

        SelectedCourse course = new SelectedCourse();
        course.setId(11L);
        course.setCourseCode("ATA 101");
        course.setCourseName("Atatürk İlkeleri");
        course.setCourseType(null);
        course.setCourseExemptionReport(report);

        when(applicationService.findByTrackingCode("APP-1")).thenReturn(application);
        when(applicationService.getStudentCourse("APP-1", 11L)).thenReturn(new StudentCourseDto(null, course));
        when(erciyesCourseService.findCourseType("2025-2026", "Aİ 101")).thenReturn(CourseType.COMMON_MANDATORY);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> exemptionService.exemptCourse("APP-1", 11L));

        assertEquals("AI exemption evaluation cannot be run for common mandatory courses", ex.getMessage());
        verifyNoInteractions(exemptionRepo, fileStorageService, pdfExtractionService, aiService, vectorStoreService,
                llmService);
    }
}
