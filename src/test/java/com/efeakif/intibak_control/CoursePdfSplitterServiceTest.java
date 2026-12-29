package com.efeakif.intibak_control;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.geom.Rectangle2D;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripperByArea;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import com.efeakif.intibak_control.service.document.CourseContentSplitterService;
import com.efeakif.intibak_control.service.document.CoursePdfSplitterService;

class CoursePdfSplitterServiceTest {

    private static final String HEADER = "Ders Kodu Ders Adi Teorik AKTS";

    private final CoursePdfSplitterService splitter = new CoursePdfSplitterService(
            new CourseContentSplitterService());

    @Test
    void returnsOnlyThePagesOfTheCourse() throws Exception {
        byte[] pdf = CombinedCoursePdfTest.pages(
                new String[] { "Tarih: 23", "Bilgisayar", HEADER, "CSE 102 Programming 3 5", "Variables and loops" },
                new String[] { "Week 9 Pointers and dynamic memory" },
                new String[] { "Tarih: 24", "Yil", "Bilgisayar", HEADER, "MATH 101 Calculus 4 6",
                        "Limits, derivatives and integrals" },
                new String[] { "Tarih: 25", "Fizik", HEADER, "PHY 101 Physics 4 6", "Kinematics, work and energy" });

        String programming = visibleText(pdf, "CSE 102", "Programming", 2);
        assertTrue(programming.contains("Tarih: 23"));
        assertTrue(programming.contains("Pointers"));
        assertFalse(programming.contains("Tarih: 24"));

        String math = visibleText(pdf, "MATH 101", "Calculus", 1);
        assertTrue(math.contains("Tarih: 24"));
        assertTrue(math.contains("Limits"));

        String physics = visibleText(pdf, "PHY 101", "Physics", 1);
        assertTrue(physics.contains("Kinematics"));
    }

    @Test
    void cropsTheOtherCoursesOnTheSamePage() throws Exception {
        byte[] pdf = CombinedCoursePdfTest.pages(
                new String[] { "CSE 102 Programming", "Variables, conditions, loops and functions",
                        "MATH 101 Calculus", "Limits, continuity, derivatives and integrals" },
                new String[] { "Week 12 Taylor series", "PHY 101 Physics",
                        "Kinematics, Newton laws, work and energy" });

        String programming = visibleText(pdf, "CSE 102", "Programming", 1);
        assertTrue(programming.contains("Variables"));
        assertFalse(programming.contains("Calculus"));

        String math = visibleText(pdf, "MATH 101", "Calculus", 2);
        assertTrue(math.contains("MATH 101"));
        assertTrue(math.contains("Limits"));
        assertTrue(math.contains("Taylor"));
        assertFalse(math.contains("Variables"));
        assertFalse(math.contains("Physics"));

        String physics = visibleText(pdf, "PHY 101", "Physics", 1);
        assertTrue(physics.contains("Newton"));
    }

    @Test
    void returnsEmptyWhenTheCourseIsNotInThePdf() throws Exception {
        byte[] pdf = CombinedCoursePdfTest.pages(
                new String[] { "CSE 102 Programming", "Variables, conditions, loops and functions" });

        assertTrue(splitter.splitCoursePdf(new ByteArrayResource(pdf), "HIST 101", "History").isEmpty());
    }

    private String visibleText(byte[] pdf, String code, String name, int pageCount) throws Exception {
        byte[] result = splitter.splitCoursePdf(new ByteArrayResource(pdf), code, name).orElseThrow()
                .getContentAsByteArray();

        try (PDDocument document = Loader.loadPDF(result)) {
            assertEquals(pageCount, document.getNumberOfPages());
            StringBuilder text = new StringBuilder();
            for (PDPage page : document.getPages()) {
                PDFTextStripperByArea stripper = new PDFTextStripperByArea();
                stripper.addRegion("visible", new Rectangle2D.Float(0, 0, page.getCropBox().getWidth(),
                        page.getCropBox().getHeight()));
                stripper.extractRegions(page);
                text.append(stripper.getTextForRegion("visible"));
            }
            return text.toString();
        }
    }
}