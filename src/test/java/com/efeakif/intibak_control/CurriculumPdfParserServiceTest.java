package com.efeakif.intibak_control;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.service.document.CurriculumPdfParserService;
import com.efeakif.intibak_control.service.document.PdfExtractionService;

class CurriculumPdfParserServiceTest {

    private final CurriculumPdfParserService parser = new CurriculumPdfParserService(new PdfExtractionService());

    private static final String CURRICULUM_2024 = """
            2024 MÜFREDATI  MÜHENDİSLİK FAKÜLTESİ / BİLGİSAYAR MÜHENDİSLİĞİ EĞİTİM PLANI
            SINIF: 1 DÖNEM: GÜZ Kısaltmalar: PSDS: Paketten Seçilecek Ders Sayısı
            PSKM: Paketten Seçilecek Kredi Miktarı
            Ders Kodu Ders Adı (Türkçe) Müf.No T P K AKTS Tip Op. PSDS PSKM
            Aİ 101 ATATÜRK İLKELERİ VE İNKILAP TARİHİ-I 2024 2 0 2 2 Z
            BZ 101 INTRODUCTION TO COMPUTER ENGINEERING 2024 2 0 2 2 Z
            BZ 105 LİNEER CEBİR 2024 3 0 3 3 Z
            BZ 111 BİLGİSAYAR PROGRAMLAMA I 2024 4 0 5 5 Z
            BZ 113 İLETİŞİM VE SUNUM TEKNİKLERİ 2024 2 0 2 2 Z
            MAT 111 MATEMATIK I 2024 4 0 6 6 Z
            PHYS 119 PHYSICS I 2024 3 1 6 6 Z
            TD 101 TÜRK DİLİ I 2024 2 0 2 2 Z
            YD 101 ENGLISH FOR COMPUTER ENGINEERING I 2024 2 0 2 2 Z
            K R E D İ    T O P L A M I 30 / 30 30
            SINIF: 2 DÖNEM: GÜZ Kısaltmalar: PSDS: Paketten Seçilecek Ders Sayısı
            BZ 211 İŞ SAĞLIĞI VE GÜVENLİĞİ I 2024 2 0 2 2 Z
            SINIF: 4 DÖNEM: GÜZ Kısaltmalar: PSDS: Paketten Seçilecek Ders Sayısı
            BZ 403 COMPUTER ARCHITECTURE 2024 3 0 4 4 Z
            SEÇ 7 SEÇMELİ DERSLER (GÜZ) 2024 2 0 3 3 S 5
            BS 403 BİYOMEDİKAL MÜHENDİSLİĞİ TEMELLERİ 2024 2 0 3 3 S
            MTH 10 RCOS++ İŞLETİM SİSTEMİ VE UYGULAMALARI 2024 2 0 3 3 S
            SINIF: 4 DÖNEM: BAHAR Kısaltmalar: PSDS: Paketten Seçilecek Ders Sayısı
            BZ 410 OPTİMİZASYON ALGORİTMALARI 2024 2 0 4 4 Z
            SEÇ 8 SEÇMELİ DERSLER (BAHAR) 2024 2 0 3 3 S 5
            BS 403 BİYOMEDİKAL MÜHENDİSLİĞİ TEMELLERİ 2024 2 0 3 3 S
            MTH 10 RCOS++ İŞLETİM SİSTEMİ VE UYGULAMALARI 2024 2 0 3 3 S
            """;

    private static final String CURRICULUM_2023 = """
            2023 MÜFREDATI  MÜHENDİSLİK FAKÜLTESİ / BİLGİSAYAR MÜHENDİSLİĞİ EĞİTİM PLANI
            SINIF: 1 DÖNEM: BAHAR Kısaltmalar: PSDS: Paketten Seçilecek Ders Sayısı
            BZ 104 İŞ SAĞLIĞI VE GÜVENLİĞİ I 2023 2 0 2 2 Z
            BZ 106 DISCRETE MATHEMATICS 2023 3 0 3 3 Z
            PHYS 120 PHYSICS II 2023 3 1 6 6 Z
            SINIF: 2 DÖNEM: BAHAR Kısaltmalar: PSDS: Paketten Seçilecek Ders Sayısı
            BZ 212 ELECTRICAL AND ELECTRONIC CIRCUITS LABORATORY 2023 0 2 2 2 Z
            BZ 216 ENGLISH FOR COMPUTER ENGINEERING II 2023 2 0 2 2 Z
            """;

    @Test
    void parses2024CurriculumAndDeduplicatesElectives() {
        List<ErciyesCourse> courses = parser.parseCurriculum(CURRICULUM_2024);

        // 9 sem1 + 1 sem3 + 3 sem7 (BZ 403, BS 403, MTH 10) + 1 sem8 (BZ 410) = 14 unique courses
        // SEÇ 7, SEÇ 8 skipped; duplicate BS 403 and MTH 10 deduplicated
        assertEquals(14, courses.size());

        Map<String, ErciyesCourse> byCode = courses.stream()
                .collect(Collectors.toMap(ErciyesCourse::getCourseCode, Function.identity()));

        ErciyesCourse phys = byCode.get("PHYS 119");
        assertNotNull(phys);
        assertEquals("2024-2025", phys.getAcademicYear());
        assertEquals(1, phys.getSemesterNumber());
        assertEquals("1. Yarıyıl", phys.getSemesterName());
        assertEquals(3, phys.getTheoryHours());
        assertEquals(1, phys.getPracticeHours());
        assertEquals(6.0, phys.getLocalCredit());
        assertEquals(6.0, phys.getEcts());
        assertEquals(CourseType.MANDATORY, phys.getCourseType());

        assertEquals(CourseType.COMMON_MANDATORY, byCode.get("Aİ 101").getCourseType());
        assertEquals(CourseType.COMMON_MANDATORY, byCode.get("TD 101").getCourseType());
        assertEquals(CourseType.COMMON_MANDATORY, byCode.get("YD 101").getCourseType());
        assertEquals(CourseType.COMMON_MANDATORY, byCode.get("BZ 211").getCourseType());
        assertEquals(3, byCode.get("BZ 211").getSemesterNumber());

        assertEquals(CourseType.ELECTIVE, byCode.get("BS 403").getCourseType());
        assertEquals(CourseType.ELECTIVE, byCode.get("MTH 10").getCourseType());
        assertEquals(8, byCode.get("BZ 410").getSemesterNumber());
        assertFalse(byCode.containsKey("SEÇ 7"));
        assertFalse(byCode.containsKey("SEÇ 8"));
    }

    @Test
    void parses2023CurriculumAccurately() {
        List<ErciyesCourse> courses = parser.parseCurriculum(CURRICULUM_2023);
        assertEquals(5, courses.size());

        Map<String, ErciyesCourse> byCode = courses.stream()
                .collect(Collectors.toMap(ErciyesCourse::getCourseCode, Function.identity()));

        ErciyesCourse isg = byCode.get("BZ 104");
        assertEquals("2023-2024", isg.getAcademicYear());
        assertEquals(2, isg.getSemesterNumber());
        assertEquals(CourseType.COMMON_MANDATORY, isg.getCourseType());

        ErciyesCourse lab = byCode.get("BZ 212");
        assertEquals(4, lab.getSemesterNumber());
        assertEquals(0, lab.getTheoryHours());
        assertEquals(2, lab.getPracticeHours());
        assertEquals(2.0, lab.getEcts());
    }
}
