package com.efeakif.intibak_control.service.document;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.CourseType;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CurriculumPdfParserService {

    private static final Locale TR_LOCALE = Locale.forLanguageTag("tr");

    private static final Pattern HEADER_YEAR_PATTERN = Pattern.compile(
            "^(\\d{4})\\s+MÜFREDATI\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern SEMESTER_PATTERN = Pattern.compile(
            "^SINIF:\\s*(\\d+)\\s+DÖNEM:\\s*(GÜZ|BAHAR)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // Matches: <Code> <Name> <MufNo> <T> <P> <K> <AKTS> <Tip: Z|S> [optional PSDS/PSKM]
    private static final Pattern COURSE_LINE_PATTERN = Pattern.compile(
            "^([A-ZÇĞİÖŞÜ]{2,5}\\s+\\d{2,3})\\s+(.+?)\\s+(\\d{4})\\s+(\\d+)\\s+(\\d+)\\s+(\\d+(?:[.,]\\d+)?)\\s+(\\d+(?:[.,]\\d+)?)\\s+([ZS])(?:\\s+.*)?$");

    private final PdfExtractionService pdfExtractionService;

    public List<ErciyesCourse> parseCurriculum(MultipartFile pdfFile, String academicYearOverride) throws IOException {
        String rawText = pdfExtractionService.extractRawTextFromMultipart(pdfFile);
        return parseCurriculum(rawText, academicYearOverride);
    }

    public List<ErciyesCourse> parseCurriculum(String rawText) {
        return parseCurriculum(rawText, null);
    }

    public List<ErciyesCourse> parseCurriculum(String rawText, String academicYearOverride) {
        if (rawText == null || rawText.isBlank()) {
            return Collections.emptyList();
        }

        List<String> lines = rawText.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .toList();

        String resolvedAcademicYear = (academicYearOverride != null && !academicYearOverride.isBlank())
                ? academicYearOverride.strip()
                : extractAcademicYearFromHeader(lines);

        // Deduplicate by courseCode because 4th-year Fall/Spring elective pools list the same BS/MTH courses twice
        Map<String, ErciyesCourse> coursesByCode = new LinkedHashMap<>();

        int currentSemesterNumber = 0;
        String currentSemesterName = "";

        for (String line : lines) {
            Matcher semesterMatcher = SEMESTER_PATTERN.matcher(line);
            if (semesterMatcher.find()) {
                int yearClass = Integer.parseInt(semesterMatcher.group(1));
                String term = semesterMatcher.group(2).toUpperCase(TR_LOCALE);
                currentSemesterNumber = (yearClass - 1) * 2 + ("GÜZ".equals(term) ? 1 : 2);
                currentSemesterName = currentSemesterNumber + ". Yarıyıl";
                continue;
            }

            Matcher courseMatcher = COURSE_LINE_PATTERN.matcher(line);
            if (!courseMatcher.matches()) {
                continue;
            }

            String courseCode = courseMatcher.group(1).replaceAll("\\s+", " ").trim();
            if (courseCode.startsWith("SEÇ ")) {
                continue;
            }

            String courseName = courseMatcher.group(2).replaceAll("\\s+", " ").trim();
            String mufYear = courseMatcher.group(3);
            int theoryHours = Integer.parseInt(courseMatcher.group(4));
            int practiceHours = Integer.parseInt(courseMatcher.group(5));
            double localCredit = Double.parseDouble(courseMatcher.group(6).replace(',', '.'));
            double ects = Double.parseDouble(courseMatcher.group(7).replace(',', '.'));
            String tip = courseMatcher.group(8).toUpperCase(TR_LOCALE);

            String courseAcademicYear = resolvedAcademicYear != null
                    ? resolvedAcademicYear
                    : formatAcademicYear(Integer.parseInt(mufYear));

            ErciyesCourse course = new ErciyesCourse();
            course.setCourseCode(courseCode);
            course.setCourseName(courseName);
            course.setAcademicYear(courseAcademicYear);
            course.setTheoryHours(theoryHours);
            course.setPracticeHours(practiceHours);
            course.setLocalCredit(localCredit);
            course.setEcts(ects);
            course.setSemesterNumber(currentSemesterNumber);
            course.setSemesterName(currentSemesterName);
            course.setCourseType(resolveCourseType(courseCode, courseName, tip));

            coursesByCode.putIfAbsent(courseCode, course);
        }

        return new ArrayList<>(coursesByCode.values());
    }

    private String extractAcademicYearFromHeader(List<String> lines) {
        for (String line : lines) {
            Matcher matcher = HEADER_YEAR_PATTERN.matcher(line);
            if (matcher.find()) {
                int startYear = Integer.parseInt(matcher.group(1));
                return formatAcademicYear(startYear);
            }
        }
        return null;
    }

    private String formatAcademicYear(int startYear) {
        return startYear + "-" + (startYear + 1);
    }

    private CourseType resolveCourseType(String courseCode, String courseName, String tip) {
        if ("S".equals(tip)) {
            return CourseType.ELECTIVE;
        }

        String upperCode = courseCode.toUpperCase(TR_LOCALE);
        String upperName = courseName.toUpperCase(TR_LOCALE);

        // 2547 sayılı Kanun 5/ı common mandatory courses
        if (upperCode.startsWith("Aİ ")
                || upperCode.startsWith("TD ")
                || upperCode.startsWith("YD ")
                || upperName.contains("İŞ SAĞLIĞI VE GÜVENLİĞİ")) {
            return CourseType.COMMON_MANDATORY;
        }

        return CourseType.MANDATORY;
    }
}
