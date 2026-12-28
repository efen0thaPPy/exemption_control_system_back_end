package com.efeakif.intibak_control.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.enums.CourseType;

public interface ErciyesCourseRepo extends JpaRepository<ErciyesCourse, Long>, JpaSpecificationExecutor<ErciyesCourse> {

    @Query("select c from ErciyesCourse c where c.semesterNumber<=4 and c.academicYear=:academicYear")
    List<ErciyesCourse> findByAcademicYearFor4Semesters(String academicYear);

    @Query("select c from ErciyesCourse c where c.courseCode=:courseCode and c.academicYear=(Select max(c2.academicYear) from ErciyesCourse c2)")
    ErciyesCourse findByCourseCodeandMaxAcademicYear(@Param("courseCode") String courseCode);

    @Query("select max(c.academicYear) from ErciyesCourse c")
    String findMaxAcademicYear();

    List<ErciyesCourse> findByAcademicYear(String academicYear);

    @Query("Select c from ErciyesCourse c where c.academicYear=:academicYear and c.courseCode=:courseCode")
    ErciyesCourse findByAcademicYearAndCourseCode(@Param("academicYear") String academicYear,
            @Param("courseCode") String courseCode);

    @Query("select e.courseType from ErciyesCourse e where e.academicYear=:academicYear and e.courseCode=:courseCode")
    CourseType findCourseTypeByAcademicYearAndCourseCode(String academicYear, String courseCode);

    @Query("select distinct e.academicYear from ErciyesCourse e order by e.academicYear desc")
    List<String> findDistinctAcademicYears();

    List<ErciyesCourse> findByAcademicYearAndCourseType(String academicYear, CourseType courseType);

    @Query("select coalesce(sum(e.theoryHours+e.practiceHours),0) from ErciyesCourse e where e.semesterNumber<:maxSemester and e.academicYear=:academicYear")
    int findCumSumOfHours(int maxSemester, String academicYear);

    List<ErciyesCourse> findByAcademicYearAndCourseCodeIn(String academicYear, Collection<String> courseCodes);

    @Query("select distinct z from ErciyesCourse z left join fetch z.weeklyContents where z.academicYear=(Select max(c2.academicYear) from ErciyesCourse c2)")
    List<ErciyesCourse> findByMaxAcademicYear();

   

}
