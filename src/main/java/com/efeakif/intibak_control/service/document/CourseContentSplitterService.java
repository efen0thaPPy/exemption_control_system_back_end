package com.efeakif.intibak_control.service.document;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;

@Service
public class CourseContentSplitterService {

    private static final Locale TR_LOCALE = Locale.forLanguageTag("tr");

    private static final int MIN_CONTENT_LENGTH = 30;

    private static final Pattern CODE_HEADING = Pattern.compile(
            "^(?:((?:DERS(?:IN)?|COURSE)(?:\\s+(?:KODU|ADI|CODE|NAME|TITLE|VE|AND)|\\s*/)*\\s*[:\\-–]?)\\s*|\\d{1,3}\\s*[.)]\\s*)?"
                    + "(([A-ZÇĞÖŞÜ]{2,8})[\\s.\\-]*\\d{2,6}[A-Z]?)(?=$|[\\s:;,()/|\\-–])(.*)$");

    private static final Pattern NAME_CODE_HEADING = Pattern.compile(
            "^(?:(?:DERS(?:IN)?\\s+ADI|COURSE\\s+(?:NAME|TITLE)|DERS|COURSE)\\s*[:\\-–]?\\s*|\\d{1,3}\\s*[.)]\\s*)?"
                    + "([A-ZÇĞÖŞÜ][^:;]*?)[\\s(\\[/|,\\-–]+(([A-ZÇĞÖŞÜ]{2,8})[\\s.\\-]*\\d{2,6}[A-Z]?)[)\\]]?"
                    + "(?:[\\s|+.,:/()\\-–]|\\d|\\b(?:[IVX]+|Z|S|T|U|L|TR|EN|GÜZ|BAHAR|FALL|SPRING|ZORUNLU|SEÇMELI"
                    + "|COMPULSORY|MANDATORY|ELECTIVE|YARIYIL|DÖNEM|SEMESTER|AKTS|ECTS|KREDI|CREDITS?|TÜRKÇE"
                    + "|INGILIZCE|TURKISH|ENGLISH|LISANS)\\b)*$");

    private static final Pattern LABELED_CODE = Pattern.compile(
            "^(?:DERS(?:IN)?\\s+KODU|COURSE\\s+CODE)\\s*[:\\-–]\\s*(\\S*\\d.*)$");

    private static final Pattern PREREQUISITE = Pattern.compile("(?:[ÖO]N|YAN)\\s*KO[ŞS]UL|REQUISITE");

    private static final Pattern YEAR = Pattern.compile("[A-ZÇĞÖŞÜ]+\\s+(?:19|20)\\d{2}");

    private static final Pattern NAME_HEADING = Pattern.compile(
            "^(?:DERS(?:IN)?\\s+ADI|COURSE\\s+(?:NAME|TITLE)|DERS|COURSE)\\s*[:\\-–]\\s*(.+)$");

    private static final Pattern PREREQUISITE_TITLE = Pattern.compile(
            "(?:(?:[ÖO]N|YAN)\\s*KO[ŞS]UL\\S*|(?:PRE|CO)-?\\s?REQUISITE\\S*)(?:\\s+DERS\\S*)?\\s*:?$");

    private static final Pattern TABLE_HEADER = Pattern.compile(
            "^(?:(?:DERS(?:IN)? KODU|COURSE CODE|KODU?|CODE)\\b(?!.*\\d)|(?:DERS(?:IN)? ADI|COURSE NAME)\\b(?!.*[\\d:])).*$");

    private static final Set<String> NOT_COURSE_PREFIXES = Set.of("HAFTA", "WEEK", "BÖLÜM", "CHAPTER", "ÜNITE", "UNIT",
            "KONU", "TOPIC", "SAYFA", "PAGE", "ISBN", "ISSN", "AKTS", "ECTS", "KREDI", "CREDIT", "TOPLAM", "TOTAL",
            "YIL", "YEAR", "GÜZ", "BAHAR", "FALL", "SPRING", "SUMMER", "OCAK", "ŞUBAT", "MART", "NISAN", "MAYIS",
            "HAZIRAN", "TEMMUZ", "AĞUSTOS", "EYLÜL", "EKIM", "KASIM", "ARALIK", "JANUARY", "FEBRUARY", "MARCH",
            "APRIL", "MAY", "JUNE", "JULY", "AUGUST", "OCTOBER", "NOVEMBER", "DECEMBER", "UTF", "IEEE", "ISO", "IEC",
            "RFC", "INTEL", "WINDOWS", "ÖDEV", "VIZE", "FINAL", "QUIZ", "SINAV", "PROJE", "SUNUM", "SEMINER", "RAPOR",
            "UYGULAMA", "ORTALAMA", "HOMEWORK", "MIDTERM", "EXAM", "PROJECT", "REPORT");

