package com.workora.tenant;

import com.fasterxml.jackson.databind.JsonNode;
import com.workora.WorkoraIntegrationTest;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.domain.UserAccount;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.RoleRepository;
import com.workora.identity.repo.UserAccountRepository;
import com.workora.company.domain.Company;
import com.workora.company.repo.CompanyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TenantIsolationTest extends WorkoraIntegrationTest {

    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private MembershipRepository membershipRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void userCannotReadOrMutateAnotherTenant() throws Exception {
        JsonNode tenantA = bootstrap("Alpha Co", "Owner A", "ownera@example.com", "ChangeMe_123");
        String tokenA = tenantA.path("accessToken").asText();

        Instant now = Instant.now();
        Tenant tenantB = tenantRepository.save(new Tenant(UUID.randomUUID(), "Beta Co", "beta-co", TenantStatus.ACTIVE, now));
        companyRepository.save(new Company(UUID.randomUUID(), tenantB.getId(), "Beta Co", "Beta Co", now));
        UserAccount userB = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(), "ownerb@example.com", passwordEncoder.encode("ChangeMe_123"), "Owner B", null, now));
        Membership membershipB = membershipRepository.save(new Membership(
                UUID.randomUUID(), tenantB.getId(), userB, roleRepository.findByCode(RoleCode.OWNER).orElseThrow(), now));

        mockMvc.perform(get("/api/v1/company").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("Alpha Co"));

        mockMvc.perform(get("/api/v1/overview").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companyName").value("Alpha Co"))
                .andExpect(jsonPath("$.data.activeMembers").value(1));

        mockMvc.perform(get("/api/v1/members").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].email").value("ownera@example.com"));

        mockMvc.perform(patch("/api/v1/members/" + membershipB.getId())
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DEACTIVATED"}
                                """))
                .andExpect(status().isNotFound());
    }
}
