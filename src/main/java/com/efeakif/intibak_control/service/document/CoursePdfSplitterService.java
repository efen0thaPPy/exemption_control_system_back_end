package com.efeakif.intibak_control.service.document;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.Splitter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import com.efeakif.intibak_control.service.document.CourseContentSplitterService.CourseSection;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CoursePdfSplitterService {

    private static final float CROP_MARGIN = 4;

    private final CourseContentSplitterService courseContentSplitterService;

    public Optional<Resource> splitCoursePdf(Resource pdf, String courseCode, String courseName) {

        try (PDDocument document = Loader.loadPDF(pdf.getContentAsByteArray())) {

            List<PdfLine> pdfLines = new LineStripper().extractLines(document);
            List<String> lines = pdfLines.stream().map(PdfLine::text).toList();

            Optional<CourseSection> section = courseContentSplitterService.findCourseSection(lines, courseCode,
                    courseName);

            if (section.isEmpty())
                return Optional.empty();

            return Optional.of(extractSection(document, pdfLines, lines, section.get()));

        } catch (IOException ex) {
            throw new RuntimeException("failed to split the course pdf " + ex.getMessage());
        }

    }

    private Resource extractSection(PDDocument document, List<PdfLine> pdfLines, List<String> lines,
            CourseSection section) throws IOException {

        int start = section.start();
        int end = section.end();

        int firstPage = pdfLines.get(start).page();
        int linesAboveStart = start - firstLineOfPage(pdfLines, start);
        boolean startsWithPage = linesAboveStart <= section.lead();

        int lastPage = document.getNumberOfPages();
        boolean cropsBottom = false;

        if (end < pdfLines.size()) {
            int top = courseContentSplitterService.findHeadingTop(lines, end);
            int linesAboveEnd = end - firstLineOfPage(pdfLines, end);
            boolean nextStartsWithPage = top <= end - linesAboveEnd
                    || (startsWithPage && linesAboveStart > 0 && Math.abs(linesAboveEnd - linesAboveStart) <= 2);

            lastPage = pdfLines.get(end).page();

            if (lastPage > firstPage && nextStartsWithPage)
                lastPage--;
            else
                cropsBottom = true;
        }

        Splitter splitter = new Splitter();
        splitter.setStartPage(firstPage);
        splitter.setEndPage(lastPage);
        splitter.setSplitAtPage(lastPage - firstPage + 1);

        try (PDDocument courseDocument = splitter.split(document).get(0);
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            if (cropsBottom)
                cropBottom(courseDocument.getPage(lastPage - firstPage),
                        pdfLines.get(courseContentSplitterService.findHeadingTop(lines, end)).top());

            if (!startsWithPage)
                cropTop(courseDocument.getPage(0),
                        pdfLines.get(courseContentSplitterService.findHeadingTop(lines, start)).top());

            courseDocument.save(output);
            return new ByteArrayResource(output.toByteArray());
        }

    }

    private int firstLineOfPage(List<PdfLine> pdfLines, int index) {

        int first = index;
        while (first > 0 && pdfLines.get(first - 1).page() == pdfLines.get(index).page())
            first--;

        return first;

    }

    private void cropTop(PDPage page, float top) {

        PDRectangle box = page.getCropBox();
        float height = Math.min(box.getHeight(), box.getHeight() - top + CROP_MARGIN);

        if (page.getRotation() == 0 && height > 0)
            page.setCropBox(new PDRectangle(box.getLowerLeftX(), box.getLowerLeftY(), box.getWidth(), height));

    }

    private void cropBottom(PDPage page, float bottom) {

        PDRectangle box = page.getCropBox();
        float height = Math.min(box.getHeight(), bottom - CROP_MARGIN);

        if (page.getRotation() == 0 && height > 0)
            page.setCropBox(new PDRectangle(box.getLowerLeftX(), box.getUpperRightY() - height, box.getWidth(),
                    height));

    }

    private record PdfLine(String text, int page, float top) {
    }

    private static class LineStripper extends PDFTextStripper {

        private final List<PdfLine> lines = new ArrayList<>();
        private final StringBuilder line = new StringBuilder();
        private float top = Float.MAX_VALUE;

        LineStripper() throws IOException {
            setSortByPosition(true);
        }

        List<PdfLine> extractLines(PDDocument document) throws IOException {
            getText(document);
            return lines;
        }

        @Override
        protected void writeString(String text, List<TextPosition> positions) throws IOException {
            line.append(text);
            for (TextPosition position : positions)
                top = Math.min(top, position.getYDirAdj() - position.getHeightDir());
        }

        @Override
        protected void writeWordSeparator() throws IOException {
            line.append(getWordSeparator());
        }

        @Override
        protected void writeLineSeparator() throws IOException {
            finishLine();
        }

        @Override
        protected void endPage(PDPage page) throws IOException {
            finishLine();
        }

        private void finishLine() {
            String text = line.toString().strip();
            if (!text.isEmpty())
                lines.add(new PdfLine(text, getCurrentPageNo(), top));
            line.setLength(0);
            top = Float.MAX_VALUE;
        }

    }

}