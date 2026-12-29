package com.efeakif.intibak_control;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.efeakif.intibak_control.service.document.CourseContentSplitterService;

class CourseContentSplitterServiceTest {

    private final CourseContentSplitterService splitter = new CourseContentSplitterService();

    private static final String CATALOG = """
            İÇİNDEKİLER
            CSE 102 Introduction to Programming 3
            MATH 101 Calculus I 4
            PHY 101 Physics I 5
            CSE 102 Introduction to Programming 3 0 5
            Prerequisites:
            MATH 101
            Hafta 10 Pointers and dynamic memory
            Week 1 Variables, conditions and loops
            MATH 101 Calculus I 4 0 6
            Limits, continuity, derivatives and integrals
            Week 12 Taylor series
            PHY 101 Physics I 3 1 6
            Kinematics, Newton laws, work and energy
            """;

    private static final String BOLOGNA = """
            Ders Bilgi Paketi
            BZ 111 Bilgisayar Programlama I
            BZ 112 Bilgisayar Programlama II
            Ders Kodu: BZ 111
            Ders Adı: Bilgisayar Programlama I
            Ön Koşullar: Yok
            1. Hafta Değişkenler ve veri tipleri
            BZ 112 dersi için temel oluşturur
            2. Hafta Koşullar ve döngüler
            Ders Kodu: BZ 112
            Ders Adı: Bilgisayar Programlama II
            1. Hafta Sınıflar, nesneler ve kalıtım
            """;

    private static final String ONLY_NAMES = """
            Ders Adı: Fizik II
            Elektrik alan, manyetizma ve elektromanyetik dalgalar
            Ders Adı: Fizik
            Kinematik, dinamik, iş ve enerji konuları işlenir
            Ders Adı: Türk Dili I
            Dilin tanımı, dil ve kültür ilişkisi, yazım kuralları
            """;

    @Test
    void findsOnlyTheSectionOfTheCourse() {
        String content = splitter.findCourseContent(CATALOG, "CSE 102", "Introduction to Programming").orElseThrow();

        assertTrue(content.contains("Pointers and dynamic memory"));
        assertTrue(content.contains("Variables, conditions and loops"));
        assertFalse(content.contains("Limits"));
        assertFalse(content.contains("Newton"));

        String math = splitter.findCourseContent(CATALOG, "MATH101", "Calculus I").orElseThrow();
        assertTrue(math.contains("Limits"));
        assertTrue(math.contains("Taylor series"));
        assertFalse(math.contains("Newton"));
        assertFalse(math.contains("Pointers"));
    }

    @Test
    void usesLabeledHeadingsAndIgnoresTranscriptCodePrefix() {
        String content = splitter.findCourseContent(BOLOGNA, "103051_BZ 111", "BİLGİSAYAR PROGRAMLAMA I")
                .orElseThrow();

        assertTrue(content.contains("Değişkenler"));
        assertTrue(content.contains("Koşullar ve döngüler"));
        assertFalse(content.contains("kalıtım"));
    }

    @Test
    void findsByNameWhenTheCodeIsDifferent() {
        String content = splitter.findCourseContent(CATALOG, "103051_10305 10063", "PHYSICS I (FİZİK I)")
                .orElseThrow();
        assertTrue(content.contains("Newton"));
        assertFalse(content.contains("Limits"));

        String physics = splitter.findCourseContent(ONLY_NAMES, "X", "FİZİK").orElseThrow();
        assertTrue(physics.contains("Kinematik"));
        assertFalse(physics.contains("manyetizma"));
        assertFalse(physics.contains("yazım"));
    }

    @Test
    void prerequisiteTableDoesNotEndTheSection() {
        String text = """
                Ders Kodu Ders Adı Teorik Uygulama Laboratuvar Yerel Kredi AKTS
                BLM1122 Bilgisayar Mühendisliğine Giriş 2,00 0,00 0,00 2,00 2,00
                Ön Koşullar : Yok
                Ön / Yan Koşullar
                Ders Kodu Ders Adı Koşul Teorik Uygulama Laboratuvar Yerel Kredi AKTS
                BLM1101 Algoritma Ön Koşul 3,00 0,00 0,00 3,00 5,00
                MAT1001 Matematik I Ön Koşul 4,00 0,00 0,00 4,00 6,00
                Haftalık Konular ve Hazırlıklar
                1 Sayı sistemleri ve mantık kapıları
                Ders Kodu Ders Adı Teorik Uygulama Laboratuvar Yerel Kredi AKTS
                MAT1001 Matematik I 4,00 0,00 0,00 4,00 6,00
                1 Limit, süreklilik ve türev
                Ön Koşullar : Yok
                FIZ1001 Fizik I 3,00 0,00 0,00 3,00 6,00
                1 Kinematik, dinamik ve enerji
                """;

        String intro = splitter.findCourseContent(text, "BLM1122", "Bilgisayar Mühendisliğine Giriş").orElseThrow();
        assertTrue(intro.contains("mantık kapıları"));
        assertFalse(intro.contains("türev"));

        String math = splitter.findCourseContent(text, "MAT1001", "Matematik I").orElseThrow();
        assertTrue(math.contains("türev"));
        assertFalse(math.contains("mantık kapıları"));
        assertFalse(math.contains("Kinematik"));
    }

