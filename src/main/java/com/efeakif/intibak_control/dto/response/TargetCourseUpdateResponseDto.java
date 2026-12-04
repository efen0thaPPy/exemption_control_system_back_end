package com.efeakif.intibak_control.dto.response;

import java.util.List;

public record TargetCourseUpdateResponseDto(SelectedCourseResponse selectedCourse,
    
        List<String> warnings) {
}