    private static final int MAX_LEAD = 6;

    public record CourseSection(int start, int end, int lead) {
    }

    public Optional<String> findCourseContent(String text, String courseCode, String courseName) {

        if (text == null || text.isBlank())
            return Optional.empty();

        List<String> lines = text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();

        return findCourseSection(lines, courseCode, courseName)
                .map(section -> String.join("\n", lines.subList(section.start(), section.end())));

    }

    public Optional<CourseSection> findCourseSection(List<String> lines, String courseCode, String courseName) {

        List<String> normalizedLines = lines.stream().map(this::normalize).toList();

        String code = cleanCode(courseCode);
        String name = cleanName(courseName);

        Optional<CourseSection> section = findByCode(lines, normalizedLines, code, name);

        if (section.isEmpty() && !name.isEmpty())
            section = findByCode(lines, normalizedLines, findCodeByName(lines, normalizedLines, name), name);

        if (section.isEmpty() && !name.isEmpty())
            section = findByName(lines, normalizedLines, name);

        return section;

    }

    public int findHeadingTop(List<String> lines, int index) {

        int top = index;
        while (top > 0 && (TABLE_HEADER.matcher(normalize(lines.get(top - 1))).matches()
                || NAME_HEADING.matcher(normalize(lines.get(top - 1))).matches()))
            top--;

        return top;

    }

    private Optional<CourseSection> findByCode(List<String> lines, List<String> normalizedLines, String code, String name) {

        if (code.isEmpty())
            return Optional.empty();

        Map<String, String> listedCourses = findListedCourses(normalizedLines);
        Set<String> headingShapes = IntStream.range(0, lines.size())
                .filter(i -> code.equals(nameHeadingCode(lines, normalizedLines, i)))
                .mapToObj(i -> headingShape(normalizedLines.get(i))).collect(Collectors.toSet());

        return findLongestSection(lines, normalizedLines,
                i -> code.equals(headingCode(normalizedLines, i, true)),
                i -> isOtherCode(headingCode(normalizedLines, i, true), code)
                        || isOtherLabeledCode(normalizedLines.get(i), code),
                code, name)
                .or(() -> findLongestSection(lines, normalizedLines,
                        i -> code.equals(headingCode(normalizedLines, i, false)),
                        i -> isOtherCode(headingCode(normalizedLines, i, false), code)
                                || isOtherListedCourse(lines, normalizedLines, i, listedCourses, code),
                        code, name))
                .or(() -> findLongestSection(lines, normalizedLines,
                        i -> code.equals(nameHeadingCode(lines, normalizedLines, i)),
                        i -> isOtherCode(nameHeadingCode(lines, normalizedLines, i), code)
                                && headingShapes.contains(headingShape(normalizedLines.get(i))),
                        code, name))
                .or(() -> findByListedName(lines, normalizedLines, listedCourses, code));

    }

    private Optional<CourseSection> findByListedName(List<String> lines, List<String> normalizedLines,
            Map<String, String> listedCourses, String code) {

        String name = listedCourses.get(code);

        if (name == null)
            return Optional.empty();

        Predicate<Integer> isOtherCourse = i -> isOtherListedName(normalizedLines, i, listedCourses, code);

        if (IntStream.range(0, lines.size()).noneMatch(isOtherCourse::test))
            return Optional.empty();

        return findLongestSection(lines, normalizedLines,
                i -> name.equals(withoutNumber(normalizedLines.get(i))), isOtherCourse, "", name);

    }

    private Map<String, String> findListedCourses(List<String> normalizedLines) {

        Map<String, String> listedCourses = new HashMap<>();

        for (int i = 0; i < normalizedLines.size(); i++) {
            String code = headingCode(normalizedLines, i, false);
            if (code == null)
                continue;

            Matcher matcher = CODE_HEADING.matcher(normalizedLines.get(i));
            if (matcher.matches())
                listedCourses.putIfAbsent(code, matcher.group(4)
                        .replaceFirst("^[\\s:;,()/|\\-–]+", "")
                        .replaceFirst("(?:[\\s.…]+[\\d.,+]*)+$", ""));
        }
        return listedCourses;

    }

    private boolean isOtherCode(String headingCode, String code) {
        return headingCode != null && !headingCode.equals(code);
    }

    private boolean isOtherLabeledCode(String normalizedLine, String code) {

        Matcher matcher = LABELED_CODE.matcher(normalizedLine);
        return matcher.matches() && !compact(matcher.group(1)).startsWith(code);

    }

    private boolean isOtherListedCourse(List<String> lines, List<String> normalizedLines, int index,
            Map<String, String> listedCourses, String code) {

        String headingCode = nameHeadingCode(lines, normalizedLines, index);

        return (isOtherCode(headingCode, code) && listedCourses.containsKey(headingCode))
                || isOtherListedName(normalizedLines, index, listedCourses, code);

    }

