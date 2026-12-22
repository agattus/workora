package com.workora.documents;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.documents.domain.DocumentScanStatus;
import com.workora.documents.service.DocumentService;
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
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentApiTest extends WorkoraIntegrationTest {

    private static final byte[] PDF = "%PDF-1.4 contract".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01};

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
    @Autowired
    private DocumentService documentService;

    @Test
    void ownerUploadsListsDownloadsAndSoftDeletesProjectFiles() throws Exception {
        String owner = token(bootstrap("Docs Co", "Asha Rao", "docs-owner@example.com", "ChangeMe_123"));
        String projectId = project(owner);
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("contract.pdf", "application/pdf", PDF))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId)
                        .param("category", "CONTRACT")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.originalFilename").value("contract.pdf"))
                .andExpect(jsonPath("$.data.scanStatus").value("NOT_SCANNED"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.objectKey").doesNotExist());

        JsonNode listed = read(mockMvc.perform(get("/api/v1/documents?entityType=PROJECT&entityId=" + projectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].scanStatus").value(not("CLEAN")))
                .andReturn());
        String documentId = listed.path("data").get(0).path("id").asText();
        mockMvc.perform(get("/api/v1/documents/" + documentId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.objectKey").doesNotExist());
        mockMvc.perform(get("/api/v1/documents/" + documentId + "/download")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));

        mockMvc.perform(delete("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/documents?entityType=PROJECT&entityId=" + projectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isNotFound());
        Integer remaining = jdbcTemplate.queryForObject("select count(*) from documents", Integer.class);
        assertEquals(1, remaining);
        assertEquals("DELETED", jdbcTemplate.queryForObject("select status from documents where id = ?", String.class, UUID.fromString(documentId)));
        assertNotNull(jdbcTemplate.queryForObject("select deleted_by_membership_id from documents where id = ?", UUID.class, UUID.fromString(documentId)));
    }

    @Test
    void rejectsUnsupportedOversizedUnauthorizedAndCrossTenantAccess() throws Exception {
        JsonNode ownerSession = bootstrap("Secure Docs", "Owner A", "secure-docs@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        String projectId = project(owner);
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("payload.exe", "application/octet-stream", PDF))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_FILE_TYPE"));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("photo.png", "image/png", new byte[70_000]))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FILE_TOO_LARGE"));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("spec.pdf", "application/pdf", PDF))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId))
                .andExpect(status().isUnauthorized());

        Membership employee = member(UUID.fromString(ownerSession.path("user").path("tenantId").asText()),
                "docs-employee@example.com", "Emp", RoleCode.EMPLOYEE);
        String employeeToken = loginToken("docs-employee@example.com");
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("spec.pdf", "application/pdf", PDF))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId)
                        .header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());

        JsonNode listed = read(mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("spec.pdf", "application/pdf", PDF))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andReturn());
        String documentId = listed.path("data").path("id").asText();
        String other = otherTenantToken("docs-other@example.com");
        mockMvc.perform(get("/api/v1/documents?entityType=PROJECT&entityId=" + projectId)
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents/" + documentId + "/download")
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/documents/" + documentId).header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("tender.pdf", "application/pdf", PDF))
                        .param("entityType", "TENDER")
                        .param("entityId", UUID.randomUUID().toString())
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("tender.pdf", "application/pdf", PDF))
                        .param("entityType", "INSPECTION")
                        .param("entityId", UUID.randomUUID().toString())
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ENTITY_TYPE_UNAVAILABLE"));
    }

    @Test
    void reportsPerFileResultsAndBlocksQuarantinedDownloads() throws Exception {
        String owner = token(bootstrap("Multi Docs", "Asha Rao", "multi-docs@example.com", "ChangeMe_123"));
        String clientId = createClient(owner);
        String projectId = createProject(owner, clientId);
        String contractId = createContract(owner, projectId);
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("one.pdf", "application/pdf", PDF))
                        .param("entityType", "CONTRACT")
                        .param("entityId", contractId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("two.png", "image/png", PNG))
                        .param("entityType", "CONTRACT")
                        .param("entityId", contractId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file("bad.exe", "application/octet-stream", PDF))
                        .param("entityType", "CONTRACT")
                        .param("entityId", contractId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/documents?entityType=CONTRACT&entityId=" + contractId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(2));

        JsonNode first = read(mockMvc.perform(get("/api/v1/documents?entityType=CONTRACT&entityId=" + contractId)
                        .header("Authorization", "Bearer " + owner))
                .andReturn());
        UUID quarantined = UUID.fromString(first.path("data").get(0).path("id").asText());
        jdbcTemplate.update("update documents set scan_status = ? where id = ?",
                DocumentScanStatus.QUARANTINED.name(), quarantined);
        mockMvc.perform(get("/api/v1/documents?entityType=CONTRACT&entityId=" + contractId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(get("/api/v1/documents/" + quarantined)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents/" + quarantined + "/download")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isNotFound());
    }

    @Test
    void libraryListsOnlyAuthorizedDocumentsWithSearchFiltersAndSort() throws Exception {
        JsonNode ownerSession = bootstrap("Library Docs", "Asha Rao", "library-docs@example.com", "ChangeMe_123");
        String owner = token(ownerSession);
        UUID tenantId = UUID.fromString(ownerSession.path("user").path("tenantId").asText());
        Membership manager = member(tenantId, "library-pm@example.com", "Pat Manager", RoleCode.PROJECT_MANAGER);
        Membership employee = member(tenantId, "library-emp@example.com", "Eli Employee", RoleCode.EMPLOYEE);
        String managerToken = loginToken("library-pm@example.com");
        String employeeToken = loginToken("library-emp@example.com");
        String clientId = createClient(owner);
        String visibleProjectId = createProject(owner, clientId, "P-LIB-A", "Visible job");
        String hiddenProjectId = createProject(owner, clientId, "P-LIB-B", "Hidden job");
        String contractId = createContract(owner, visibleProjectId, "C-LIB");
        String siteId = createSite(owner, visibleProjectId, "Yard", "YA-1");
        String reportId = createReport(owner, siteId, LocalDate.of(2026, 12, 20));
        assignProject(owner, visibleProjectId, manager.getId());

        upload(owner, "PROJECT", visibleProjectId, "award.pdf", PDF);
        upload(owner, "CONTRACT", contractId, "terms.pdf", PDF);
        upload(owner, "SITE", siteId, "layout.png", PNG);
        upload(owner, "SITE_REPORT", reportId, "photo.png", PNG);
        upload(owner, "PROJECT", hiddenProjectId, "secret.pdf", PDF);

        JsonNode library = read(mockMvc.perform(get("/api/v1/documents?size=20&sort=newest")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(5))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'award.pdf')].entityType", contains("PROJECT")))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'award.pdf')].projectName", contains("Visible job")))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'award.pdf')].relatedName", contains("Visible job")))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'terms.pdf')].entityType", contains("CONTRACT")))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'terms.pdf')].relatedName", contains("C-LIB")))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'layout.png')].relatedName", contains("YA-1 · Yard")))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'photo.png')].relatedName", contains("YA-1 · 2026-12-20")))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'secret.pdf')].projectName", contains("Hidden job")))
                .andExpect(jsonPath("$.data[0].objectKey").doesNotExist())
                .andReturn());
        String newestName = library.path("data").get(0).path("originalFilename").asText();
        mockMvc.perform(get("/api/v1/documents?sort=oldest")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data[4].originalFilename").value(newestName));
        mockMvc.perform(get("/api/v1/documents?q=award")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].originalFilename").value("award.pdf"));
        mockMvc.perform(get("/api/v1/documents?entityType=CONTRACT")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].originalFilename").value("terms.pdf"));
        mockMvc.perform(get("/api/v1/documents?projectId=" + visibleProjectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.meta.totalElements").value(4))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'secret.pdf')]").isEmpty());
        mockMvc.perform(get("/api/v1/documents?uploadedFrom=2026-12-20&uploadedTo=2099-12-31")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.meta.totalElements").value(5));
        mockMvc.perform(get("/api/v1/documents?uploadedFrom=2099-01-01")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/documents?page=0&size=2")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.meta.totalPages").value(3));

        mockMvc.perform(get("/api/v1/documents").header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.totalElements").value(4))
                .andExpect(jsonPath("$.data[?(@.originalFilename == 'secret.pdf')]").isEmpty());
        mockMvc.perform(get("/api/v1/documents?projectId=" + hiddenProjectId)
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/documents").header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());

        String other = otherTenantToken("library-other@example.com");
        mockMvc.perform(get("/api/v1/documents").header("Authorization", "Bearer " + other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/documents?projectId=" + visibleProjectId)
                        .header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());

        UUID quarantined = UUID.fromString(library.path("data").get(0).path("id").asText());
        jdbcTemplate.update("update documents set scan_status = ? where id = ?",
                DocumentScanStatus.QUARANTINED.name(), quarantined);
        mockMvc.perform(get("/api/v1/documents").header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$.meta.totalElements").value(4))
                .andExpect(jsonPath("$.data[?(@.id == '" + quarantined + "')]").isEmpty());

        mockMvc.perform(get("/api/v1/documents?entityType=PROJECT&entityId=" + visibleProjectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].originalFilename").value("award.pdf"));
        mockMvc.perform(get("/api/v1/documents?entityType=TENDER")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/documents?entityType=INSPECTION")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("ENTITY_TYPE_UNAVAILABLE"));
        mockMvc.perform(get("/api/v1/documents?sort=size")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/documents?uploadedFrom=2026-12-22&uploadedTo=2026-12-21")
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sweeperFailsIncompleteUploadsWithoutObjects() throws Exception {
        String owner = token(bootstrap("Sweep Docs", "Asha Rao", "sweep-docs@example.com", "ChangeMe_123"));
        String projectId = project(owner);
        UUID tenantId = UUID.fromString(objectMapper.readTree(
                mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + owner))
                        .andReturn().getResponse().getContentAsString()).path("data").path("tenantId").asText());
        UUID membershipId = UUID.fromString(objectMapper.readTree(
                mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + owner))
                        .andReturn().getResponse().getContentAsString()).path("data").path("membershipId").asText());
        UUID documentId = UUID.randomUUID();
        Timestamp past = Timestamp.from(Instant.now().minusSeconds(3600));
        jdbcTemplate.update("""
                insert into documents (
                    id, tenant_id, entity_type, entity_id, original_filename, object_key, content_type, size_bytes,
                    checksum_sha256, category, uploaded_by_membership_id, status, scan_status, purge_status,
                    version_number, document_family_id, created_at, updated_at, version
                ) values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,0)
                """,
                documentId, tenantId, "PROJECT", UUID.fromString(projectId), "stale.pdf",
                tenantId + "/documents/" + documentId + "-stale.pdf", "application/pdf", 12,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "GENERAL",
                membershipId, "UPLOADING", "NOT_SCANNED", "NOT_REQUIRED", 1, documentId, past, past);
        documentService.sweep();
        assertEquals("FAILED", jdbcTemplate.queryForObject("select status from documents where id = ?", String.class, documentId));
    }

    private String project(String token) throws Exception {
        return createProject(token, createClient(token));
    }

    private String createClient(String token) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Docs Client","status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createProject(String token, String clientId) throws Exception {
        return createProject(token, clientId, "P-DOC", "Documented job");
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

    private String createContract(String token, String projectId) throws Exception {
        return createContract(token, projectId, "C-DOC");
    }

    private String createContract(String token, String projectId, String number) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/contracts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId":"%s","contractNumber":"%s","contractType":"Item rate","currency":"INR","originalValue":"10.00","status":"DRAFT"}
                                """.formatted(projectId, number)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createSite(String token, String projectId, String name, String code) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","siteCode":"%s","description":"Yard","city":"Pune","country":"India","status":"ACTIVE","startDate":"2026-01-01","expectedCompletionDate":"2026-12-31"}
                                """.formatted(name, code)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createReport(String token, String siteId, LocalDate reportDate) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/sites/" + siteId + "/daily-reports")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reportDate":"%s","weather":"Clear","workDone":"Pour","plannedNextDay":"Cure","issues":"None","safetyNotes":"PPE on","labourCount":1,"staffCount":2,"visitorCount":0}
                                """.formatted(reportDate)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private void assignProject(String token, String projectId, UUID membershipId) throws Exception {
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId":"%s","assignment":"MANAGER","primary":false}
                                """.formatted(membershipId)))
                .andExpect(status().isOk());
    }

    private void upload(String token, String entityType, String entityId, String filename, byte[] body) throws Exception {
        String contentType = filename.endsWith(".png") ? "image/png" : "application/pdf";
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file(filename, contentType, body))
                        .param("entityType", entityType)
                        .param("entityId", entityId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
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

    private MockMultipartFile file(String name, String type, byte[] body) {
        return new MockMultipartFile("file", name, type, body);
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
