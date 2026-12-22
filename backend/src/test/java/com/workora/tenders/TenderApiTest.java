package com.workora.tenders;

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
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenderApiTest extends WorkoraIntegrationTest {

    private static final byte[] PDF = "%PDF-1.4 tender".getBytes(StandardCharsets.US_ASCII);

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
    void ownerRegistersUpdatesAndMovesTenderThroughLifecycle() throws Exception {
        JsonNode ownerSession = bootstrap("Tender Co", "Asha Rao", "tender-owner@example.com", "ChangeMe_123");
        String owner = token(ownerSession);

        JsonNode created = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-100", "Depot electrical package", "OPEN", "250000.50",
                                "2026-01-01", "2026-02-01", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Depot electrical package"))
                .andExpect(jsonPath("$.data.tenderReference").value("NIT-100"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.estimatedValue").value("250000.50"))
                .andExpect(jsonPath("$.data.currency").value("INR"))
                .andExpect(jsonPath("$.data.allowedTransitions", contains("UNDER_REVIEW", "CANCELLED")))
                .andExpect(jsonPath("$.data.editable").value(true))
                .andReturn());
        String tenderId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();

        mockMvc.perform(get("/api/v1/tenders?q=depot")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Depot electrical package"))
                .andExpect(jsonPath("$.meta.totalElements").value(1));
        mockMvc.perform(get("/api/v1/tenders?deadlineFrom=2026-02-01&deadlineTo=2026-02-01")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(get("/api/v1/tenders?status=SUBMITTED")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(0));

        JsonNode updated = read(mockMvc.perform(patch("/api/v1/tenders/" + tenderId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-100", "Depot electrical package", "RFP", "260000.00",
                                "2026-01-01", "2026-02-15", version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenderType").value("RFP"))
                .andExpect(jsonPath("$.data.estimatedValue").value("260000.00"))
                .andReturn());
        version = updated.path("data").path("version").asLong();

        mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("nit-100", "Duplicate ref", "OPEN", null, null, null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_TENDER_REFERENCE"));

        version = transition(owner, tenderId, "UNDER_REVIEW", false, null, version);
        version = transition(owner, tenderId, "READY_TO_SUBMIT", false, null, version);
        version = transition(owner, tenderId, "SUBMITTED", false, null, version);
        mockMvc.perform(patch("/api/v1/tenders/" + tenderId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-100", "Should not save", "OPEN", null, null, null, version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("TENDER_NOT_EDITABLE"));

        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("DRAFT", false, null, version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENDER_STATUS"));

        JsonNode awarded = read(mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("AWARDED", false, "Lowest evaluated bid", version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AWARDED"))
                .andExpect(jsonPath("$.data.reopenAllowed").value(true))
                .andExpect(jsonPath("$.data.editable").value(false))
                .andReturn());
        version = awarded.path("data").path("version").asLong();

        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("UNDER_REVIEW", false, "try again", version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENDER_STATUS"));

        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("UNDER_REVIEW", true, null, version)))
                .andExpect(status().isBadRequest());

        JsonNode reopened = read(mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("UNDER_REVIEW", true, "Award withdrawn after objection", version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.data.editable").value(true))
                .andReturn());

        mockMvc.perform(get("/api/v1/tenders/" + tenderId + "/history")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(6))
                .andExpect(jsonPath("$.data[0].toStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data[5].reopen").value(true))
                .andExpect(jsonPath("$.data[5].reason").value("Award withdrawn after objection"));

        Integer createdAudit = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action = 'TENDER_CREATED'", Integer.class);
        Integer reopenedAudit = jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where action = 'TENDER_REOPENED'", Integer.class);
        assertEquals(1, createdAudit);
        assertEquals(1, reopenedAudit);
        assertEquals("UNDER_REVIEW", reopened.path("data").path("status").asText());
    }

    @Test
    void checklistAndTenderDocumentsStayTenantScopedAndManual() throws Exception {
        JsonNode ownerSession = bootstrap("Checklist Co", "Owner C", "tender-check@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        JsonNode created = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-200", "Bridge package", "OPEN", null, null, null, null)))
                .andExpect(status().isOk())
                .andReturn());
        String tenderId = created.path("data").path("id").asText();

        JsonNode uploaded = read(mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "nit.pdf", "application/pdf", PDF))
                        .param("entityType", "TENDER")
                        .param("entityId", tenderId)
                        .param("category", "TENDER")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.category").value("TENDER"))
                .andExpect(jsonPath("$.data.objectKey").doesNotExist())
                .andReturn());
        String documentId = uploaded.path("data").path("id").asText();

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "corr-1.pdf", "application/pdf", PDF))
                        .param("entityType", "TENDER")
                        .param("entityId", tenderId)
                        .param("category", "CORRIGENDUM")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/documents?entityType=TENDER")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(2))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'nit.pdf')].relatedName",
                        contains("NIT-200 · Bridge package")));

        JsonNode requirement = read(mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/requirements")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Turnover certificate","category":"FINANCIAL_TURNOVER","mandatory":true,"status":"IN_PROGRESS","notes":"Waiting on CA","supportingDocumentId":"%s"}
                                """.formatted(documentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.supportingDocumentName").value("nit.pdf"))
                .andReturn());
        String requirementId = requirement.path("data").path("id").asText();
        long reqVersion = requirement.path("data").path("version").asLong();

        mockMvc.perform(delete("/api/v1/documents/" + documentId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("TENDER_DOCUMENT_LINKED"));

        mockMvc.perform(patch("/api/v1/tenders/" + tenderId + "/requirements/" + requirementId)
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Turnover certificate","category":"FINANCIAL_TURNOVER","mandatory":true,"status":"SATISFIED","version":%s}
                                """.formatted(reqVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SATISFIED"));

        mockMvc.perform(get("/api/v1/tenders/" + tenderId + "/requirements")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(1));

        String other = otherTenantToken("tender-other@example.com");
        mockMvc.perform(get("/api/v1/tenders/" + tenderId).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents?entityType=TENDER&entityId=" + tenderId)
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents/" + documentId + "/download")
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/requirements")
                        .header("Authorization", "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Foreign item","category":"EMD"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/tenders/" + tenderId + "/requirements/" + requirementId)
                        .header("Authorization", "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Foreign edit","category":"EMD","version":0}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void roleGatesAndStaleVersionsHold() throws Exception {
        JsonNode ownerSession = bootstrap("Gate Tenders", "Owner G", "tender-gate@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        member(tenantId, "tender-pm@example.com", "Pat Manager", RoleCode.PROJECT_MANAGER);
        member(tenantId, "tender-acc@example.com", "Ann Books", RoleCode.ACCOUNTANT);
        member(tenantId, "tender-sup@example.com", "Sam Super", RoleCode.SITE_SUPERVISOR);
        String pm = loginToken("tender-pm@example.com");
        String accountant = loginToken("tender-acc@example.com");
        String supervisor = loginToken("tender-sup@example.com");

        JsonNode created = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + pm)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-300", "Signalling works", "LIMITED", "10.00", null, null, null)))
                .andExpect(status().isOk())
                .andReturn());
        String tenderId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();

        mockMvc.perform(get("/api/v1/tenders/" + tenderId).header("Authorization", "Bearer " + accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Signalling works"));
        mockMvc.perform(patch("/api/v1/tenders/" + tenderId)
                        .header("Authorization", "Bearer " + accountant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-300", "Blocked", "OPEN", null, null, null, version)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenders").header("Authorization", "Bearer " + supervisor))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + supervisor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-X", "No access", "OPEN", null, null, null, null)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("UNDER_REVIEW", false, null, version)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + pm)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("READY_TO_SUBMIT", false, null, version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("STALE_VERSION"));
        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/requirements")
                        .header("Authorization", "Bearer " + accountant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"EMD","category":"EMD"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidMoneyAndDateOrder() throws Exception {
        String owner = token(bootstrap("Valid Tenders", "Owner V", "tender-valid@example.com", "ChangeMe_123"));
        mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-400", "Bad money", "OPEN", "10.255", null, null, null)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-401", "Bad dates", "OPEN", "10.00", "2026-02-01", "2026-01-01", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void openingDateOrderingAndClosedTenderGuardsHold() throws Exception {
        String owner = token(bootstrap("Opening Co", "Owner O", "tender-opening@example.com", "ChangeMe_123"));

        mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenderReference":"NIT-500","title":"Opening order package","tenderType":"OPEN","publicationDate":"2026-01-01","submissionDeadline":"2026-02-01","openingDate":"2026-01-15"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        JsonNode created = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenderReference":"NIT-500","title":"Opening order package","tenderType":"OPEN","publicationDate":"2026-01-01","submissionDeadline":"2026-02-01","openingDate":"2026-02-02"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.openingDate").value("2026-02-02"))
                .andReturn());
        String tenderId = created.path("data").path("id").asText();
        long version = created.path("data").path("version").asLong();
        version = transition(owner, tenderId, "UNDER_REVIEW", false, null, version);
        version = transition(owner, tenderId, "READY_TO_SUBMIT", false, null, version);
        version = transition(owner, tenderId, "SUBMITTED", false, null, version);
        transition(owner, tenderId, "AWARDED", false, "Lowest evaluated bid", version);

        mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/requirements")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Late item","category":"EMD"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("TENDER_NOT_EDITABLE"));

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "late.pdf", "application/pdf", PDF))
                        .param("entityType", "TENDER")
                        .param("entityId", tenderId)
                        .param("category", "TENDER")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("TENDER_NOT_EDITABLE"));
    }

    @Test
    void tenderDocumentAuthorizationPathsHold() throws Exception {
        JsonNode ownerSession = bootstrap("Doc Auth Co", "Owner D", "tender-docauth@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        member(tenantId, "tender-doc-acc@example.com", "Ann Books", RoleCode.ACCOUNTANT);
        member(tenantId, "tender-doc-sup@example.com", "Sam Super", RoleCode.SITE_SUPERVISOR);
        String accountant = loginToken("tender-doc-acc@example.com");
        String supervisor = loginToken("tender-doc-sup@example.com");

        JsonNode created = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-600", "Fencing package", "OPEN", null, null, null, null)))
                .andExpect(status().isOk())
                .andReturn());
        String tenderId = created.path("data").path("id").asText();

        JsonNode uploaded = read(mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "spec.pdf", "application/pdf", PDF))
                        .param("entityType", "TENDER")
                        .param("entityId", tenderId)
                        .param("category", "SPECIFICATION")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn());
        String documentId = uploaded.path("data").path("id").asText();

        // Accountant: tenders:read + documents:read -> list, get, download and library succeed.
        mockMvc.perform(get("/api/v1/documents?entityType=TENDER&entityId=" + tenderId)
                        .header("Authorization", "Bearer " + accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(1));
        mockMvc.perform(get("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalFilename").value("spec.pdf"));
        mockMvc.perform(get("/api/v1/documents/" + documentId + "/download")
                        .header("Authorization", "Bearer " + accountant))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/documents?entityType=TENDER").header("Authorization", "Bearer " + accountant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(1));
        // Accountant: no write permission anywhere.
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "acc.pdf", "application/pdf", PDF))
                        .param("entityType", "TENDER")
                        .param("entityId", tenderId)
                        .param("category", "TENDER")
                        .header("Authorization", "Bearer " + accountant))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + accountant))
                .andExpect(status().isForbidden());

        // Site supervisor: documents:read/reports:submit but no tenders:read -> existence-hiding 404s.
        mockMvc.perform(get("/api/v1/documents?entityType=TENDER&entityId=" + tenderId)
                        .header("Authorization", "Bearer " + supervisor))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + supervisor))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents/" + documentId + "/download")
                        .header("Authorization", "Bearer " + supervisor))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "sup.pdf", "application/pdf", PDF))
                        .param("entityType", "TENDER")
                        .param("entityId", tenderId)
                        .param("category", "TENDER")
                        .header("Authorization", "Bearer " + supervisor))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + supervisor))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents?entityType=TENDER").header("Authorization", "Bearer " + supervisor))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ENTITY_TYPE_UNAVAILABLE"));

        // Owner can delete an unlinked tender document; afterwards it is gone.
        mockMvc.perform(delete("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/documents/" + documentId + "/download")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isNotFound());
    }

    @Test
    void statusHistoryIsAppendOnlyAtDatabaseLevel() throws Exception {
        String owner = token(bootstrap("History Co", "Owner H", "tender-history@example.com", "ChangeMe_123"));
        JsonNode created = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-700", "Lighting package", "OPEN", null, null, null, null)))
                .andExpect(status().isOk())
                .andReturn());
        String tenderId = created.path("data").path("id").asText();
        String historyId = jdbcTemplate.queryForObject(
                "select id::text from tender_status_history where tender_id = ?::uuid", String.class, tenderId);

        DataAccessException updateFailure = assertThrows(DataAccessException.class,
                () -> jdbcTemplate.update("update tender_status_history set reason = 'tampered' where id = ?::uuid",
                        historyId));
        assertTrue(updateFailure.getMessage().contains("append-only"),
                "Unexpected update failure: " + updateFailure.getMessage());
        DataAccessException deleteFailure = assertThrows(DataAccessException.class,
                () -> jdbcTemplate.update("delete from tender_status_history where id = ?::uuid", historyId));
        assertTrue(deleteFailure.getMessage().contains("append-only"),
                "Unexpected delete failure: " + deleteFailure.getMessage());

        String tenantId = jdbcTemplate.queryForObject(
                "select tenant_id::text from tenders where id = ?::uuid", String.class, tenderId);
        String actorId = jdbcTemplate.queryForObject(
                "select created_by_membership_id::text from tenders where id = ?::uuid", String.class, tenderId);
        int inserted = jdbcTemplate.update("""
                insert into tender_status_history
                    (id, tenant_id, tender_id, from_status, to_status, reopen, reason, actor_membership_id, created_at)
                values (?::uuid, ?::uuid, ?::uuid, 'DRAFT', 'UNDER_REVIEW', false, 'direct insert check', ?::uuid, ?)
                """, UUID.randomUUID().toString(), tenantId, tenderId, actorId, Timestamp.from(Instant.now()));
        assertEquals(1, inserted);
    }

    @Test
    void terminalTendersRejectCasualTransitionsAndRequireReasonToReopen() throws Exception {
        String owner = token(bootstrap("Terminal Co", "Owner T", "tender-terminal@example.com", "ChangeMe_123"));

        JsonNode notAwarded = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-800", "Yard lighting package", "OPEN", null, null, null, null)))
                .andExpect(status().isOk())
                .andReturn());
        String notAwardedId = notAwarded.path("data").path("id").asText();
        long version = notAwarded.path("data").path("version").asLong();
        version = transition(owner, notAwardedId, "UNDER_REVIEW", false, null, version);
        version = transition(owner, notAwardedId, "READY_TO_SUBMIT", false, null, version);
        version = transition(owner, notAwardedId, "SUBMITTED", false, null, version);
        version = transition(owner, notAwardedId, "NOT_AWARDED", false, "Bid not accepted", version);

        mockMvc.perform(post("/api/v1/tenders/" + notAwardedId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("UNDER_REVIEW", false, "try again", version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENDER_STATUS"));
        mockMvc.perform(post("/api/v1/tenders/" + notAwardedId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("READY_TO_SUBMIT", false, null, version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENDER_STATUS"));
        mockMvc.perform(post("/api/v1/tenders/" + notAwardedId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("UNDER_REVIEW", true, "   ", version)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mockMvc.perform(post("/api/v1/tenders/" + notAwardedId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("DRAFT", true, "back to draft", version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENDER_STATUS"));
        transition(owner, notAwardedId, "UNDER_REVIEW", true, "Award decision withdrawn", version);

        JsonNode cancelled = read(mockMvc.perform(post("/api/v1/tenders")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tenderBody("NIT-801", "Compound wall package", "OPEN", null, null, null, null)))
                .andExpect(status().isOk())
                .andReturn());
        String cancelledId = cancelled.path("data").path("id").asText();
        long cancelledVersion = cancelled.path("data").path("version").asLong();
        cancelledVersion = transition(owner, cancelledId, "CANCELLED", false, "Tender withdrawn", cancelledVersion);

        mockMvc.perform(post("/api/v1/tenders/" + cancelledId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("SUBMITTED", false, null, cancelledVersion)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENDER_STATUS"));
        mockMvc.perform(post("/api/v1/tenders/" + cancelledId + "/status")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody("UNDER_REVIEW", false, "try again", cancelledVersion)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_TENDER_STATUS"));

        transition(owner, cancelledId, "UNDER_REVIEW", true, "  Reissued after corrigendum  ", cancelledVersion);
        mockMvc.perform(get("/api/v1/tenders/" + cancelledId + "/history")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[-1].reopen").value(true))
                .andExpect(jsonPath("$.data[-1].reason").value("Reissued after corrigendum"));
    }

    private long transition(String token, String tenderId, String status, boolean reopen, String reason, long version)
            throws Exception {
        JsonNode result = read(mockMvc.perform(post("/api/v1/tenders/" + tenderId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody(status, reopen, reason, version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value(status))
                .andReturn());
        return result.path("data").path("version").asLong();
    }

    private String tenderBody(String reference, String title, String type, String value,
                              String publication, String submission, Long version) {
        String estimated = value == null ? "" : ",\"estimatedValue\":\"" + value + "\"";
        String pub = publication == null ? "" : ",\"publicationDate\":\"" + publication + "\"";
        String sub = submission == null ? "" : ",\"submissionDeadline\":\"" + submission + "\"";
        String versionField = version == null ? "" : ",\"version\":" + version;
        return """
                {"tenderReference":"%s","title":"%s","issuingOrganization":"Northern Railway","location":"Delhi","industry":"RAILWAY","tenderType":"%s","emdAmount":"10000.00","industryDetails":{"zone":"NR"}%s%s%s%s}
                """.formatted(reference, title, type, estimated, pub, sub, versionField);
    }

    private String statusBody(String status, boolean reopen, String reason, long version) {
        String reasonField = reason == null ? "" : ",\"reason\":\"" + reason + "\"";
        return """
                {"status":"%s","reopen":%s,"version":%s%s}
                """.formatted(status, reopen, version, reasonField);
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
