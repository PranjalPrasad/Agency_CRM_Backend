package com.DM.CRM.util;

import com.DM.CRM.exception.ValidationException;
import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** First sheet of an .xlsx / .xls file, or a .csv file, as rows of text. Date cells become yyyy-MM-dd. */
public final class SheetReader {

    private SheetReader() {
    }

    public static List<List<String>> read(InputStream input, String fileName, int maxRows) {
        String name = fileName == null ? "" : fileName.toLowerCase();
        try {
            if (name.endsWith(".csv")) {
                return readCsv(input, maxRows);
            }
            if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
                return readExcel(input, maxRows);
            }
        } catch (IOException | CsvException | RuntimeException e) {
            if (e instanceof ValidationException validation) {
                throw validation;
            }
            throw new ValidationException("This file could not be read. Use the template.");
        }
        throw new ValidationException("Use an Excel or CSV file");
    }

    private static List<List<String>> readCsv(InputStream input, int maxRows) throws IOException, CsvException {
        List<List<String>> rows = new ArrayList<>();
        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
             CSVReader csv = new CSVReader(reader)) {
            String[] line;
            while ((line = csv.readNext()) != null) {
                List<String> row = new ArrayList<>();
                for (String value : line) {
                    // Excel writes a hidden marker before the first header
                    row.add(value.replace("\uFEFF", "").trim());
                }
                add(rows, row, maxRows);
            }
        }
        return rows;
    }

    private static List<List<String>> readExcel(InputStream input, int maxRows) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheetAt(0);
            for (Row source : sheet) {
                List<String> row = new ArrayList<>();
                for (int i = 0; i < source.getLastCellNum() && i < 50; i++) {
                    Cell cell = source.getCell(i);
                    if (cell == null) {
                        row.add("");
                    } else if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                        row.add(cell.getLocalDateTimeCellValue().toLocalDate().toString());
                    } else {
                        row.add(formatter.formatCellValue(cell).trim());
                    }
                }
                add(rows, row, maxRows);
            }
        }
        return rows;
    }

    /** Empty lines are skipped. The limit counts the header as one row. */
    private static void add(List<List<String>> rows, List<String> row, int maxRows) {
        if (row.stream().allMatch(String::isBlank)) {
            return;
        }
        if (rows.size() > maxRows) {
            throw new ValidationException("A file can have at most " + maxRows + " rows");
        }
        rows.add(row);
    }
}