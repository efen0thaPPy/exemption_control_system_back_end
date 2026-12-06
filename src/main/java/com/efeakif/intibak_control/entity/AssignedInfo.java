package com.efeakif.intibak_control.entity;

import com.efeakif.intibak_control.enums.AssignedGrade;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Embeddable
public class AssignedInfo {

    @Enumerated(EnumType.STRING)
    private AssignedGrade assignedGrade;
    private Integer sumOfCredits;

}
