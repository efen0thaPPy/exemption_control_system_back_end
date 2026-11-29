package com.efeakif.intibak_control.service.seeding.pdfparsing;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.entity.ErciyesWeeklyContent;
import com.efeakif.intibak_control.repository.ErciyesCourseRepo;
import com.efeakif.intibak_control.service.ai.VectorStoreService;
import com.efeakif.intibak_control.service.document.CurriculumPdfParserService;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ErciyesCurriculumSeederService {

    private final CurriculumPdfParserService curriculumPdfParserService;
    private final ErciyesCourseRepo erciyesCourseRepo;
    private final VectorStoreService vectorStoreService;

    @Transactional
    public List<ErciyesCourse> seedPdf(MultipartFile multipartFile) throws IOException {
        List<ErciyesCourse> parsedCourses = curriculumPdfParserService.parseCurriculum(multipartFile, null);
        List<ErciyesCourse> latestCourses = erciyesCourseRepo.findByMaxAcademicYear();

        Map<String, ErciyesCourse> latestByName = new HashMap<>();
        Map<String, ErciyesCourse> latestByCode = new HashMap<>();
        for (ErciyesCourse latest : latestCourses) {
            latestByName.putIfAbsent(normalize(latest.getCourseName()), latest);
            latestByCode.putIfAbsent(latest.getCourseCode(), latest);
        }

        // Pass 1: match by normalized course name and track which latest courses are claimed
        Set<String> claimedLatestCodes = new HashSet<>();
        Map<ErciyesCourse, ErciyesCourse> matchedPairs = new HashMap<>();

        for (ErciyesCourse parsed : parsedCourses) {
            ErciyesCourse match = latestByName.get(normalize(parsed.getCourseName()));
            if (match != null) {
                matchedPairs.put(parsed, match);
                claimedLatestCodes.add(match.getCourseCode());
            }
        }

        // Pass 2: safe fallback by courseCode (only if that latest course wasn't already claimed by name)
        for (ErciyesCourse parsed : parsedCourses) {
            if (matchedPairs.containsKey(parsed)) {
                continue;
            }
            ErciyesCourse match = latestByCode.get(parsed.getCourseCode());
            if (match != null && !claimedLatestCodes.contains(match.getCourseCode())) {
                matchedPairs.put(parsed, match);
                claimedLatestCodes.add(match.getCourseCode());
            }
        }

        // Save all parsed courses and attach existing weeklyContents where available
        List<ErciyesCourse> savedCourses = new ArrayList<>();
        for (ErciyesCourse parsed : parsedCourses) {
            ErciyesCourse existing = erciyesCourseRepo.findByAcademicYearAndCourseCode(
                    parsed.getAcademicYear(), parsed.getCourseCode());
            if (existing != null) {
                continue;
            }

            ErciyesCourse match = matchedPairs.get(parsed);
            if (match != null && match.getWeeklyContents() != null && !match.getWeeklyContents().isEmpty()) {
                parsed.setWeeklyContents(new ArrayList<>(match.getWeeklyContents()));
                ErciyesCourse saved = erciyesCourseRepo.save(parsed);
                vectorStoreService.saveVector(saved);
                savedCourses.add(saved);
            } else {
                ErciyesCourse saved = erciyesCourseRepo.save(parsed);
                savedCourses.add(saved);
                System.out.println(String.format("No weekly contents linked for: %s - %s (%s)",
                        parsed.getCourseCode(), parsed.getCourseName(), parsed.getAcademicYear()));
            }
        }

        return savedCourses;
    }

    private String normalize(String text) {
        return text.replaceAll("\\(.*?\\)", "")
                .trim()
                .replaceAll("\\s+", " ")
                .toUpperCase(Locale.forLanguageTag("tr"))
                .replace("İ", "I");
    }

}
