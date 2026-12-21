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
import java.util.UUID;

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
        JsonNode created = read(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"P-DOC","name":"Documented job","clientId":"%s","status":"ACTIVE"}
                                """.formatted(clientId)))
                .andExpect(status().isOk())
                .andReturn());
        return created.path("data").path("id").asText();
    }

    private String createContract(String token, String projectId) throws Exception {
        JsonNode created = read(mockMvc.perform(post("/api/v1/contracts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId":"%s","contractNumber":"C-DOC","contractType":"Item rate","currency":"INR","originalValue":"10.00","status":"DRAFT"}
                                """.formatted(projectId)))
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
