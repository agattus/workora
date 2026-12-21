package com.workora.reports;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DailySiteReportApiTest extends WorkoraIntegrationTest {

    private static final byte[] PDF = "%PDF-1.4 report".getBytes(StandardCharsets.US_ASCII);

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
    void ownerCreatesEditsSubmitsAndReviews() throws Exception {
        JsonNode ownerSession = bootstrap("Report Co", "Asha Rao", "reports-owner@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-REP", "Yard A", "YA-1");
        LocalDate today = companyToday(tenantId);

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today.plusDays(1), "Draft", 0, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FUTURE_REPORT_DATE"));

        JsonNode created = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Poured footings", 12, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.labourCount").value(12))
                .andExpect(jsonPath("$.data.siteCode").value("YA-1"))
                .andReturn());
        String reportId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Duplicate", 1, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_REPORT_DATE"));

        mockMvc.perform(patch("/api/v1/daily-reports/" + reportId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Poured footings and columns", 14, 99L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STALE_VERSION"));

        JsonNode updated = read(mockMvc.perform(patch("/api/v1/daily-reports/" + reportId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Poured footings and columns", 14, version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workDone").value("Poured footings and columns"))
                .andReturn());

        JsonNode emptyDraft = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today.minusDays(1), "", null, null)))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(post("/api/v1/daily-reports/" + emptyDraft.path("data").path("id").asText() + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(emptyDraft.path("data").path("version").asLong())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        JsonNode submitted = read(mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(updated.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.submittedByName").value("Asha Rao"))
                .andReturn());
        mockMvc.perform(patch("/api/v1/daily-reports/" + reportId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Cannot edit", 1, submitted.path("data").path("version").asLong())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REPORT_NOT_EDITABLE"));

        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/review")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"Approved"}
                                """.formatted(submitted.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVIEWED"))
                .andExpect(jsonPath("$.data.reviewNote").value("Approved"));
        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/return")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"Too late"}
                                """.formatted(submitted.path("data").path("version").asLong() + 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REPORT_NOT_REVIEWABLE"));

        mockMvc.perform(get("/api/v1/daily-reports?siteId=" + siteId + "&size=1")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(2))
                .andExpect(jsonPath("$.meta.totalPages").value(2))
                .andExpect(jsonPath("$.data.length()").value(1));
        Integer createdLogs = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action = 'DAILY_REPORT_CREATED'", Integer.class);
        assertTrue(createdLogs >= 2);
    }

    @Test
    void returnKeepsHistoryAndAllowsResubmit() throws Exception {
        JsonNode ownerSession = bootstrap("Return Co", "Ravi Shah", "reports-return@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-RET", "Yard B", "YB-1");
        LocalDate today = companyToday(tenantId);
        JsonNode created = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Steel fixing", 8, null)))
                .andExpect(status().isOk())
                .andReturn());
        String reportId = created.path("data").path("id").asText();
        JsonNode submitted = read(mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(created.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/return")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s}
                                """.formatted(submitted.path("data").path("version").asLong())))
                .andExpect(status().isBadRequest());
        JsonNode returned = read(mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/return")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"Add safety notes"}
                                """.formatted(submitted.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"))
                .andExpect(jsonPath("$.data.lastReturnNote").value("Add safety notes"))
                .andExpect(jsonPath("$.data.returnHistory.length()").value(1))
                .andReturn());
        JsonNode edited = read(mockMvc.perform(patch("/api/v1/daily-reports/" + reportId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Steel fixing. Rails tagged.", 8, returned.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(edited.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.lastReturnNote").value("Add safety notes"))
                .andExpect(jsonPath("$.data.returnHistory.length()").value(1));
        Integer resubmitted = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action = 'DAILY_REPORT_RESUBMITTED'", Integer.class);
        assertEquals(1, resubmitted);
    }

    @Test
    void companyTimezoneRejectsDatesAfterLocalToday() throws Exception {
        JsonNode ownerSession = bootstrap("Tz Co", "Tz Owner", "reports-tz@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String siteId = createSite(owner, "P-TZ", "Yard TZ", "TZ-1");
        jdbcTemplate.update("update companies set timezone = ? where tenant_id = ?", "Pacific/Kiritimati", tenantId);
        LocalDate companyToday = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));
        LocalDate utcToday = LocalDate.now(ZoneOffset.UTC);
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(companyToday, "Today in company zone", 1, null)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(companyToday.plusDays(1), "Tomorrow", 1, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FUTURE_REPORT_DATE"));
        if (utcToday.isAfter(companyToday)) {
            mockMvc.perform(post("/api/v1/sites/" + createSite(owner, "P-TZ2", "Yard TZ2", "TZ-2") + "/daily-reports")
                            .header("Authorization", "Bearer " + owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(reportBody(utcToday, "UTC today is already tomorrow here", 1, null)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("FUTURE_REPORT_DATE"));
        }
    }

    @Test
    void projectAccessAndRolesGateReportsAndPhotos() throws Exception {
        JsonNode ownerSession = bootstrap("Gate Reports", "Owner G", "gate-reports@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership manager = member(tenantId, "gate-rep-pm@example.com", "Pat Manager", RoleCode.PROJECT_MANAGER);
        Membership supervisor = member(tenantId, "gate-rep-ss@example.com", "Sue Supervisor", RoleCode.SITE_SUPERVISOR);
        Membership accountant = member(tenantId, "gate-rep-acc@example.com", "Ann Accountant", RoleCode.ACCOUNTANT);
        Membership employee = member(tenantId, "gate-rep-emp@example.com", "Eli Employee", RoleCode.EMPLOYEE);
        String managerToken = loginToken("gate-rep-pm@example.com");
        String supervisorToken = loginToken("gate-rep-ss@example.com");
        String accountantToken = loginToken("gate-rep-acc@example.com");
        String employeeToken = loginToken("gate-rep-emp@example.com");
        String clientId = createClient(owner, "Gate Client");
        String projectId = createProject(owner, clientId, "P-GR", "Gated reports");
        JsonNode site = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Platform", "PL-1", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        String siteId = site.path("data").path("id").asText();
        LocalDate today = companyToday(tenantId);

        mockMvc.perform(get("/api/v1/daily-reports").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/daily-reports").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "No access", 1, null)))
                .andExpect(status().isNotFound());

        assignProject(owner, projectId, manager.getId(), "MANAGER");
        assignProject(owner, projectId, supervisor.getId(), "SUPERVISOR");
        assignProject(owner, projectId, accountant.getId(), "VIEWER");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + supervisorToken))
                .andExpect(jsonPath("$.data.permissions[?(@ == 'reports:read')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'reports:submit')]").exists())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'reports:review')]").doesNotExist())
                .andExpect(jsonPath("$.data.permissions[?(@ == 'documents:write')]").doesNotExist());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Unassigned", 1, null)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("REPORT_SUBMIT_NOT_ALLOWED"));
        mockMvc.perform(get("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sites/" + siteId + "/assignments")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"SUPERVISOR"}
                                """.formatted(supervisor.getId())))
                .andExpect(status().isOk());
        JsonNode supervisorDraft = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Assigned diary", 6, null)))
                .andExpect(status().isOk())
                .andReturn());
        String reportId = supervisorDraft.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/review")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"Nope"}
                                """.formatted(supervisorDraft.path("data").path("version").asLong())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/daily-reports/" + reportId).header("Authorization", "Bearer " + accountantToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + accountantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today.minusDays(1), "Accountant", 1, null)))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "photo.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE_REPORT")
                        .param("entityId", reportId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entityType").value("SITE_REPORT"));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "site.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE")
                        .param("entityId", siteId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("DOCUMENT_WRITE_NOT_ALLOWED"));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "project.pdf", "application/pdf", PDF))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("DOCUMENT_WRITE_NOT_ALLOWED"));
        mockMvc.perform(get("/api/v1/documents?entityType=SITE_REPORT&entityId=" + reportId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(get("/api/v1/documents/" + read(mockMvc.perform(get("/api/v1/documents?entityType=SITE_REPORT&entityId=" + reportId)
                        .header("Authorization", "Bearer " + supervisorToken)).andReturn()).path("data").get(0).path("id").asText()
                        + "/download")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));

        JsonNode submitted = read(mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/submit")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(supervisorDraft.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "late.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE_REPORT")
                        .param("entityId", reportId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REPORT_NOT_EDITABLE"));
        mockMvc.perform(post("/api/v1/daily-reports/" + reportId + "/review")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%s,"note":"OK"}
                                """.formatted(submitted.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVIEWED"));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "reviewed.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE_REPORT")
                        .param("entityId", reportId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REPORT_NOT_EDITABLE"));

        String other = otherTenantToken("gate-rep-other@example.com");
        mockMvc.perform(get("/api/v1/daily-reports/" + reportId).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "steal.pdf", "application/pdf", PDF))
                        .param("entityType", "SITE_REPORT")
                        .param("entityId", reportId)
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
    }

    @Test
    void closedSiteRejectsNewAndSubmittedReports() throws Exception {
        JsonNode ownerSession = bootstrap("Close Reports", "Owner C", "close-reports@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        String clientId = createClient(owner, "Close Client");
        String projectId = createProject(owner, clientId, "P-CR", "Closing reports");
        JsonNode createdSite = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track", "TR-1", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        String siteId = createdSite.path("data").path("id").asText();
        LocalDate today = companyToday(tenantId);
        JsonNode held = read(mockMvc.perform(patch("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track", "TR-1", "ON_HOLD", createdSite.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode draft = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Hold day", 2, null)))
                .andExpect(status().isOk())
                .andReturn());
        JsonNode completed = read(mockMvc.perform(patch("/api/v1/sites/" + siteId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track", "TR-1", "COMPLETED", held.path("data").path("version").asLong())))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today.minusDays(1), "Too late", 1, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SITE_CLOSED"));
        mockMvc.perform(post("/api/v1/daily-reports/" + draft.path("data").path("id").asText() + "/submit")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(draft.path("data").path("version").asLong())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SITE_CLOSED"));

        JsonNode cancelled = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track B", "TR-2", "ACTIVE", null)))
                .andExpect(status().isOk())
                .andReturn());
        mockMvc.perform(patch("/api/v1/sites/" + cancelled.path("data").path("id").asText())
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(siteBody("Track B", "TR-2", "CANCELLED", cancelled.path("data").path("version").asLong())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sites/" + cancelled.path("data").path("id").asText() + "/daily-reports")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reportBody(today, "Cancelled", 1, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SITE_CLOSED"));
        assertEquals("COMPLETED", completed.path("data").path("status").asText());
    }

    private LocalDate companyToday(UUID tenantId) {
        String timezone = jdbcTemplate.queryForObject(
                "select timezone from companies where tenant_id = ?", String.class, tenantId);
        return LocalDate.now(ZoneId.of(timezone));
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

    private String reportBody(LocalDate date, String workDone, Integer labour, Long version) {
        String versionField = version == null ? "" : ",\"version\":" + version;
        String labourField = labour == null ? "" : ",\"labourCount\":" + labour;
        return """
                {"reportDate":"%s","weather":"Clear","workDone":"%s","plannedNextDay":"Cure","issues":"None","safetyNotes":"PPE on","staffCount":2,"visitorCount":0%s%s}
                """.formatted(date, workDone, labourField, versionField);
    }

    private String versionBody(long version) {
        return """
                {"version":%s}
                """.formatted(version);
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
        Tenant tenant = tenantRepository.save(new Tenant(UUID.randomUUID(), "Other " + email, "other-" + Math.abs(email.hashCode()), TenantStatus.ACTIVE, now));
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
