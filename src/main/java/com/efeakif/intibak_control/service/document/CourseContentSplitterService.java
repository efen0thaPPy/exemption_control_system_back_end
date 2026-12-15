package com.efeakif.intibak_control.service.document;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

/**
 * Finds the part that belongs to a single course in a pdf that has the contents
 * of all courses.
 */
@Service
public class CourseContentSplitterService {

    private static final Locale TR_LOCALE = Locale.forLanguageTag("tr");

    // a section shorter than this (without its code and name) is only a table row
    private static final int MIN_CONTENT_LENGTH = 30;

    // Matches: [Ders Kodu: | 1.] <Code> <rest of the line>
    private static final Pattern CODE_HEADING = Pattern.compile(
            "^(?:((?:DERS(?:IN)?|COURSE)(?:\\s+(?:KODU|ADI|CODE|NAME|TITLE|VE|AND)|\\s*/)*\\s*[:\\-–]?)\\s*|\\d{1,3}\\s*[.)]\\s*)?"
                    + "(([A-ZÇĞÖŞÜ]{2,8})[\\s.\\-]*\\d{2,6}[A-Z]?)(?=$|[\\s:;,()/|\\-–])(.*)$");

    // Matches: Ders Adı: <Name>
    private static final Pattern NAME_HEADING = Pattern.compile(
            "^(?:DERS(?:IN)?\\s+ADI|COURSE\\s+(?:NAME|TITLE)|DERS|COURSE)\\s*[:\\-–]\\s*(.+)$");

    // Matches a prerequisite title without a value, its courses are on the next lines
    private static final Pattern PREREQUISITE_TITLE = Pattern.compile(
            "(?:(?:[ÖO]N|YAN)\\s*KO[ŞS]UL\\S*|(?:PRE|CO)-?\\s?REQUISITE\\S*)(?:\\s+DERS\\S*)?\\s*:?$");

    private static final Pattern TABLE_HEADER = Pattern.compile("^(?:DERS(?:IN)? KODU|COURSE CODE|KODU?|CODE)\\b(?!.*\\d).*$");

    private static final Set<String> NOT_COURSE_PREFIXES = Set.of("HAFTA", "WEEK", "BÖLÜM", "CHAPTER", "ÜNITE", "UNIT",
            "KONU", "TOPIC", "SAYFA", "PAGE", "ISBN", "ISSN", "AKTS", "ECTS", "KREDI", "CREDIT", "TOPLAM", "TOTAL",
            "YIL", "YEAR", "GÜZ", "BAHAR", "FALL", "SPRING", "SUMMER", "OCAK", "ŞUBAT", "MART", "NISAN", "MAYIS",
            "HAZIRAN", "TEMMUZ", "AĞUSTOS", "EYLÜL", "EKIM", "KASIM", "ARALIK", "JANUARY", "FEBRUARY", "MARCH",
            "APRIL", "MAY", "JUNE", "JULY", "AUGUST", "OCTOBER", "NOVEMBER", "DECEMBER");

    public Optional<String> findCourseContent(String text, String courseCode, String courseName) {

        if (text == null || text.isBlank())
            return Optional.empty();

        List<String> lines = text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        List<String> normalizedLines = lines.stream().map(this::normalize).toList();

        String code = cleanCode(courseCode);
        String name = cleanName(courseName);

        Optional<String> content = findByCode(lines, normalizedLines, code, name);

        // the pdf might use a different code than the transcript
        if (content.isEmpty() && !name.isEmpty())
            content = findByCode(lines, normalizedLines, findCodeByName(normalizedLines, name), name);

        if (content.isEmpty() && !name.isEmpty())
            content = findByName(lines, normalizedLines, name);

        return content;

    }

    private Optional<String> findByCode(List<String> lines, List<String> normalizedLines, String code, String name) {

        if (code.isEmpty())
            return Optional.empty();

        // headings like "Ders Kodu: CSE 102" are more reliable than lines that only
        // start with a code (table of contents, prerequisites)
        for (boolean labeled : new boolean[] { true, false }) {

            Optional<String> content = findLongestSection(lines, normalizedLines,
                    i -> code.equals(headingCode(normalizedLines, i, labeled)),
                    i -> {
                        String headingCode = headingCode(normalizedLines, i, labeled);
                        return headingCode != null && !headingCode.equals(code);
                    }, code, name);

            if (content.isPresent())
                return content;
        }
        return Optional.empty();

    }

