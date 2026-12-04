package com.efeakif.intibak_control.enums;

import java.util.Locale;

public enum CourseType {
    COMMON_MANDATORY("Ortak Zorunlu Ders"), MANDATORY("Zorunlu"), ELECTIVE("Seçmeli");

    private String turkishLabel;

    CourseType(String turkishLabel) {
        this.turkishLabel = turkishLabel;
    }

    public String getTurkishLabel() {
        return turkishLabel;
    }

    public static CourseType fromWeb(String courseCode, String courseName) {
        if (courseCode == null)
            return MANDATORY;

        String code = courseCode.trim().toUpperCase(Locale.forLanguageTag("tr"));
        String name = courseName == null ? "" : courseName.trim().toUpperCase(Locale.forLanguageTag("tr"));

        if (code.startsWith("BS"))
            return ELECTIVE;
        if (code.startsWith("Aİ") || code.startsWith("TD") || code.startsWith("YD")
                || name.contains("İŞ SAĞLIĞI VE GÜVENLİĞİ")) {
            return COMMON_MANDATORY;
        }
        return MANDATORY;

    }

    // public static CourseType fromTranscript(String text) {
    // if (text == null)
    // return MANDATORY;

    // String[] courseCodeSplit = text.split("_ ");

    // if (courseCodeSplit == null) {
    // return MANDATORY;
    // }
    // String courseCode = courseCodeSplit[1];

    // String cleaned = courseCode.trim().toLowerCase(Locale.forLanguageTag("tr"));

    // if (cleaned.contains("10305"))
    // return COMMON_MANDATORY;

    // else if (cleaned.contains("bs"))
    // return ELECTIVE;

    // else
    // return MANDATORY;

    // }

}
