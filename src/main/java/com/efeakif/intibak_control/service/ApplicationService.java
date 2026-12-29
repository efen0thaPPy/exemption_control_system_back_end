package com.efeakif.intibak_control.service;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.naming.NameNotFoundException;

import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.efeakif.intibak_control.dto.internal.StudentCourseDto;
import com.efeakif.intibak_control.dto.llm.CourseContentDto;
import com.efeakif.intibak_control.dto.llm.TranscriptDto;
import com.efeakif.intibak_control.dto.request.ApplicationRequestDto;
import com.efeakif.intibak_control.dto.request.SelectedCourseRequestDto;
import com.efeakif.intibak_control.dto.request.TranscriptRequestDto;
import com.efeakif.intibak_control.dto.response.ApplicationResponseDto;
import com.efeakif.intibak_control.dto.response.ApplicationUserResponseDto;
import com.efeakif.intibak_control.dto.response.SelectedCourseResponse;
import com.efeakif.intibak_control.dto.response.SimpleApplicationResponseDto;

import com.efeakif.intibak_control.dto.response.TargetCourseUpdateResponseDto;
import com.efeakif.intibak_control.dto.response.ValidateResponseDto;
import com.efeakif.intibak_control.entity.Application;
import com.efeakif.intibak_control.entity.AssignedInfo;
import com.efeakif.intibak_control.entity.ErciyesCourse;
import com.efeakif.intibak_control.entity.LLMExemptionReport;
import com.efeakif.intibak_control.entity.SelectedCourse;
import com.efeakif.intibak_control.entity.Student;
import com.efeakif.intibak_control.enums.AiModel;
import com.efeakif.intibak_control.enums.ApplicationStatus;
import com.efeakif.intibak_control.enums.AssignedGrade;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.enums.ExemptionStatus;
import com.efeakif.intibak_control.enums.TransferType;
import com.efeakif.intibak_control.exception.ConflictedState;
import com.efeakif.intibak_control.exception.DuplicateStatusException;
import com.efeakif.intibak_control.exception.ResourceNotFoundException;
import com.efeakif.intibak_control.exception.UnfilledStatusException;
import com.efeakif.intibak_control.mapping.ApplicationMapper;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ApplicationRepo;
import com.efeakif.intibak_control.repository.ErciyesCourseRepo;
import com.efeakif.intibak_control.service.ai.LLMService;
import com.efeakif.intibak_control.service.document.CourseContentSplitterService;
import com.efeakif.intibak_control.service.document.CoursePdfSplitterService;
import com.efeakif.intibak_control.service.document.FileStorageService;
import com.efeakif.intibak_control.service.document.PdfExtractionService;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ApplicationService {
   private final ErciyesCourseService erciyesCourseService;
   private final Mapper mapper;
   private final FileStorageService fileStorageService;
   private final ApplicationRepo applicationRepo;
   private final ErciyesCourseRepo erciyesRepo;
   private final ApplicationMapper applicationMapper;
   private final PdfExtractionService pdfExtractionService;
   private final CourseContentSplitterService courseContentSplitterService;
   private final CoursePdfSplitterService coursePdfSplitterService;

   public void ensureNotConcluded(Application application) {
      if (application.getApplicationStatus() == ApplicationStatus.CONCLUDED)
         throw new ConflictedState("You can't modify a concluded application");
   }

   public void ensureNotNull(Application application, String trackingCode) {
      if (application == null)
         throw new ResourceNotFoundException("there is no application with the tracking code " + trackingCode);
   }

   @Transactional
   public ValidateResponseDto validateApplication(ApplicationRequestDto applicationRequestDto) {

      ValidateResponseDto validateResponseDto = new ValidateResponseDto();

      int year = LocalDate.now().getYear();

      TransferType transferType = applicationRequestDto.getTransferType();
      List<SelectedCourseRequestDto> courses = applicationRequestDto.getCourses();

      if (applicationRequestDto.getTransferType().equals(TransferType.PREVIOUS_EDUCATION)
            && (applicationRequestDto.getIsAssociated() == null || applicationRequestDto.getIsGraduated() == null)) {
         validateResponseDto.addError(String
               .format("if you chose previous education you can't leave isGraduated or isAssociated fields empty"));
      }

      MultipartFile combinedCoursePdf = applicationRequestDto.getCombinedCoursePdf();
      boolean hasCombinedPdf = combinedCoursePdf != null && !combinedCoursePdf.isEmpty();
      String combinedText = null;

      if (hasCombinedPdf) {
         try {
            combinedText = pdfExtractionService.extractRawTextFromMultipart(combinedCoursePdf);
         } catch (IOException ex) {
            validateResponseDto.addError("combined course pdf couldn't be read");
         }
      }

      for (SelectedCourseRequestDto course : courses) {

         if (!course.getGrade().isPassing()) {
            validateResponseDto.addError("you cant exempt a course that you failed" + course.getCourseName());
         }

         ErciyesCourse erciyesCourse = erciyesRepo.findByCourseCodeandMaxAcademicYear(course.getTargetCourseCode());
         boolean isCommonMandatory = erciyesCourse != null
               && erciyesCourse.getCourseType() == CourseType.COMMON_MANDATORY;

         if (!isCommonMandatory && (course.getCoursePdf() == null || course.getCoursePdf().isEmpty())) {
            if (!hasCombinedPdf) {
               validateResponseDto
                     .addError(String.format("Course code: %s doesnt have a coursefile", course.getCourseCode()));
            } else if (courseContentSplitterService
                  .findCourseContent(combinedText, course.getCourseCode(), course.getCourseName()).isEmpty()) {
               validateResponseDto.getCoursesWithoutContent().add(course.getCourseCode());
               validateResponseDto.addError(String.format(
                     "Content of the course %s couldnt be found in the combined course pdf", course.getCourseCode()));
            }
         }

         String[] splitBySpaces = course.getSemester().split(" ");
         String[] splitByDashes = splitBySpaces[0].split("-");
         // it is actually the issuedYear
         int issuedYear = Integer.parseInt(splitByDashes[0]);

         if (erciyesCourse == null) {
            validateResponseDto.addError(
                  String.format("Target course couldnt be found with the code %s", course.getTargetCourseCode()));
         } else {

            if (year - issuedYear > 5 && erciyesCourse.getCourseType() != CourseType.COMMON_MANDATORY
                  && transferType == TransferType.PREVIOUS_EDUCATION) {
               validateResponseDto.addError((String.format(
                     "The year difference between today and the year you passed the not-common-mandatory-course (%s) in is more than 5, you cannot exempt such courses.",
                     course.getCourseName())));

            }

            if (transferType == TransferType.PREVIOUS_EDUCATION
                  && Boolean.TRUE.equals(applicationRequestDto.getIsGraduated())
                  && erciyesCourse.getCourseType() != CourseType.COMMON_MANDATORY) {
               validateResponseDto.addError(String.format(
                     "You can't exempt any of the non-common-mandatory courses when you are graduated from a previous education program"));

            }

            if (course.getEcts() < erciyesCourse.getEcts()
                  && CourseType.COMMON_MANDATORY != erciyesCourse.getCourseType()) {
               validateResponseDto.addWarning(
                     String.format("The ects your course has is lower than of the target course %s",
                           erciyesCourse.getCourseName()));
            }

            boolean isPreviousEd = transferType == TransferType.PREVIOUS_EDUCATION;
            boolean isAssociated = Boolean.TRUE.equals(applicationRequestDto.getIsAssociated());
            boolean isFirst4Semesters = transferType == TransferType.VERTICAL_TRANSFER
                  || (isPreviousEd && Boolean.TRUE.equals(isAssociated));

            if (isFirst4Semesters && erciyesCourse.getSemesterNumber() > 4) {

               validateResponseDto.addError(
                     String.format(
                           "The course you want your course exempted with (%s) is not in the first 4 semester (%s. semester) ",
                           erciyesCourse.getCourseName(), erciyesCourse.getSemesterNumber()));

            }
         }

      }
      return validateResponseDto;

   }

   @Transactional
   public ApplicationUserResponseDto submitApplication(ApplicationRequestDto applicationRequestDto) {

      ValidateResponseDto validateResponseDto = validateApplication(applicationRequestDto);
      if (!validateResponseDto.getErrors().isEmpty() || !validateResponseDto.isValid()) {

         throw new IllegalArgumentException(String.join("; ", validateResponseDto.getErrors()));
      }

      String transcriptPdfPath = null;
      String trackingCode = "APP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

      TranscriptRequestDto transcriptRequestDto = applicationRequestDto.getTranscriptRequestDto();
      TransferType transferType = applicationRequestDto.getTransferType();
      List<SelectedCourseRequestDto> courses = applicationRequestDto.getCourses();
      String academicYear = erciyesCourseService.findMaxAcademicYear();

      MultipartFile transcriptFile = transcriptRequestDto.getTranscriptFile();

      if (transcriptFile != null && !transcriptFile.isEmpty()) {
         transcriptPdfPath = fileStorageService.saveFile(transcriptFile, trackingCode, "transcript");

      } else
         throw new RuntimeException("file must be provided");

      Student student = mapper.toEntity(transcriptRequestDto);

      Application application = new Application();
      application.setTrackingCode(trackingCode);
      application.setApplicationStatus(ApplicationStatus.PENDING);
      application.setTranscriptPdfPath(transcriptPdfPath);
      application.setTransferType(transferType);
      application.setStudent(student);
      application.setAcademicYear(academicYear);
      if (application.getTransferType() == TransferType.PREVIOUS_EDUCATION) {
         application.setIsGraduated(applicationRequestDto.getIsGraduated());
         application.setIsAssociated(applicationRequestDto.getIsAssociated());

      }

      List<SelectedCourse> selectedCourses = new ArrayList<>();

      String combinedPdfPath = null;
      boolean hasCombinedPdf = applicationRequestDto.getCombinedCoursePdf() != null
            && !applicationRequestDto.getCombinedCoursePdf().isEmpty();

      for (SelectedCourseRequestDto selectedCourseRequestDto : courses) {

         ErciyesCourse erciyesCourse = erciyesRepo
               .findByCourseCodeandMaxAcademicYear(selectedCourseRequestDto.getTargetCourseCode());
         boolean isCommonMandatory = erciyesCourse != null
               && erciyesCourse.getCourseType() == CourseType.COMMON_MANDATORY;

         MultipartFile coursePdf = selectedCourseRequestDto.getCoursePdf();
         boolean hasOwnPdf = coursePdf != null && !coursePdf.isEmpty();
         // a course's own pdf has priority over the combined one; common mandatory courses don't require a pdf
         boolean isCombinedPdf = false;
         String coursePdfPath = null;

         if (hasOwnPdf) {
            String suffix = selectedCourseRequestDto.getCourseName().replaceAll("[^a-zA-Z0-9.-]", "_");
            coursePdfPath = fileStorageService.saveFile(coursePdf, trackingCode, suffix);
         } else if (!isCommonMandatory && hasCombinedPdf) {
            if (combinedPdfPath == null)
               combinedPdfPath = fileStorageService.saveFile(applicationRequestDto.getCombinedCoursePdf(),
                     trackingCode, "combined_course_contents");

            coursePdfPath = combinedPdfPath;
            isCombinedPdf = true;
         }

         SelectedCourse selectedCourse = applicationMapper.toSelectedCourseEntity(selectedCourseRequestDto,
               coursePdfPath, isCombinedPdf);
         selectedCourse.setApplication(application);
         selectedCourses.add(selectedCourse);

      }
      application.setSelectedCourses(selectedCourses);
      applicationRepo.save(application);

      return new ApplicationUserResponseDto(trackingCode,
            "Your request has been sent you can check with your request using tracking code: " + trackingCode);

   }

   public List<SimpleApplicationResponseDto> getApplications(ApplicationStatus applicationStatus) {
      List<Application> apps = (applicationStatus == null)
            ? applicationRepo.findAll()
            : applicationRepo.findByApplicationStatus(applicationStatus);

      return apps.stream().map(applicationMapper::toSimpleDto).toList();

   }

   public ApplicationResponseDto getApplication(String trackingCode) {

      Application application = applicationRepo.findByTrackingCode(trackingCode);

      return applicationMapper.toApplicationResponseDto(application);

   }

   public Application getApplicationEntity(String trackingCode) {

      Application application = applicationRepo.findByTrackingCode(trackingCode);

      return application;

   }

   public Resource getTranscript(String trackingCode) {

      String path = applicationRepo.findTranscriptPdfPathByTrackingCode(trackingCode);

      if (path == null || path.isBlank())
         throw new ResourceNotFoundException("url doesnt exist");

      return fileStorageService.loadFile(path);

   }

   public Resource findCourseContentUrl(long courseId, String trackingCode) {

      SelectedCourse selectedCourse = getCourseEntity(trackingCode, courseId);

      if (selectedCourse == null || selectedCourse.getCoursePdfPath() == null
            || selectedCourse.getCoursePdfPath().isBlank())
         throw new ResourceNotFoundException("url doesnt exist");

      Resource pdf = fileStorageService.loadFile(selectedCourse.getCoursePdfPath());

      if (!Boolean.TRUE.equals(selectedCourse.getIsCombinedPdf()))
         return pdf;

      return coursePdfSplitterService
            .splitCoursePdf(pdf, selectedCourse.getCourseCode(), selectedCourse.getCourseName()).orElse(pdf);

   }

   public StudentCourseDto getStudentCourse(String trackingCode, long courseId) {

      SelectedCourse selectedCourse = getCourseEntity(trackingCode, courseId);

      Student student = getStudent(trackingCode);

      return new StudentCourseDto(student, selectedCourse);

   }

   public Student getStudent(String trackingCode) {
      return applicationRepo.findStudentByTrackingCode(trackingCode);

   }

   public SelectedCourse getCourseEntity(String trackingCode, long courseId) {
      SelectedCourse selectedCourse = applicationRepo.findSelectedCourseByTrackingCodeAndCourseId(trackingCode,
            courseId);

      return selectedCourse;
   }

   @Transactional
   public AssignedInfo calculateAssignedGrade(String trackingCode) {

      Application application = applicationRepo.findByTrackingCode(trackingCode);

      Set<String> courseCodes = new HashSet<>();

      String academicYear = application.getAcademicYear();

      for (SelectedCourse selectedCourse : application.getSelectedCourses()) {

         if (selectedCourse.getCourseExemptionReport().getExemptionStatus() == ExemptionStatus.PASSED)
            courseCodes.add(selectedCourse.getCourseExemptionReport().getTargetCourseCode());

      }

      int sum = 0;
      AssignedGrade assignedGrade = AssignedGrade.FIRST_YEAR;

      AssignedInfo assignedInfo = new AssignedInfo();
      assignedInfo.setAssignedGrade(assignedGrade);
      assignedInfo.setSumOfCredits(sum);

      if (courseCodes.isEmpty()) {
         application.setAssignedInfo(assignedInfo);
         return assignedInfo;
      }

      List<ErciyesCourse> erciyesCourses = erciyesRepo.findByAcademicYearAndCourseCodeIn(academicYear, courseCodes);

      for (ErciyesCourse course : erciyesCourses) {
         sum += (course.getPracticeHours() + course.getTheoryHours());
      }
      assignedInfo.setSumOfCredits(sum);

      boolean isFourYear = application.getTransferType() == TransferType.VERTICAL_TRANSFER
            || (application.getTransferType() == TransferType.PREVIOUS_EDUCATION
                  && Boolean.TRUE.equals(application.getIsAssociated()));

      if (!isFourYear && erciyesRepo.findCumSumOfHours(7, academicYear) <= sum * 2)
         assignedGrade = AssignedGrade.FOURTH_YEAR;
      else if (erciyesRepo.findCumSumOfHours(5, academicYear) <= sum * 2)
         assignedGrade = AssignedGrade.THIRD_YEAR;
      else if (erciyesRepo.findCumSumOfHours(3, academicYear) <= sum * 2)
         assignedGrade = AssignedGrade.SECOND_YEAR;
      else
         assignedGrade = AssignedGrade.FIRST_YEAR;

      assignedInfo.setAssignedGrade(assignedGrade);

      application.setAssignedInfo(assignedInfo);
      return assignedInfo;
   }

   @Transactional
   public TargetCourseUpdateResponseDto manageTargetCourseCode(String newTargetCourseCode,

         String trackingCode,
         long courseId) {

      Application application = applicationRepo.findByTrackingCode(trackingCode);

      ensureNotNull(application, trackingCode);

      ensureNotConcluded(application);

      SelectedCourse selectedCourse = application.getSelectedCourses().stream()
            .filter(x -> x.getId() == courseId)
            .findFirst().orElse(null);

      if (selectedCourse == null) {
         throw new ResourceNotFoundException(String.format(
               "there is no course with the id %s in the application with the tracking code of %s", courseId,
               trackingCode));

      }

      List<String> warnings = new ArrayList<>();

      String academicYear = application.getAcademicYear();

      if (newTargetCourseCode != null && !newTargetCourseCode.isBlank()) {

         ErciyesCourse erciyesCourse = erciyesRepo.findByAcademicYearAndCourseCode(academicYear, newTargetCourseCode);
         if (erciyesCourse == null)
            throw new ResourceNotFoundException("the target course couldn't be found");

         boolean isPreviousEd = application.getTransferType() == TransferType.PREVIOUS_EDUCATION;
         boolean isFirst4Only = application.getTransferType() == TransferType.VERTICAL_TRANSFER
               || (isPreviousEd && Boolean.TRUE.equals(application.getIsAssociated()));

         if (isFirst4Only && erciyesCourse.getSemesterNumber() > 4)
            warnings.add("Warning: Associate/DGS students are normally limited to the first 4 semesters.");

         if (isPreviousEd && Boolean.TRUE.equals(application.getIsGraduated())
               && erciyesCourse.getCourseType() != CourseType.COMMON_MANDATORY)
            warnings.add("Warning: Graduated students normally only exempt common mandatory courses.");

         selectedCourse.getCourseExemptionReport().setTargetCourseCode(newTargetCourseCode);

         application.setAssignedInfo(calculateAssignedGrade(trackingCode));
      }

      return new TargetCourseUpdateResponseDto(applicationMapper.toSelectedCourseResponseDto(selectedCourse), warnings);

   }

   @Transactional
   public ExemptionStatus manageExemptionStatus(
         ExemptionStatus newExemptionStatus,
         String trackingCode,
         long courseId) {

      Application application = applicationRepo.findByTrackingCode(trackingCode);

      ensureNotNull(application, trackingCode);

      ensureNotConcluded(application);

      SelectedCourse selectedCourse = application.getSelectedCourses().stream()
            .filter(x -> x.getId() == courseId)
            .findFirst().orElse(null);

      if (selectedCourse == null) {
         throw new ResourceNotFoundException(String.format(
               "there is no course with the id %s in the application with the tracking code of %s", courseId,
               trackingCode));
      }

      if (newExemptionStatus == null)
         throw new IllegalArgumentException("exemption status can't be null");

      if (selectedCourse.getCourseExemptionReport().getExemptionStatus().equals(newExemptionStatus))
         throw new DuplicateStatusException("exemptionstatus is already the same as in the database");

      if (newExemptionStatus.equals(ExemptionStatus.PASSED)
            && (selectedCourse.getCourseExemptionReport().getTargetCourseCode() == null
                  || selectedCourse.getCourseExemptionReport().getTargetCourseCode().isBlank()))
         throw new ConflictedState("You can't exempt courses without a target course");

      selectedCourse.getCourseExemptionReport().setExemptionStatus(newExemptionStatus);

      application.setAssignedInfo(calculateAssignedGrade(trackingCode));

      return newExemptionStatus;

   }

   @Transactional
   public SelectedCourseResponse addCourse(String trackingCode,
         SelectedCourseRequestDto selectedCourseRequestDto,
         MultipartFile coursePdfFile) {

      Application application = applicationRepo.findByTrackingCode(trackingCode);
      ensureNotNull(application, trackingCode);
      ensureNotConcluded(application);

      ErciyesCourse targetCourse = null;
      if (selectedCourseRequestDto.getTargetCourseCode() != null
            && !selectedCourseRequestDto.getTargetCourseCode().isBlank()) {
         targetCourse = erciyesRepo.findByAcademicYearAndCourseCode(application.getAcademicYear(),
               selectedCourseRequestDto.getTargetCourseCode());
      }
      boolean isCommonMandatory = selectedCourseRequestDto.getCourseType() == CourseType.COMMON_MANDATORY
            || (targetCourse != null && targetCourse.getCourseType() == CourseType.COMMON_MANDATORY);

      String pdfPath = null;
      if (coursePdfFile != null && !coursePdfFile.isEmpty()) {
         pdfPath = fileStorageService.saveFile(coursePdfFile, trackingCode,
               selectedCourseRequestDto.getCourseCode().replaceAll("[^a-zA-Z0-9.-]", "_"));
      } else if (!isCommonMandatory) {
         throw new IllegalArgumentException("Course content PDF is required for non-common-mandatory courses");
      }

      SelectedCourse selectedCourse = applicationMapper.toSelectedCourseEntity(selectedCourseRequestDto, pdfPath,
            false);

      ensureNotConcluded(application);

      application.getSelectedCourses().add(selectedCourse);
      selectedCourse.setApplication(application);

      return applicationMapper.toSelectedCourseResponseDto(selectedCourse);

   }

   @Transactional
   public ApplicationResponseDto manageApplicationStatus(ApplicationStatus applicationStatus,
         String trackingCode) {

      Application application = getApplicationEntity(trackingCode);

      ensureNotNull(application, trackingCode);

      if (applicationStatus != null) {

         if (application.getApplicationStatus() == applicationStatus)
            throw new DuplicateStatusException("application status is already same as in the database");

         List<SelectedCourse> selectedCourses = application.getSelectedCourses().stream()
               .filter(x -> x.getCourseExemptionReport().getExemptionStatus() == ExemptionStatus.PENDING)
               .toList();

         if (!selectedCourses.isEmpty())
            throw new UnfilledStatusException("there are still pending status on the courses");

         application.setApplicationStatus(applicationStatus);

      }

      return applicationMapper.toApplicationResponseDto(application);
   }

   @Transactional
   public String findAcademicYearByTrackingCode(String trackingCode) {
      return applicationRepo.findAcademicYearByTrackingCode(trackingCode);

   }

   @Transactional
   public Application findByTrackingCode(String trackingCode) {
      return applicationRepo.findByTrackingCode(trackingCode);

   }

   @Transactional
   public void deleteCourse(String trackingCode, long courseId) {

      Application application = findByTrackingCode(trackingCode);
      ensureNotNull(application, trackingCode);

      ensureNotConcluded(application);

      SelectedCourse selectedCourse = application.getSelectedCourses().stream().filter(x -> x.getId() == courseId)
            .findFirst().orElseThrow(() -> new ResourceNotFoundException("course not found with the id " + courseId));

      application.getSelectedCourses().remove(selectedCourse);
      calculateAssignedGrade(trackingCode);
   }

   @Transactional
   public ApplicationResponseDto manageAcademicYear(String newAcademicYear, String trackingCode) {

      Application application = applicationRepo.findByTrackingCode(trackingCode);
      ensureNotNull(application, trackingCode);

      ensureNotConcluded(application);
      String oldAcademicYear = application.getAcademicYear();
      if (oldAcademicYear.equals(newAcademicYear)) {
         throw new DuplicateStatusException("application's academic year is already same as the one you chose");
      }

      List<ErciyesCourse> newCourses = erciyesRepo.findByAcademicYear(newAcademicYear);

      if (newCourses == null || newCourses.isEmpty()) {
         throw new ResourceNotFoundException("there is no courses for this academic year " + newAcademicYear);
      }

      Map<String, ErciyesCourse> oldCoursesByName = new HashMap<>();
      Map<String, ErciyesCourse> oldCoursesByCode = new HashMap<>();

      Set<String> matchedCodes = new HashSet<>();
      Map<ErciyesCourse, ErciyesCourse> matchedCourses = new HashMap<>();

      for (SelectedCourse selectedCourse : application.getSelectedCourses()) {

         for (LLMExemptionReport llmExemptionReport : selectedCourse.getLlmExemptionReports()) {

            String reportCourseCode = llmExemptionReport.getCourseCode();

            if (reportCourseCode == null)
               continue;

            ErciyesCourse erciyesCourse = erciyesRepo.findByAcademicYearAndCourseCode(oldAcademicYear,
                  reportCourseCode);
            if (erciyesCourse != null) {
               oldCoursesByName.putIfAbsent(normalize(erciyesCourse.getCourseName()), erciyesCourse);
               oldCoursesByCode.putIfAbsent(erciyesCourse.getCourseCode(), erciyesCourse);
            }
         }

         String targetCourseCode = selectedCourse.getCourseExemptionReport().getTargetCourseCode();

         if (targetCourseCode == null)
            continue;

         ErciyesCourse erciyesCourse = erciyesRepo.findByAcademicYearAndCourseCode(oldAcademicYear, targetCourseCode);
         if (erciyesCourse == null) {
            throw new ResourceNotFoundException("erciyes course is null");
         }
         oldCoursesByName.putIfAbsent(normalize(erciyesCourse.getCourseName()), erciyesCourse);
         oldCoursesByCode.putIfAbsent(erciyesCourse.getCourseCode(), erciyesCourse);
      }

      for (ErciyesCourse newCourse : newCourses) {

         ErciyesCourse erciyesCourse = oldCoursesByName.get(normalize(newCourse.getCourseName()));
         if (erciyesCourse != null && !matchedCourses.containsKey(erciyesCourse)) {
            matchedCourses.put(erciyesCourse, newCourse);
            matchedCodes.add(newCourse.getCourseCode());

         }

      }

      for (ErciyesCourse newCourse : newCourses) {
         if (matchedCodes.contains(newCourse.getCourseCode())) {
            continue;
         }
         ErciyesCourse erciyesCourse = oldCoursesByCode.get(newCourse.getCourseCode());
         if (erciyesCourse != null && !matchedCourses.containsKey(erciyesCourse)) {
            matchedCourses.put(erciyesCourse, newCourse);
            matchedCodes.add(newCourse.getCourseCode());

         }

      }

      for (SelectedCourse selectedCourse : application.getSelectedCourses()) {

         selectedCourse.getLlmExemptionReports().removeIf(report -> {
            ErciyesCourse oldCourse = erciyesRepo.findByAcademicYearAndCourseCode(oldAcademicYear,
                  report.getCourseCode());
            if (oldCourse == null)
               return true;

            ErciyesCourse matchedCourse = matchedCourses.get(oldCourse);
            if (matchedCourse == null)
               return true;
            report.setCourseCode(matchedCourse.getCourseCode());
            report.setCourseName(matchedCourse.getCourseName());
            return false;

         });

         String courseCode = selectedCourse.getCourseExemptionReport().getTargetCourseCode();

         if (courseCode == null) {
            continue;

         }
         ErciyesCourse erciyesCourse = erciyesRepo.findByAcademicYearAndCourseCode(oldAcademicYear, courseCode);
         if (erciyesCourse == null) {
            throw new ResourceNotFoundException("erciyes course is null");
         }
         ErciyesCourse newCourse = matchedCourses.get(erciyesCourse);
         if (newCourse != null) {
            selectedCourse.getCourseExemptionReport().setTargetCourseCode(newCourse.getCourseCode());

         } else {
            selectedCourse.getCourseExemptionReport().setTargetCourseCode(null);
            selectedCourse.getCourseExemptionReport().setExemptionStatus(ExemptionStatus.PENDING);
         }

      }
      application.setApplicationStatus(ApplicationStatus.PENDING);
      System.out.println(newAcademicYear);
      application.setAcademicYear(newAcademicYear);
      calculateAssignedGrade(trackingCode);

      return applicationMapper.toApplicationResponseDto(application);

   }

   private String normalize(String text) {
      return text.replaceAll("\\(.*?\\)", "")
            .trim()
            .replaceAll("\\s+", " ")
            .toUpperCase(Locale.forLanguageTag("tr"))
            .replace("İ", "I");
   }

}