    private Optional<String> findByName(List<String> lines, List<String> normalizedLines, String name) {

        return findLongestSection(lines, normalizedLines,
                i -> {
                    Matcher matcher = NAME_HEADING.matcher(normalizedLines.get(i));
                    return matcher.matches() && startsWithName(matcher.group(1), name);
                },
                i -> {
                    Matcher matcher = NAME_HEADING.matcher(normalizedLines.get(i));
                    return matcher.matches() && !startsWithName(matcher.group(1), name);
                }, "", name);

    }

    private Optional<String> findLongestSection(List<String> lines, List<String> normalizedLines,
            Predicate<Integer> isStart, Predicate<Integer> isOtherCourse, String code, String name) {

        String longest = "";

        for (int start = 0; start < lines.size(); start++) {
            if (!isStart.test(start))
                continue;

            int end = start + 1;
            while (end < lines.size() && !isOtherCourse.test(end))
                end++;

            String section = String.join("\n", lines.subList(start, end));
            String normalizedSection = String.join(" ", normalizedLines.subList(start, end));

            if (normalizedSection.length() - code.length() - name.length() >= MIN_CONTENT_LENGTH
                    && section.length() > longest.length())
                longest = section;

            start = end - 1;
        }
        return longest.isEmpty() ? Optional.empty() : Optional.of(longest);

    }

    private String findCodeByName(List<String> normalizedLines, String name) {

        for (String line : normalizedLines) {
            Matcher matcher = CODE_HEADING.matcher(line);
            if (matcher.matches() && !NOT_COURSE_PREFIXES.contains(matcher.group(3))
                    && startsWithName(matcher.group(4).replaceFirst("^[\\s:;,()/|\\-–]+", ""), name))
                return compact(matcher.group(2));
        }
        return "";

    }

    private String headingCode(List<String> normalizedLines, int index, boolean labeled) {

        Matcher matcher = CODE_HEADING.matcher(normalizedLines.get(index));

        if (!matcher.matches() || NOT_COURSE_PREFIXES.contains(matcher.group(3)))
            return null;

        if ((matcher.group(1) != null) != labeled)
            return null;

        if (!labeled && isPrerequisite(normalizedLines, index))
            return null;

        return compact(matcher.group(2));

    }

    // a prerequisite table lists other courses in the middle of a course's content
    private boolean isPrerequisite(List<String> normalizedLines, int index) {

        for (int i = index - 1; i >= 0; i--) {
            String line = normalizedLines.get(i);

            if (PREREQUISITE_TITLE.matcher(line).find())
                return true;

            if (!TABLE_HEADER.matcher(line).matches() && !CODE_HEADING.matcher(line).matches())
                return false;
        }
        return false;

    }

    private boolean startsWithName(String text, String name) {

        if (!text.startsWith(name))
            return false;

        // "Fizik" must not match "Fizik II" or "Fizikokimya"
        String rest = text.substring(name.length());
        return rest.isEmpty()
                || (!Character.isLetterOrDigit(rest.charAt(0)) && !rest.matches("\\s+(?:[IVX]+\\b.*|\\d)"));

    }

    // "103051_BZ 111" -> "BZ111", "*CSE 102/1" -> "CSE102"
    private String cleanCode(String courseCode) {

        if (courseCode == null)
            return "";

        String code = compact(normalize(courseCode).replaceFirst("^.*_", "").replaceFirst("/\\d+$", ""));

        return code.matches("[A-ZÇĞÖŞÜ]{2,8}\\d{2,6}[A-Z]?") ? code : "";

    }

    private String cleanName(String courseName) {
        return courseName == null ? "" : normalize(courseName.replaceAll("\\(.*?\\)", ""));
    }

    private String compact(String code) {
        return code.replaceAll("[\\s.\\-*]", "");
    }

    private String normalize(String text) {
        return text.trim()
                .replaceAll("\\s+", " ")
                .toUpperCase(TR_LOCALE)
                .replace("İ", "I");
    }

}
