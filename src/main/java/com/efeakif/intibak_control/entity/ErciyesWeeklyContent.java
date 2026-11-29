package com.efeakif.intibak_control.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;

import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

@Table(name = "weekly_contents")
@Entity
@Getter
@Setter
public class ErciyesWeeklyContent {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    @Column(name = "weekly_content_id")
    private long id;

    @ManyToMany(mappedBy = "weeklyContents")
    private List<ErciyesCourse> courses = new ArrayList<>();

    @Column(nullable = false)
    private int weekNumber;

    @Column(columnDefinition = "TEXT")
    private String description;

}