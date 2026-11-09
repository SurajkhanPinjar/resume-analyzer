package com.resume_analyzer.service;

import com.resume_analyzer.dto.CandidateScore;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.List;

@Service
@Slf4j
public class ExcelExportService {

    public byte[] export(List<CandidateScore> candidates) {

        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Ranked Candidates");

            // ================= STYLES =================
            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle wrapStyle = createWrapStyle(workbook);

            // ================= HEADER =================
            Row header = sheet.createRow(0);

            String[] columns = {
                    "Candidate ID",
                    "Name",
                    "Email",
                    "Phone",
                    "Overall Score",
                    "Confidence",
                    "Strengths",
                    "Gaps",
                    "Recommendation"
            };

            for (int i = 0; i < columns.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(columns[i]);
                cell.setCellStyle(headerStyle);
            }

            // Freeze header row
            sheet.createFreezePane(0, 1);

            // ================= DATA =================
            int rowIdx = 1;

            for (CandidateScore c : candidates) {

                Row row = sheet.createRow(rowIdx++);

                row.createCell(0).setCellValue(safe(c.getCandidateId()));
                row.createCell(1).setCellValue(safe(c.getName()));
                row.createCell(2).setCellValue(safe(c.getEmail()));
                row.createCell(3).setCellValue(safe(c.getPhone()));

                // Scores
                setNumeric(row.createCell(4), Double.valueOf(c.getOverallScore()));
                setNumeric(row.createCell(5), c.getConfidence());

                // Lists
                Cell strengthsCell = row.createCell(6);
                strengthsCell.setCellValue(joinSafe(c.getStrengths()));
                strengthsCell.setCellStyle(wrapStyle);

                Cell gapsCell = row.createCell(7);
                gapsCell.setCellValue(joinSafe(c.getGaps()));
                gapsCell.setCellStyle(wrapStyle);

                Cell recCell = row.createCell(8);
                recCell.setCellValue(safe(c.getRecommendation()));
                recCell.setCellStyle(wrapStyle);
            }

            // ================= AUTO SIZE =================
            for (int i = 0; i < columns.length; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(
                        i,
                        Math.min(sheet.getColumnWidth(i), 10000)
                );
            }

            workbook.write(out);
            return out.toByteArray();

        } catch (Exception e) {
            log.error("Excel export failed", e);
            throw new RuntimeException("Failed to export Excel", e);
        }
    }

    // ================= HELPERS =================

    private CellStyle createHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    private CellStyle createWrapStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        style.setWrapText(true);
        style.setVerticalAlignment(VerticalAlignment.TOP);
        return style;
    }

    private void setNumeric(Cell cell, Double value) {
        if (value != null) {
            cell.setCellValue(value);
        } else {
            cell.setCellValue("");
        }
    }

    private String joinSafe(List<String> list) {
        return list == null || list.isEmpty()
                ? ""
                : String.join(", ", list);
    }

    private String safe(String value) {
        return value != null ? value : "";
    }
}