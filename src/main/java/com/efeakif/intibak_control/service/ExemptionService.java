package com.efeakif.intibak_control.service;

import com.efeakif.intibak_control.service.document.PdfExtractionService;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import com.efeakif.intibak_control.dto.internal.StudentCourseDto;
import com.efeakif.intibak_control.dto.llm.CourseContentDto;

import com.efeakif.intibak_control.dto.llm.ExemptionDto;
import com.efeakif.intibak_control.dto.response.ExemptionResponseDto;
import com.efeakif.intibak_control.entity.Application;
import com.efeakif.intibak_control.entity.LLMExemptionReport;
import com.efeakif.intibak_control.entity.SelectedCourse;
import com.efeakif.intibak_control.entity.Student;
import com.efeakif.intibak_control.enums.AiModel;
import com.efeakif.intibak_control.enums.CourseType;
import com.efeakif.intibak_control.exception.ResourceNotFoundException;
import com.efeakif.intibak_control.exception.StaleAcademicYearException;
import com.efeakif.intibak_control.mapping.Mapper;
import com.efeakif.intibak_control.repository.ExemptionRepo;
import com.efeakif.intibak_control.service.ai.LLMService;
import com.efeakif.intibak_control.service.ai.VectorStoreService;
import com.efeakif.intibak_control.service.document.CourseContentSplitterService;
import com.efeakif.intibak_control.service.document.FileStorageService;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class ExemptionService {

   private final PdfExtractionService pdfExtractionService;
   private final LLMService llmService;
   private final ApplicationService applicationService;
   private final AiService aiService;
   private final ExemptionRepo exemptionRepo;

   private final VectorStoreService vectorStoreService;
   private final FileStorageService fileStorageService;
   private final CourseContentSplitterService courseContentSplitterService;
   private final ErciyesCourseService erciyesCourseService;
   private final Mapper mapper;

   private static final String EXEMPTION_PROMPT = """
         Sen bir üniversite akademik ders eşdeğerlik (intibak/muafiyet) değerlendiricisisin.
         Öğrencinin başka bir kurumda aldığı dersin ('ÖĞRENCİNİN ALDIĞI DERS'), üniversitemizdeki muaf olunmak istenen dersi ('ÜNİVERSİTEMİZİN DERSİ') ne ölçüde kapsadığını değerlendiriyorsun.

         KRİTİK KURAL — TEK YÖNLÜ KARŞILAŞTIRMA (KÜME FARKI):
         - Referans müfredat YALNIZCA 'ÜNİVERSİTEMİZİN DERSİ'dir.
         - 'ÜNİVERSİTEMİZİN DERSİ'ndeki her konuyu tek tek kontrol et: Bu konu 'ÖĞRENCİNİN ALDIĞI DERS'te işlenmiş mi?
         - missingTopics = (ÜNİVERSİTEMİZİN DERSİ konuları) \\ (ÖĞRENCİNİN ALDIĞI DERS konuları).
         - Öğrencinin kendi dersinde fazladan/artıdan işlediği ancak 'ÜNİVERSİTEMİZİN DERSİ'nde bulunmayan konular EKSİK DEĞİLDİR; bunları KESİNLİKLE 'missingTopics' alanına yazma ve puanı düşürme.
         - ÖRNEK: ÜNİVERSİTEMİZİN DERSİ = {A, B, C}, ÖĞRENCİNİN ALDIĞI DERS = {A, B, D, E} ise -> missingTopics YALNIZCA "C" olmalıdır ("D" ve "E" asla yazılmaz).
         - SON KONTROL: 'missingTopics' içine yazdığın HER madde mutlaka 'ÜNİVERSİTEMİZİN DERSİ' müfredatında geçen bir konu olmalıdır.

         ALAN KURALLARI:
         1. missingTopics:
            - Sadece 'ÜNİVERSİTEMİZİN DERSİ'nde olup 'ÖĞRENCİNİN ALDIĞI DERS'te eksik kalan konu adlarını virgülle ayrılmış kısa liste halinde yaz; açıklama cümlesi ekleme.
            - Üniversitemizin dersindeki tüm konular kapsanıyorsa yalnızca "Yok" yaz.

         2. report:
            - Çok kısa ve öz ol: en fazla 1-2 cümle (maksimum ~30 kelime) yaz.
            - Konuları tek tek sayma; sadece üniversitemizin dersinin ne kadar kapsandığını ve varsa temel eksiği özetle.

         3. similarityPercent:
            - (Öğrencinin dersinin kapsadığı üniversitemiz dersi konu sayısı / Üniversitemiz dersindeki toplam konu sayısı) * 100.
            - Öğrencinin fazladan işlediği konular oranı düşürmez. Üniversitemizin dersindeki konuların tamamı kapsanıyorsa puan 90-100 aralığında olmalıdır.

         4. ÇIKTI FORMATI:
            - 'missingTopics' ve 'report' değerlerini kısa ve net TÜRKÇE yaz.
            - JSON anahtar adlarını değiştirmeden yalnızca geçerli JSON döndür:
         {
           "missingTopics": "Sadece üniversitemizin dersinde olup öğrencinin işlemediği konu adları (kısa liste) veya 'Yok'",
           "report": "En fazla 1-2 cümlelik kısa ve öz Türkçe değerlendirme",
           "similarityPercent": <0.0 ile 100.0 arasında sayı>
         }
         """;

   @Transactional
   public List<ExemptionResponseDto> exemptCourse(String trackingCode, long courseId)
         throws IOException {

      List<ExemptionResponseDto> responseDtos = new ArrayList<>();

      Application application = applicationService.findByTrackingCode(trackingCode);

      if (application == null)
         throw new ResourceNotFoundException("there is no application with tracking code " + trackingCode);

      StudentCourseDto studentCourseDto = applicationService.getStudentCourse(trackingCode, courseId);

      SelectedCourse selectedCourse = studentCourseDto.selectedCourse();

      if (isCommonMandatoryCourse(selectedCourse, application.getAcademicYear())) {
         throw new IllegalArgumentException("AI exemption evaluation cannot be run for common mandatory courses");
      }

      if (selectedCourse.getCoursePdfPath() == null || selectedCourse.getCoursePdfPath().isBlank()) {
         throw new ResourceNotFoundException("Course content PDF was not uploaded for this course");
      }

      exemptionRepo.deleteBySelectedCourse_Id(courseId);

      Resource pdf = fileStorageService.loadFile(selectedCourse.getCoursePdfPath());

      String text = pdfExtractionService.extractRawTextFromResource(pdf);

      if (Boolean.TRUE.equals(selectedCourse.getIsCombinedPdf())) {
         text = courseContentSplitterService
               .findCourseContent(text, selectedCourse.getCourseCode(), selectedCourse.getCourseName())
               .orElseThrow(() -> new ResourceNotFoundException(String.format(
                     "content of the course %s couldn't be found in the combined course pdf",
                     selectedCourse.getCourseCode())));
      }

      CourseContentDto contentDto = aiService.analyzeCourseContents(text);

      System.out.println(contentDto);

      String courseName = selectedCourse.getCourseName();
      String courseContent = contentDto.getCourseContents();

      List<Document> documents = vectorStoreService.findSimilarCourses(courseName,
            courseContent, application.getAcademicYear());

      for (Document doc : documents) {

         String targetText = String.format(
               "=== ÜNİVERSİTEMİZİN DERSİ (REFERANS / MUAF OLUNMAK İSTENEN DERS) ===\nDers Adı: %s\nMüfredat:\n%s\n\n",
               doc.getMetadata().get("courseName"), doc.getText());

         String sourceText = String.format(
               "=== ÖĞRENCİNİN ALDIĞI DERS (BAŞKA KURUM) ===\nDers Adı: %s\nMüfredat:\n%s",
               courseName, courseContent);

         ExemptionDto exemptionDto = llmService.converse(AiModel.geminiHelium, EXEMPTION_PROMPT, targetText + sourceText,
               ExemptionDto.class);

         LLMExemptionReport exemptionReport = mapper.toEntity(exemptionDto, selectedCourse, doc);

         exemptionRepo.save(exemptionReport);

         ExemptionResponseDto exemptionResponseDto = mapper.toDto(exemptionReport);
         responseDtos.add(exemptionResponseDto);

      }
      return responseDtos;

   }

   public List<ExemptionResponseDto> getReports(long courseId) {
      List<LLMExemptionReport> exemptionReports = exemptionRepo.findSelectedCourseByCourseId(courseId);

      return exemptionReports.stream().map(x -> mapper.toDto(x)).toList();
   }

   private boolean isCommonMandatoryCourse(SelectedCourse selectedCourse, String academicYear) {
      if (selectedCourse.getCourseType() == CourseType.COMMON_MANDATORY) {
         return true;
      }

      if (selectedCourse.getCourseExemptionReport() != null) {
         String targetCourseCode = selectedCourse.getCourseExemptionReport().getTargetCourseCode();
         if (targetCourseCode != null && !targetCourseCode.isBlank()) {
            return erciyesCourseService.findCourseType(academicYear, targetCourseCode) == CourseType.COMMON_MANDATORY;
         }
      }

      return false;
   }

}
