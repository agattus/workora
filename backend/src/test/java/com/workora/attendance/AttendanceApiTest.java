package com.workora.attendance;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.domain.UserAccount;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.RoleRepository;
import com.workora.identity.repo.UserAccountRepository;
import com.workora.tenant.Tenant;
import com.workora.tenant.TenantRepository;
import com.workora.tenant.TenantStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AttendanceApiTest extends WorkoraIntegrationTest {

    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private MembershipRepository membershipRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void ownerRecordsNamedAttendanceWithoutLoginsAndReviewsIt() throws Exception {
        JsonNode ownerSession = bootstrap("Attend Co", "Asha Rao", "attend-owner@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-AT", "Yard A", "YA-1");
        LocalDate today = companyToday(tenantId);
        String present = createWorker(owner, "W-100", "Ravi Kumar", "CONTRACTOR");
        String half = createWorker(owner, "W-101", "Meera Shah", "EMPLOYEE");
        String absent = createWorker(owner, "W-102", "Temporary Hand", "TEMPORARY");
        String leave = createWorker(owner, "W-103", "On Leave", "EMPLOYEE");

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today.plusDays(1), present, "PRESENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FUTURE_ATTENDANCE_DATE"));

        JsonNode created = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today, present, "PRESENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.entries[0].fullName").value("Ravi Kumar"))
                .andExpect(jsonPath("$.data.entries[0].workerCode").value("W-100"))
                .andExpect(jsonPath("$.data.entries[0].membershipId").doesNotExist())
                .andReturn());
        String sheetId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today, half, "PRESENT")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_ATTENDANCE_DATE"));

        JsonNode saved = read(mockMvc.perform(patch("/api/v1/attendance/" + sheetId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody(version, entries(
                                present, "PRESENT", "On track",
                                half, "HALF_DAY", null,
                                absent, "ABSENT", "No show",
                                leave, "LEAVE", "Approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.presentCount").value(1))
                .andExpect(jsonPath("$.data.summary.absentCount").value(1))
                .andExpect(jsonPath("$.data.summary.halfDayCount").value(1))
                .andExpect(jsonPath("$.data.summary.leaveCount").value(1))
                .andExpect(jsonPath("$.data.summary.effectiveHeadcount").value(1.5))
                .andExpect(jsonPath("$.data.summary.source").value("ATTENDANCE_SHEET"))
                .andReturn());
        version = saved.path("data").path("version").asLong();

        JsonNode submitted = read(mockMvc.perform(post("/api/v1/attendance/" + sheetId + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andReturn());
        mockMvc.perform(patch("/api/v1/attendance/" + sheetId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody(submitted.path("data").path("version").asLong(),
                                entries(present, "ABSENT", null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ATTENDANCE_NOT_EDITABLE"));

        JsonNode returned = read(mockMvc.perform(post("/api/v1/attendance/" + sheetId + "/return")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"Fix remarks"}
                                """.formatted(submitted.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"))
                .andReturn());
        JsonNode resubmitted = read(mockMvc.perform(post("/api/v1/attendance/" + sheetId + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(returned.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andReturn());
        mockMvc.perform(post("/api/v1/attendance/" + sheetId + "/review")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"Looks correct"}
                                """.formatted(resubmitted.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVIEWED"));
        mockMvc.perform(patch("/api/v1/attendance/" + sheetId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody(resubmitted.path("data").path("version").asLong() + 1,
                                entries(present, "PRESENT", null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ATTENDANCE_NOT_EDITABLE"));

        Integer createdAudit = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action = 'ATTENDANCE_CREATED'", Integer.class);
        Integer submittedAudit = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action in ('ATTENDANCE_SUBMITTED','ATTENDANCE_RESUBMITTED')",
                Integer.class);
        Integer reviewedAudit = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action = 'ATTENDANCE_REVIEWED'", Integer.class);
        assertEquals(1, createdAudit);
        assertEquals(2, submittedAudit);
        assertEquals(1, reviewedAudit);
    }

    @Test
    void inactiveWorkersStayOnHistoryAndCannotBeNewlyAdded() throws Exception {
        JsonNode ownerSession = bootstrap("Inactive Attend", "Owner I", "attend-inactive@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-IN", "Yard I", "YI-1");
        LocalDate today = companyToday(tenantId);
        String kept = createWorker(owner, "W-200", "Kept Worker", "EMPLOYEE");
        String later = createWorker(owner, "W-201", "Later Worker", "CONTRACTOR");
        JsonNode created = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today.minusDays(1), kept, "PRESENT")))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode worker = read(mockMvc.perform(get("/api/v1/workers/" + kept)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(patch("/api/v1/workers/" + kept)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody("W-200", "Kept Worker", "EMPLOYEE", "INACTIVE",
                                worker.path("data").path("version").asLong())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/attendance/" + created.path("data").path("id").asText())
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entries[0].fullName").value("Kept Worker"))
                .andExpect(jsonPath("$.data.entries[0].workerStatus").value("INACTIVE"));

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today, kept, "PRESENT")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("WORKER_INACTIVE"));

        JsonNode todaySheet = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today, later, "PRESENT")))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(patch("/api/v1/attendance/" + todaySheet.path("data").path("id").asText())
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody(todaySheet.path("data").path("version").asLong(),
                                entries(later, "PRESENT", null, kept, "ABSENT", "Left"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("WORKER_INACTIVE"));
    }

    @Test
    void authorizationUsesSiteAssignmentNotWorkerLogins() throws Exception {
        JsonNode ownerSession = bootstrap("Gate Attend", "Owner G", "gate-attend@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership manager = member(tenantId, "gate-att-pm@example.com", "Pat Manager", RoleCode.PROJECT_MANAGER);
        Membership supervisor = member(tenantId, "gate-att-ss@example.com", "Sue Supervisor", RoleCode.SITE_SUPERVISOR);
        Membership accountant = member(tenantId, "gate-att-acc@example.com", "Ann Accountant", RoleCode.ACCOUNTANT);
        Membership employee = member(tenantId, "gate-att-emp@example.com", "Eli Employee", RoleCode.EMPLOYEE);
        String managerToken = loginToken("gate-att-pm@example.com");
        String supervisorToken = loginToken("gate-att-ss@example.com");
        String accountantToken = loginToken("gate-att-acc@example.com");
        String employeeToken = loginToken("gate-att-emp@example.com");
        String otherToken = otherTenantToken("gate-att-other@example.com");
        String clientId = createClient(owner, "Gate Client");
        String projectId = createProject(owner, clientId, "P-GA", "Gated attendance");
        JsonNode site = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Platform", "PL-1", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        String siteId = site.path("data").path("id").asText();
        LocalDate today = companyToday(tenantId);
        String workerId = createWorker(owner, "W-300", "No Login Worker", "CONTRACTOR");

        mockMvc.perform(get("/api/v1/attendance").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/attendance").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sites/" + UUID.randomUUID() + "/attendance")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/attendance/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/attendance").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());

        assignProject(owner, projectId, manager.getId(), "MANAGER");
        assignProject(owner, projectId, supervisor.getId(), "SUPERVISOR");
        assignProject(owner, projectId, accountant.getId(), "VIEWER");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + supervisorToken))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'attendance:read')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'attendance:submit')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'attendance:review')]").doesNotExist());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today, workerId, "PRESENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ATTENDANCE_SUBMIT_NOT_ALLOWED"));

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"SUPERVISOR"}
                                """.formatted(supervisor.getId())))
                .andExpect(status().isOk());
        JsonNode supervisorDraft = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today, workerId, "PRESENT")))
                .andExpect(status().isOk())
                .andReturn());
        String sheetId = supervisorDraft.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/attendance/" + sheetId + "/review")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"Nope"}
                                """.formatted(supervisorDraft.path("data").path("version").asLong())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/attendance/" + sheetId).header("Authorization", "Bearer " + accountantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entries[0].fullName").value("No Login Worker"));
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + accountantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today.minusDays(1), workerId, "PRESENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/attendance/" + sheetId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/projects/" + projectId + "/members/" + supervisor.getId())
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        assignProject(owner, projectId, supervisor.getId(), "SUPERVISOR");
        mockMvc.perform(post("/api/v1/attendance/" + sheetId + "/submit")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(supervisorDraft.path("data").path("version").asLong())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ATTENDANCE_SUBMIT_NOT_ALLOWED"));
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today.minusDays(1), workerId, "HALF_DAY")))
                .andExpect(status().isOk());
    }

    @Test
    void dailyReportShowsNamedAttendanceWithoutOverwritingLabourCount() throws Exception {
        JsonNode ownerSession = bootstrap("Report Attend", "Owner R", "report-attend@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-RA", "Yard R", "YR-1");
        LocalDate today = companyToday(tenantId);
        String present = createWorker(owner, "W-400", "Present Worker", "EMPLOYEE");
        String half = createWorker(owner, "W-401", "Half Worker", "CONTRACTOR");
        JsonNode report = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Poured footings", 12, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.labourCount").value(12))
                .andExpect(jsonPath("$.data.attendanceSummary").doesNotExist())
                .andReturn());
        String reportId = report.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(report.path("data").path("version").asLong())))
                .andExpect(status().isOk());
        JsonNode submittedReport = read(mockMvc.perform(get("/api/v1/daily-reports/" + reportId)
                        .header("Authorization", "Bearer " + owner))
                .andReturn());
        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/review")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s}
                                """.formatted(submittedReport.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVIEWED"))
                .andExpect(jsonPath("$.data.labourCount").value(12));

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"attendanceDate":"%s","entries":[
                                  {"workerId":"%s","status":"PRESENT"},
                                  {"workerId":"%s","status":"HALF_DAY"}
                                ]}
                                """.formatted(today, present, half)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/daily-reports/" + reportId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVIEWED"))
                .andExpect(jsonPath("$.data.labourCount").value(12))
                .andExpect(jsonPath("$.data.attendanceSummary.presentCount").value(1))
                .andExpect(jsonPath("$.data.attendanceSummary.halfDayCount").value(1))
                .andExpect(jsonPath("$.data.attendanceSummary.effectiveHeadcount").value(1.5))
                .andExpect(jsonPath("$.data.attendanceSummary.source").value("ATTENDANCE_SHEET"));
        Integer labourStill = jdbcTemplate.queryForObject(
                "select labour_count from daily_site_reports where id = ?::uuid", Integer.class, UUID.fromString(reportId));
        assertEquals(12, labourStill);
        assertEquals("REVIEWED", jdbcTemplate.queryForObject(
                "select status from daily_site_reports where id = ?::uuid", String.class, UUID.fromString(reportId)));
    }

    @Test
    void companyTimezoneRejectsDatesAfterLocalToday() throws Exception {
        JsonNode ownerSession = bootstrap("Tz Attend", "Tz Owner", "attend-tz@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-TZ", "Yard TZ", "TZ-1");
        String workerId = createWorker(owner, "W-TZ", "Tz Worker", "EMPLOYEE");
        jdbcTemplate.update("update companies set timezone = ? where tenant_id = ?", "Pacific/Kiritimati", tenantId);
        LocalDate companyToday = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));
        LocalDate utcToday = LocalDate.now(ZoneOffset.UTC);
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(companyToday, workerId, "PRESENT")))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sites/" + createSite(owner, "P-TZ2", "Yard TZ2", "TZ-2") + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(companyToday.plusDays(1), workerId, "PRESENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FUTURE_ATTENDANCE_DATE"));
        if (utcToday.isAfter(companyToday)) {
            mockMvc.perform(post("/api/v1/sites/" + createSite(owner, "P-TZ3", "Yard TZ3", "TZ-3") + "/attendance")
                            .header("Authorization", "Bearer " + owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createBody(utcToday, workerId, "PRESENT")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("FUTURE_ATTENDANCE_DATE"));
        }
        assertTrue(companyToday != null);
    }

    @Test
    void duplicateWorkerOnSheetIsRejectedAndEmptySubmitFails() throws Exception {
        JsonNode ownerSession = bootstrap("Dup Attend", "Owner D", "dup-attend@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-DUP", "Yard D", "YD-1");
        LocalDate today = companyToday(tenantId);
        String workerId = createWorker(owner, "W-500", "Dup Worker", "EMPLOYEE");
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"attendanceDate":"%s","entries":[
                                  {"workerId":"%s","status":"PRESENT"},
                                  {"workerId":"%s","status":"ABSENT"}
                                ]}
                                """.formatted(today, workerId, workerId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_WORKER_ATTENDANCE"));
        JsonNode empty = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"attendanceDate":"%s","entries":[]}
                                """.formatted(today)))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(post("/api/v1/attendance/" + empty.path("data").path("id").asText() + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(empty.path("data").path("version").asLong())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ATTENDANCE_EMPTY"));
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/attendance")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(today.minusDays(1), UUID.randomUUID().toString(), "PRESENT")))
                .andExpect(status().isNotFound());
    }

    private String createWorker(String token, String code, String name, String type) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/workers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workerBody(code, name, type, "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createSite(String token, String projectNumber, String name, String code) throws Exception {
        String clientId = createClient(token, name + " Client");
        String projectId = createProject(token, clientId, projectNumber, name + " job");
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody(name, code, "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private void assignProject(String token, String projectId, UUID membershipId, String assignment) throws Exception {
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"%s","primary":false}
                                """.formatted(membershipId, assignment)))
                .andExpect(status().isOk());
    }

    private LocalDate companyToday(UUID tenantId) {
        String timezone = jdbcTemplate.queryForObject(
                "select timezone from companies where tenant_id = ?", String.class, tenantId);
        return LocalDate.now(ZoneId.of(timezone));
    }

    private String createBody(LocalDate date, String workerId, String status) {
        return """
                {"attendanceDate":"%s","entries":[{"workerId":"%s","status":"%s"}]}
                """.formatted(date, workerId, status);
    }

    private String saveBody(long version, String entriesJson) {
        return """
                {"version":%s,"entries":%s}
                """.formatted(version, entriesJson);
    }

    private String entries(String... values) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < values.length; i += 3) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append("{\"workerId\":\"").append(values[i])
                    .append("\",\"status\":\"").append(values[i + 1]).append("\"");
            if (values[i + 2] != null) {
                builder.append(",\"remarks\":\"").append(values[i + 2]).append("\"");
            }
            builder.append('}');
        }
        return builder.append(']').toString();
    }

    private String versionBody(long version) {
        return """
                {"version":%s}
                """.formatted(version);
    }

    private String reportBody(LocalDate date, String workDone, Integer labour, Long version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        String labourField = labour == null ? "" : ",\"labourCount\":" + labour;
        return """
                {"reportDate":"%s","weather":"Clear","workDone":"%s","plannedNextDay":"Cure","issues":"None","safetyNotes":"PPE on","staffCount":2,"visitorCount":0%s%s}
                """.formatted(date, workDone, labourField, versionField);
    }

    private String workerBody(String code, String name, String type, String status, Long version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        return """
                {"workerCode":"%s","fullName":"%s","employmentType":"%s","status":"%s"%s}
                """.formatted(code, name, type, status, versionField);
    }

    private String siteBody(String name, String code, String status, Long version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        return """
                {"name":"%s","siteCode":"%s","description":"Platform work","city":"Pune","country":"India","status":"%s","startDate":"2026-01-01","expectedCompletionDate":"2026-12-31"%s}
                """.formatted(name, code, status, versionField);
    }

    private String createClient(String token, String name) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"%s","status":"ACTIVE"}
                                """.formatted(name)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createProject(String token, String clientId, String number, String name) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"%s","name":"%s","clientId":"%s","status":"ACTIVE"}
                                """.formatted(number, name, clientId)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private Membership member(UUID tenantId, String email, String name, RoleCode role) {
        Instant now = Instant.now();
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), name, null, now));
        return membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantId, user, roleRepository.findByCode(role).orElseThrow(), now));
    }

    private Tenant otherTenant(String email) {
        Instant now = Instant.now();
        Tenant tenant = tenantRepository.save(new Tenant(
                UUID.randomUUID(), "Other " + email, "other-" + Math.abs(email.hashCode()), TenantStatus.ACTIVE, now));
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), email, passwordEncoder.encode("ChangeMe_123"), "Other Owner", null, now));
        membershipRepository.save(new Membership(
                UUID.randomUUID(), tenant.getId(), user, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));
        return tenant;
    }

    private String otherTenantToken(String email) throws Exception {
        otherTenant(email);
        return loginToken(email);
    }

    private String token(JsonNode session) {
        return session.path("accessToken").asText();
    }

    private String loginToken(String email) throws Exception {
        return token(login(email, "ChangeMe_123"));
    }

    private JsonNode read(org.springframework.test.web.servlet.MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