    private boolean isOtherListedName(List<String> normalizedLines, int index, Map<String, String> listedCourses,
            String code) {

        String line = withoutNumber(normalizedLines.get(index));

        return line.length() > 3 && !line.equals(listedCourses.get(code)) && listedCourses.containsValue(line)
                && !isPrerequisite(normalizedLines, index);

    }

    private String nameHeadingCode(List<String> lines, List<String> normalizedLines, int index) {

        String line = normalizedLines.get(index);
        Matcher matcher = NAME_CODE_HEADING.matcher(line);

        if (!matcher.matches() || NOT_COURSE_PREFIXES.contains(matcher.group(3))
                || YEAR.matcher(matcher.group(2)).matches() || PREREQUISITE.matcher(line).find()
                || CODE_HEADING.matcher(line).matches() || !isTitle(lines.get(index))
                || isPrerequisite(normalizedLines, index))
            return null;

        return compact(matcher.group(2));

    }

    private String headingShape(String normalizedLine) {

        Matcher matcher = NAME_CODE_HEADING.matcher(normalizedLine);

        if (!matcher.matches())
            return "";

        String separator = normalizedLine.substring(matcher.end(1), matcher.start(2)).replaceAll("\\s", "");
        boolean hasDetails = normalizedLine.substring(matcher.end(2)).matches(".*[\\p{L}\\d].*");
        return separator + hasDetails;

    }

    private boolean isTitle(String line) {
        return Arrays.stream(line.split("[^\\p{L}]+"))
                .noneMatch(word -> word.length() > 3 && Character.isLowerCase(word.charAt(0)));
    }

    private String withoutNumber(String normalizedLine) {
        return normalizedLine.replaceFirst("^\\d{1,3}\\s*[.)]\\s*", "");
    }

    private Optional<CourseSection> findByName(List<String> lines, List<String> normalizedLines, String name) {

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

    private Optional<CourseSection> findLongestSection(List<String> lines, List<String> normalizedLines,
            Predicate<Integer> isStart, Predicate<Integer> isOtherCourse, String code, String name) {

        CourseSection longest = null;
        int longestLength = 0;

        for (int start = 0; start < lines.size(); start++) {
            if (!isStart.test(start))
                continue;

            int end = start + 1;
            while (end < lines.size() && !isOtherCourse.test(end))
                end++;

            int length = lines.subList(start, end).stream().mapToInt(line -> line.length() + 1).sum();
            String normalizedSection = normalizedLines.subList(start, end).stream()
                    .filter(line -> !TABLE_HEADER.matcher(line).matches()).collect(Collectors.joining(" "));

            if (normalizedSection.replaceAll("[.…]{2,}", "").length() - code.length() - name.length() >= MIN_CONTENT_LENGTH
                    && length > longestLength) {
                int lead = 0;
                while (lead < MAX_LEAD && start - lead > 0 && !isOtherCourse.test(start - lead - 1))
                    lead++;

                longest = new CourseSection(start, end, lead);
                longestLength = length;
            }

            start = end - 1;
        }
        return Optional.ofNullable(longest);

    }

    private String findCodeByName(List<String> lines, List<String> normalizedLines, String name) {

        for (String line : normalizedLines) {
            Matcher matcher = CODE_HEADING.matcher(line);
            if (matcher.matches() && !NOT_COURSE_PREFIXES.contains(matcher.group(3))
                    && startsWithName(matcher.group(4).replaceFirst("^[\\s:;,()/|\\-–]+", ""), name))
                return compact(matcher.group(2));
        }

        for (int i = 0; i < normalizedLines.size(); i++) {
            Matcher matcher = NAME_CODE_HEADING.matcher(normalizedLines.get(i));
            String code = nameHeadingCode(lines, normalizedLines, i);
            if (code != null && matcher.matches() && startsWithName(matcher.group(1), name))
                return code;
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

    private boolean isPrerequisite(List<String> normalizedLines, int index) {

        for (int i = index - 1; i >= 0; i--) {
            String line = normalizedLines.get(i);

            if (PREREQUISITE_TITLE.matcher(line).find())
                return true;

            if (!TABLE_HEADER.matcher(line).matches() && !CODE_HEADING.matcher(line).matches()
                    && !NAME_CODE_HEADING.matcher(line).matches())
                return false;
        }
        return false;

    }

    private boolean startsWithName(String text, String name) {

        if (!text.startsWith(name))
            return false;

        String rest = text.substring(name.length());
        return rest.isEmpty()
                || (!Character.isLetterOrDigit(rest.charAt(0)) && !rest.matches("\\s+(?:[IVX]+\\b.*|\\d)"));

    }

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
