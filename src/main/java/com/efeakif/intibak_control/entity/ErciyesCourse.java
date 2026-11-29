package com.efeakif.intibak_control.entity;

import java.util.ArrayList;
import java.util.List;

import com.efeakif.intibak_control.enums.CourseType;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "courses", uniqueConstraints = {
        @UniqueConstraint(name = "uk_course_year", columnNames = { "course_code", "academic_year" }) })

public class ErciyesCourse {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    @Column(name = "course_id")
    private long id;

    @Column(nullable = false, length = 10)
    private String courseCode;

    @Column(nullable = false, length = 100)
    private String courseName;

    private int practiceHours;

    @Column(nullable = false, length = 9)
    private String academicYear;

    private int theoryHours;

    private int semesterNumber;

    private String semesterName;

    @Enumerated(EnumType.STRING)
    private CourseType courseType;

    private double localCredit;

    private double ects;

    @ManyToMany(cascade = { CascadeType.MERGE, CascadeType.PERSIST })
    @JoinTable(name = "course_contents", joinColumns = @JoinColumn(name = "course_id"), inverseJoinColumns = @JoinColumn(name = "content_id"))
    private List<ErciyesWeeklyContent> weeklyContents = new ArrayList<>();

}
