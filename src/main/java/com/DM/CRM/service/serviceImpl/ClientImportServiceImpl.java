package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ClientRequest;
import com.DM.CRM.dto.responseDto.ClientImportRow;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.dto.responseDto.ImportCommitResponse;
import com.DM.CRM.dto.responseDto.ImportPreviewResponse;
import com.DM.CRM.dto.responseDto.ImportRowErrorResponse;
import com.DM.CRM.entity.ImportJob;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.ImportJobRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.ClientHistoryService;
import com.DM.CRM.service.ClientImportService;
import com.DM.CRM.service.ClientService;
import com.DM.CRM.util.SheetReader;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@Transactional
public class ClientImportServiceImpl implements ClientImportService {

    private static final String TYPE = "CLIENTS";
    private static final int MAX_ROWS = 5000;
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final String[] HEADERS = {"Name", "Contact name", "Package", "Industry", "Country", "Currency",
            "Status", "Phone", "Email", "Website", "Time zone", "Manager", "Start date", "End date"};
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9\\- ]{7,19}$");

    private final ImportJobRepository jobRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ClientService clientService;
    private final ClientHistoryService historyService;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public ClientImportServiceImpl(ImportJobRepository jobRepository, ClientRepository clientRepository,
                                   UserRepository userRepository, CurrentUserService currentUserService,
                                   ClientService clientService, ClientHistoryService historyService) {
        this.jobRepository = jobRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientService = clientService;
        this.historyService = historyService;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] template() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Clients");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
                sheet.setColumnWidth(i, 18 * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public ImportPreviewResponse preview(MultipartFile file) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Choose a file first");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ValidationException("File must be 5 MB or smaller");
        }
        List<List<String>> sheet;
        try (InputStream input = file.getInputStream()) {
            sheet = SheetReader.read(input, file.getOriginalFilename(), MAX_ROWS);
        } catch (IOException e) {
            throw new ValidationException("This file could not be read");
        }
        if (sheet.size() < 2) {
            throw new ValidationException("The file has no data rows");
        }
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < sheet.get(0).size(); i++) {
            columns.put(sheet.get(0).get(i).toLowerCase(), i);
        }
        if (!columns.containsKey("name")) {
            throw new ValidationException("The column 'Name' is missing. Use the template.");
        }

        List<ClientImportRow> valid = new ArrayList<>();
        List<ImportRowErrorResponse> errors = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Map<String, Long> managers = new HashMap<>();
        for (User user : userRepository.findAll()) {
            if (user.getRole().isStaff() && user.getStatus() == EntityStatus.ACTIVE) {
                managers.put(user.getFullName().toLowerCase(), user.getId());
                managers.put(user.getEmail().toLowerCase(), user.getId());
            }
        }
        for (int i = 1; i < sheet.size(); i++) {
            List<String> row = sheet.get(i);
            List<String> problems = new ArrayList<>();
            String name = value(row, columns, "name");
            String email = value(row, columns, "email");
            String phone = value(row, columns, "phone");
            String country = value(row, columns, "country").toUpperCase();
            String currency = value(row, columns, "currency").toUpperCase();
            String status = value(row, columns, "status").toUpperCase();
            String zone = value(row, columns, "time zone");
            String manager = value(row, columns, "manager");
            String start = value(row, columns, "start date");
            String end = value(row, columns, "end date");

            if (name.isEmpty()) {
                problems.add("Name is required");
            } else if (!names.add(name.toLowerCase()) || clientRepository.existsByNameIgnoreCase(name)) {
                problems.add("A client with this name already exists");
            }
            tooLong(problems, "Name", name, 150);
            tooLong(problems, "Contact name", value(row, columns, "contact name"), 120);
            tooLong(problems, "Package", value(row, columns, "package"), 60);
            tooLong(problems, "Industry", value(row, columns, "industry"), 80);
            tooLong(problems, "Email", email, 190);
            tooLong(problems, "Website", value(row, columns, "website"), 190);
            if (!email.isEmpty() && !EMAIL.matcher(email).matches()) {
                problems.add("Email is not valid");
            }
            if (!phone.isEmpty() && !PHONE.matcher(phone).matches()) {
                problems.add("Phone must have 7 to 20 digits");
            }
            if (!country.isEmpty() && !country.matches("[A-Z]{2}")) {
                problems.add("Country must be a 2 letter code like IN");
            }
            if (!currency.isEmpty() && !currency.matches("[A-Z]{3}")) {
                problems.add("Currency must be a 3 letter code like INR");
            }
            if (!status.isEmpty() && !List.of("ACTIVE", "PAUSED", "COMPLETED", "INACTIVE").contains(status)) {
                problems.add("Status must be ACTIVE, PAUSED, COMPLETED or INACTIVE");
            }
            if (!zone.isEmpty() && !ZoneId.getAvailableZoneIds().contains(zone)) {
                problems.add("Time zone must be like Asia/Kolkata");
            }
            Long managerId = manager.isEmpty() ? null : managers.get(manager.toLowerCase());
            if (!manager.isEmpty() && managerId == null) {
                problems.add("Manager not found: " + manager);
            }
            LocalDate from = date(problems, "Start date", start);
            LocalDate to = date(problems, "End date", end);
            if (from != null && to != null && to.isBefore(from)) {
                problems.add("End date is before start date");
            }

            if (problems.isEmpty()) {
                valid.add(new ClientImportRow(name, value(row, columns, "contact name"), value(row, columns, "package"),
                        value(row, columns, "industry"), country, currency, status, phone, email,
                        value(row, columns, "website"), zone, managerId == null ? "" : managerId.toString(), start, end));
            } else {
                errors.add(new ImportRowErrorResponse(i + 1, String.join(", ", problems)));
            }
        }

        ImportJob job = new ImportJob();
        job.setType(TYPE);
        String fileName = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        job.setFileName(fileName.length() > 200 ? fileName.substring(fileName.length() - 200) : fileName);
        job.setStatus("PREVIEW");
        job.setRowsJson(jsonMapper.writeValueAsString(valid));
        ImportJob saved = jobRepository.save(job);

        return new ImportPreviewResponse(saved.getId(), sheet.size() - 1, valid.size(), errors.size(),
                errors.stream().limit(100).toList(), valid.stream().limit(5).toList());
    }

    @Override
    public ImportCommitResponse commit(Long importId) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        ImportJob job = jobRepository.lockByIdAndType(importId, TYPE)
                .orElseThrow(() -> new NotFoundException("Import not found"));
        if ("COMMITTED".equals(job.getStatus())) {
            return new ImportCommitResponse(job.getCreatedCount(), job.getSkippedCount());
        }
        List<ClientImportRow> rows = Arrays.asList(jsonMapper.readValue(job.getRowsJson(), ClientImportRow[].class));
        int created = 0;
        int skipped = 0;
        for (ClientImportRow row : rows) {
            // someone may have added the same name after the preview
            if (clientRepository.existsByNameIgnoreCase(row.name())) {
                skipped++;
                continue;
            }
            ClientResponse added = clientService.create(new ClientRequest(row.name(), row.industry(), row.contactName(), row.phone(),
                    row.email(), row.website(), null, null, null, null, null, null, row.managerId(), row.status(),
                    row.country(), row.currency(), row.timeZone(), null, row.plan(), null, null,
                    row.startDate(), row.endDate(), null), null);
            historyService.record(added.id(), added.name(), "Imported", "Added from " + job.getFileName());
            created++;
        }
        job.setStatus("COMMITTED");
        job.setCreatedCount(created);
        job.setSkippedCount(skipped);
        jobRepository.save(job);
        return new ImportCommitResponse(created, skipped);
    }

    private static String value(List<String> row, Map<String, Integer> columns, String column) {
        Integer index = columns.get(column);
        return index == null || index >= row.size() ? "" : row.get(index).trim();
    }

    private static void tooLong(List<String> problems, String label, String value, int max) {
        if (value.length() > max) {
            problems.add(label + " is longer than " + max + " characters");
        }
    }

    private static LocalDate date(List<String> problems, String label, String value) {
        if (value.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            problems.add(label + " must be like 2026-12-31");
            return null;
        }
    }
}