    @Test
    void tableOfContentsDoesNotReturnTheWholePdf() {
        for (String heading : new String[] { "%2$s (%1$s)", "%2$s - %1$s", "%2$s",
                "Dersin Adı Kodu Yarıyıl T U AKTS\n%2$s %1$s 1 3 0 5" }) {
            String text = """
                    İÇİNDEKİLER
                    BIL 101 Programlamaya Giriş ........................................ 2
                    MAT 101 Matematik I ........................................ 3
                    KIM 101 Genel Kimya ........................................ 4
                    """ + catalog(heading);

            assertSections(text);
        }
    }

    @Test
    void findsHeadingsThatStartWithTheName() {
        for (String heading : new String[] { "%2$s (%1$s)", "%2$s - %1$s",
                "Dersin Adı Kodu Yarıyıl T U AKTS\n%2$s %1$s 1 3 0 5" })
            assertSections(catalog(heading));
    }

    @Test
    void labeledCodeInAnotherFormatEndsTheSection() {
        String text = """
                Ders Kodu: BIL 101
                1. Hafta Değişkenler, koşullar, döngüler ve fonksiyonlar
                Ders Kodu: 10305 10063
                1. Hafta Kinematik, dinamik ve enerji
                """;

        assertFalse(splitter.findCourseContent(text, "BIL 101", "Programlamaya Giriş").orElseThrow()
                .contains("Kinematik"));
    }

    @Test
    void workloadTableDoesNotEndTheSection() {
        String text = """
                BMI2123 Data Structures 4,00 0,00 0,00 4,00 4,00
                1.Hafta Diziler, bağlı listeler, yığınlar ve kuyruklar
                Aktiviteler Sayı Süresi(Saat) Toplam İş Yükü
                Ödev 14 2,00 28,00
                Final 10 2,00 20,00
                Program Öğrenme Çıktısı İlişkisi
                BMI1222 Object Oriented Programming 3,00 2,00 0,00 4,00 4,00
                1.Hafta Sınıflar, nesneler ve kalıtım
                """;

        String content = splitter.findCourseContent(text, "BMI2123", "Data Structures").orElseThrow();
        assertTrue(content.contains("Program Öğrenme Çıktısı"));
        assertFalse(content.contains("kalıtım"));
    }
    private String catalog(String heading) {
        return String.format(heading, "BIL 101", "Programlamaya Giriş")
                + "\n1. Hafta Değişkenler, koşullar ve döngüler\nKarakter Kodlama UTF-16\nCalculus, MIT 2009\n"
                + "Ön Koşul: MAT 102\n2. Hafta Diziler\n"
                + String.format(heading, "MAT 101", "Matematik I") + "\n1. Hafta Limit, süreklilik, türev ve integral\n"
                + String.format(heading, "KIM 101", "Genel Kimya") + "\n1. Hafta Atom, periyodik tablo ve bağlar\n";
    }

    private void assertSections(String text) {
        String programming = splitter.findCourseContent(text, "BIL 101", "Programlamaya Giriş").orElseThrow();
        assertTrue(programming.contains("Değişkenler"));
        assertTrue(programming.contains("Diziler"));
        assertFalse(programming.contains("Limit"));
        assertFalse(programming.contains("Atom"));

        String math = splitter.findCourseContent(text, "MAT 101", "Matematik I").orElseThrow();
        assertTrue(math.contains("Limit"));
        assertFalse(math.contains("Değişkenler"));
        assertFalse(math.contains("Atom"));

        String chemistry = splitter.findCourseContent(text, "KIM 101", "Genel Kimya").orElseThrow();
        assertTrue(chemistry.contains("Atom"));
        assertFalse(chemistry.contains("Değişkenler"));
        assertFalse(chemistry.contains("Limit"));
    }
    @Test
    void returnsEmptyWhenTheCourseHasNoContent() {
        assertTrue(splitter.findCourseContent(CATALOG, "HIST 101", "History").isEmpty());
        assertTrue(splitter.findCourseContent("CSE 102 Introduction to Programming 3 0 5\nMATH 101 Calculus I 4 0 6",
                "CSE 102", "Introduction to Programming").isEmpty());
        assertTrue(splitter.findCourseContent("", "CSE 102", "Introduction to Programming").isEmpty());
        assertTrue(splitter.findCourseContent(null, "CSE 102", null).isEmpty());
    }
}
