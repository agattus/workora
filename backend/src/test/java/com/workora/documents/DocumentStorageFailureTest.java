package com.workora.documents;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.storage.ObjectStorage;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentStorageFailureTest extends WorkoraIntegrationTest {

    @MockitoBean
    private ObjectStorage objectStorage;

    @Test
    void storagePutFailureLeavesNoActiveDocument() throws Exception {
        when(objectStorage.allocateKey(any(), any(), any())).thenAnswer(invocation ->
                invocation.getArgument(0) + "/documents/" + UUID.randomUUID() + "-file.pdf");
        doThrow(new IllegalStateException("storage down"))
                .when(objectStorage).put(any(), any(), any(InputStream.class), anyLong(), any());

        String owner = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/bootstrap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"Fail Store","ownerName":"Asha Rao","email":"fail-store@example.com","password":"ChangeMe_123"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").path("accessToken").asText();
        JsonNode client = objectMapper.readTree(mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Fail Client","status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String projectId = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectNumber":"P-FAIL","name":"Fail job","clientId":"%s","status":"ACTIVE"}
                                """.formatted(client.path("data").path("id").asText())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(new MockMultipartFile("file", "spec.pdf", "application/pdf", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII)))
                        .param("entityType", "PROJECT")
                        .param("entityId", projectId)
                        .header("Authorization", "Bearer " + owner))
                .andExpect(status().isInternalServerError());

        Integer active = jdbcTemplate.queryForObject("select count(*) from documents where status = 'ACTIVE'", Integer.class);
        Integer failed = jdbcTemplate.queryForObject("select count(*) from documents where status = 'FAILED'", Integer.class);
        assertEquals(0, active);
        assertEquals(1, failed);
    }
}
